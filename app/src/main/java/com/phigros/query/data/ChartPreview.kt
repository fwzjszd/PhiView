package com.phigros.query.data

import org.json.JSONArray
import org.json.JSONObject

/**
 * One chart decoded from the official Phigros chart JSON (the `chart` branch of
 * [7aGiven/Phigros_Resource](https://github.com/7aGiven/Phigros_Resource)),
 * reduced to what the preview needs.
 *
 * Times are seconds. [PreviewNote.x] keeps the official `positionX` unit (about
 * ±9 across the play field) and [PreviewNote.floorPosition] is the accumulated
 * scroll distance the game uses to place notes along the judge line normal.
 */
class ChartPreview(
    val songId: String,
    val rank: String,
    /** BPM of the first judge line, shown in the UI. */
    val bpm: Float,
    /** Seconds of the last note plus a short tail, used as the timeline end. */
    val duration: Float,
    val noteCount: Int,
    val lines: List<PreviewLine>,
    /** Noise fields (Phigros 4.0.0 `blockAreaList`), empty for older charts. */
    val blockAreas: List<PreviewBlockArea> = emptyList(),
    /**
     * Chart-level timing offset from the JSON root `offset` field, in seconds.
     * Positive means the chart runs ahead of the music. Folded into the
     * player's hit-feedback shift so each chart keeps its own base timing.
     */
    val offsetSec: Float = 0f,
)

/** Note types, same values the game uses in `notesAbove` / `notesBelow`. */
object NoteType {
    const val TAP = 1
    const val DRAG = 2
    const val HOLD = 3
    const val FLICK = 4
}

/** A single note of a judge line, already converted to seconds. */
class PreviewNote(
    val type: Int,
    val time: Float,
    /** Hold duration in seconds; 0 for every other note type. */
    val hold: Float,
    val x: Float,
    val floorPosition: Float,
    val speed: Float,
    /**
     * Floor units between a hold's head and tail (the judge line speed
     * integrated over the hold); 0 for every other note type.
     */
    val holdUnits: Float = 0f,
)

/**
 * Speed keyframes of one judge line, packed as
 * `[start, end, value, floorPosition]` per event.
 *
 * `floorPosition` is the scroll distance the game has accumulated when the
 * event starts; between two events the distance grows by `value` per second.
 */
class SpeedTrack(private val data: FloatArray) {

    /** Scroll distance of the judge line itself at [time]. */
    fun positionY(time: Float): Float {
        val count = data.size / SPEED_STRIDE
        if (count == 0) return 0f
        val index = search(data, count, SPEED_STRIDE, time)
        val base = index * SPEED_STRIDE
        return data[base + 3] + (time - data[base]) * data[base + 2]
    }

    companion object {
        internal const val SPEED_STRIDE = 4
    }
}

/**
 * Keyframes of a judge line property (move / rotate / alpha), packed as
 * `[start, end, from, to, from2, to2]` per event.
 *
 * Move events use all six fields (`start`/`end` = x, `start2`/`end2` = y);
 * rotate and alpha events only use the first pair. Values are linearly
 * interpolated, exactly like the game interpolates its own keyframes.
 */
class LineTrack(private val data: FloatArray) {

    fun x(time: Float): Float = interpolate(time, 2, 3)

    fun y(time: Float): Float = interpolate(time, 4, 5)

    /** First pair of the event: rotation in degrees, or judge line alpha. */
    fun value(time: Float): Float = interpolate(time, 2, 3)

    private fun interpolate(time: Float, fromSlot: Int, toSlot: Int): Float {
        val count = data.size / STRIDE
        if (count == 0) return 0f
        val index = search(data, count, STRIDE, time)
        val base = index * STRIDE
        val start = data[base]
        val end = data[base + 1]
        val from = data[base + fromSlot]
        val to = data[base + toSlot]
        if (end <= start) return to
        val progress = ((time - start) / (end - start)).coerceIn(0f, 1f)
        return from + (to - from) * progress
    }

    companion object {
        internal const val STRIDE = 6
    }
}

/** One judge line with its notes above and below the line. */
class PreviewLine(
    private val speed: SpeedTrack,
    private val move: LineTrack?,
    private val rotate: LineTrack?,
    private val disappear: LineTrack?,
    val above: List<PreviewNote>,
    val below: List<PreviewNote>,
) {
    fun positionY(time: Float): Float = speed.positionY(time)

    /** Horizontal position as a fraction of the play field width. */
    fun moveX(time: Float): Float = move?.x(time) ?: 0.5f

    /** Vertical position as a fraction of the play field height (0 = bottom). */
    fun moveY(time: Float): Float = move?.y(time) ?: 0.5f

    /** Rotation in degrees, counter-clockwise. */
    fun rotation(time: Float): Float = rotate?.value(time) ?: 0f

    fun alpha(time: Float): Float = disappear?.value(time) ?: 1f
}

/**
 * One "noise field" block, the `blockAreaList` entry Phigros 4.0.0 added.
 *
 * Corners are fractions of the render area with the origin at the bottom-left
 * (they may leave `0..1`, the game allows blocks partially off screen). Unlike
 * judge line events, the four timestamps and every block event use seconds of
 * music time directly, so nothing is converted.
 */
class PreviewBlockArea(
    val left: Float,
    val bottom: Float,
    val right: Float,
    val top: Float,
    val appearTime: Float,
    val enableTime: Float,
    val disableTime: Float,
    val disappearTime: Float,
    val isSubtract: Boolean,
    /** `[time, x, y]` — centre of the block as a fraction of the render area. */
    private val moves: FloatArray,
    /** `[time, scaleX, scaleY]`. */
    private val scales: FloatArray,
    /** `[time, degrees, anchorX, anchorY]`. */
    private val rotates: FloatArray,
) {
    /** Fade-in length of a block that appears while still disabled (game constant). */
    private val fadeIn = (enableTime - appearTime).coerceAtMost(FADE_IN_SECONDS)

    fun alpha(time: Float): Float {
        if (time < appearTime || time >= disappearTime) return 0f
        if (fadeIn <= 0f) return 1f
        return ((time - appearTime) / fadeIn).coerceIn(0f, 1f)
    }

    fun centerX(time: Float): Float = keyframeAt(moves, 3, time, 1, (left + right) / 2f)

    fun centerY(time: Float): Float = keyframeAt(moves, 3, time, 2, (bottom + top) / 2f)

    fun scaleX(time: Float): Float = keyframeAt(scales, 3, time, 1, 1f)

    fun scaleY(time: Float): Float = keyframeAt(scales, 3, time, 2, 1f)

    fun rotation(time: Float): Float = keyframeAt(rotates, 4, time, 1, 0f)

    fun anchorX(time: Float): Float = keyframeAt(rotates, 4, time, 2, centerX(time))

    fun anchorY(time: Float): Float = keyframeAt(rotates, 4, time, 3, centerY(time))

    private companion object {
        const val FADE_IN_SECONDS = 0.5f
    }
}

/**
 * Value of [slot] in a `[time, value, value2, …]` keyframe array at [time],
 * interpolated linearly from the previous keyframe. The game eases these with
 * an `easeType`; the preview keeps the linear approximation.
 */
private fun keyframeAt(data: FloatArray, stride: Int, time: Float, slot: Int, fallback: Float): Float {
    val count = data.size / stride
    if (count == 0) return fallback
    var low = 0
    var high = count - 1
    while (low < high) {
        val mid = (low + high) ushr 1
        if (data[mid * stride] < time) low = mid + 1 else high = mid
    }
    val base = low * stride
    val endTime = data[base]
    val endValue = data[base + slot]
    if (low == 0) return if (time >= endTime) endValue else fallback
    val previousBase = (low - 1) * stride
    val startTime = data[previousBase]
    val startValue = data[previousBase + slot]
    if (time >= endTime || endTime <= startTime) return endValue
    val progress = ((time - startTime) / (endTime - startTime)).coerceIn(0f, 1f)
    return startValue + (endValue - startValue) * progress
}

/**
 * Parses the official chart JSON into [ChartPreview].
 *
 * Only the fields the preview draws are read: judge line events and notes.
 * Charts that fail to parse (truncated download, unsupported layout) return
 * `null` so the caller can show an error instead of crashing.
 */
object ChartPreviewParser {

    private const val MAX_SECONDS = 1_000_000f

    fun parse(songId: String, rank: String, text: String): ChartPreview? {
        if (text.isBlank()) return null
        val root = runCatching { JSONObject(text) }.getOrNull() ?: return null
        val version = root.optInt("formatVersion", 3)
        val array = root.optJSONArray("judgeLineList") ?: return null
        if (array.length() == 0) return null

        val lines = ArrayList<PreviewLine>(array.length())
        var bpm = 0f
        var duration = 0f
        var noteCount = 0

        for (index in 0 until array.length()) {
            val obj = array.optJSONObject(index) ?: continue
            val lineBpm = obj.float("bpm", 0f)
            if (lineBpm <= 0f) continue
            if (bpm <= 0f) bpm = lineBpm
            val beat = 1.875f / lineBpm

            val speed = parseSpeed(obj.optJSONArray("speedEvents"), beat) ?: continue
            val move = parseEvents(obj.optJSONArray("judgeLineMoveEvents"), beat, version, isMove = true)
            val rotate = parseEvents(obj.optJSONArray("judgeLineRotateEvents"), beat, version, isMove = false)
            val disappear = parseEvents(obj.optJSONArray("judgeLineDisappearEvents"), beat, version, isMove = false)
            val above = parseNotes(obj.optJSONArray("notesAbove"), beat, speed)
            val below = parseNotes(obj.optJSONArray("notesBelow"), beat, speed)
            noteCount += above.size + below.size

            val end = maxOf(
                above.maxOfOrNull { it.time + it.hold } ?: 0f,
                below.maxOfOrNull { it.time + it.hold } ?: 0f,
            )
            if (end > duration) duration = end

            lines += PreviewLine(
                speed = speed,
                move = move,
                rotate = rotate,
                disappear = disappear,
                above = above,
                below = below,
            )
        }
        if (lines.isEmpty()) return null

        // Charts usually end a little after the last note; keep some tail room
        // so the last notes can scroll past their judge line.
        return ChartPreview(
            songId = songId,
            rank = rank,
            bpm = bpm,
            duration = (duration + 1.5f).coerceAtMost(MAX_SECONDS),
            noteCount = if (noteCount > 0) noteCount else root.optInt("numOfNotes", 0),
            lines = lines,
            blockAreas = parseBlockAreas(root.optJSONArray("blockAreaList")),
            offsetSec = root.optDouble("offset", 0.0).let {
                if (it.isFinite()) it.toFloat() else 0f
            },
        )
    }

    /** Reads the 4.0.0 noise fields; older charts simply have none. */
    private fun parseBlockAreas(array: JSONArray?): List<PreviewBlockArea> {
        if (array == null || array.length() == 0) return emptyList()
        val result = ArrayList<PreviewBlockArea>(array.length())
        for (index in 0 until array.length()) {
            val obj = array.optJSONObject(index) ?: continue
            val topRight = obj.optJSONObject("topRightPercentage") ?: continue
            val bottomLeft = obj.optJSONObject("bottomLeftPercentage") ?: continue
            val x1 = topRight.float("x", 0f)
            val y1 = topRight.float("y", 0f)
            val x2 = bottomLeft.float("x", 0f)
            val y2 = bottomLeft.float("y", 0f)
            result += PreviewBlockArea(
                left = minOf(x1, x2),
                right = maxOf(x1, x2),
                bottom = minOf(y1, y2),
                top = maxOf(y1, y2),
                appearTime = obj.float("appearTime", 0f),
                enableTime = obj.float("enableTime", 0f),
                disableTime = obj.float("disableTime", 0f),
                disappearTime = obj.float("disappearTime", 0f),
                isSubtract = obj.optBoolean("isSubtract", false),
                moves = keyframes(obj.optJSONArray("moveEvents"), 3) { event, out, base ->
                    val position = event.optJSONObject("endPosition")
                    out[base] = event.float("time", 0f)
                    out[base + 1] = position?.float("x", 0f) ?: 0f
                    out[base + 2] = position?.float("y", 0f) ?: 0f
                },
                scales = keyframes(obj.optJSONArray("scaleEvents"), 3) { event, out, base ->
                    val scale = event.optJSONObject("scale")
                    out[base] = event.float("time", 0f)
                    out[base + 1] = scale?.float("x", 1f) ?: 1f
                    out[base + 2] = scale?.float("y", 1f) ?: 1f
                },
                rotates = keyframes(obj.optJSONArray("rotateEvents"), 4) { event, out, base ->
                    val anchor = event.optJSONObject("anchor")
                    out[base] = event.float("time", 0f)
                    out[base + 1] = event.float("rotation", 0f)
                    out[base + 2] = anchor?.float("x", 0.5f) ?: 0.5f
                    out[base + 3] = anchor?.float("y", 0.5f) ?: 0.5f
                },
            )
        }
        return result
    }

    private inline fun keyframes(
        array: JSONArray?,
        stride: Int,
        fill: (event: JSONObject, out: FloatArray, base: Int) -> Unit,
    ): FloatArray {
        if (array == null || array.length() == 0) return FloatArray(0)
        val data = FloatArray(array.length() * stride)
        var written = 0
        for (index in 0 until array.length()) {
            val event = array.optJSONObject(index) ?: continue
            if (written + stride > data.size) break
            fill(event, data, written)
            written += stride
        }
        return if (written == data.size) data else data.copyOf(written)
    }

    private fun parseSpeed(array: JSONArray?, beat: Float): SpeedTrack? {
        if (array == null || array.length() == 0) return null
        val data = FloatArray(array.length() * SpeedTrack.SPEED_STRIDE)
        var written = 0
        var floorPosition = 0f
        for (index in 0 until array.length()) {
            val event = array.optJSONObject(index) ?: continue
            val start = event.float("startTime", 0f) * beat
            val end = event.float("endTime", 0f) * beat
            val value = event.float("value", 1f)
            if (written == 0) floorPosition = start
            val base = written * SpeedTrack.SPEED_STRIDE
            data[base] = start
            data[base + 1] = end
            data[base + 2] = value
            data[base + 3] = floorPosition
            floorPosition += (end - start) * value
            written++
        }
        if (written == 0) return null
        return SpeedTrack(if (written * SpeedTrack.SPEED_STRIDE == data.size) data else data.copyOf(written * SpeedTrack.SPEED_STRIDE))
    }

    private fun parseEvents(
        array: JSONArray?,
        beat: Float,
        version: Int,
        isMove: Boolean,
    ): LineTrack? {
        if (array == null || array.length() == 0) return null
        val data = FloatArray(array.length() * LineTrack.STRIDE)
        var written = 0
        for (index in 0 until array.length()) {
            val event = array.optJSONObject(index) ?: continue
            var start = event.float("startTime", 0f)
            var end = event.float("endTime", 0f)
            var from = event.float("start", 0f)
            var to = event.float("end", 0f)
            var from2 = event.float("start2", 0f)
            var to2 = event.float("end2", 0f)
            if (isMove && version == 1) {
                // Old charts stored both axes in one number; the game splits
                // it into x / 880 (horizontal) and (x % 1000) / 520 (vertical).
                val fromRaw = from
                val toRaw = to
                from2 = (fromRaw % 1000f) / 520f
                to2 = (toRaw % 1000f) / 520f
                from = kotlin.math.floor(fromRaw / 1000f) / 880f
                to = kotlin.math.floor(toRaw / 1000f) / 880f
            }
            start *= beat
            end *= beat
            val base = written * LineTrack.STRIDE
            data[base] = start
            data[base + 1] = end
            data[base + 2] = from
            data[base + 3] = to
            data[base + 4] = from2
            data[base + 5] = to2
            written++
        }
        if (written == 0) return null
        return LineTrack(if (written * LineTrack.STRIDE == data.size) data else data.copyOf(written * LineTrack.STRIDE))
    }

    private fun parseNotes(array: JSONArray?, beat: Float, speed: SpeedTrack): List<PreviewNote> {
        if (array == null || array.length() == 0) return emptyList()
        val notes = ArrayList<PreviewNote>(array.length())
        for (index in 0 until array.length()) {
            val note = array.optJSONObject(index) ?: continue
            val type = note.optInt("type", 0)
            if (type < NoteType.TAP || type > NoteType.FLICK) continue
            val time = note.float("time", 0f) * beat
            val hold = (note.float("holdTime", 0f) * beat).coerceAtLeast(0f)
            // The tail's floor position comes from the line speed integrated
            // over the hold — the raw `holdTime` is only valid while the line
            // speed stays at 1.
            val holdUnits = if (hold > 0f) {
                (speed.positionY(time + hold) - speed.positionY(time)).coerceAtLeast(0f)
            } else {
                0f
            }
            notes += PreviewNote(
                type = type,
                time = time,
                hold = hold,
                x = note.float("positionX", 0f),
                floorPosition = note.float("floorPosition", 0f),
                speed = note.float("speed", 1f).let { if (it <= 0f) 1f else it },
                holdUnits = holdUnits,
            )
        }
        return notes
    }

    /** JSON number that degrades to [fallback] instead of NaN. */
    private fun JSONObject.float(key: String, fallback: Float): Float {
        val value = optDouble(key, fallback.toDouble())
        return if (value.isFinite()) value.toFloat() else fallback
    }
}

/**
 * Index of the keyframe that covers [time]: the first event whose end is not
 * before [time], or the last event when the timeline has already passed it.
 * Keyframes are sorted by time, so a binary search keeps preview frames cheap
 * even for charts with thousands of events.
 */
private fun search(data: FloatArray, count: Int, stride: Int, time: Float): Int {
    var low = 0
    var high = count - 1
    while (low < high) {
        val middle = (low + high) ushr 1
        if (data[middle * stride + 1] < time) low = middle + 1 else high = middle
    }
    return low
}
