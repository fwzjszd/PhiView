package com.phigros.query.data

import org.json.JSONArray
import org.json.JSONObject

/** Note kinds drawn by the preview, matching the `type` field of the chart format. */
enum class NoteType { TAP, DRAG, HOLD, FLICK }

/** One note of a judge line, already converted to seconds of music time. */
class PreviewNote(
    val type: NoteType,
    val time: Float,
    val positionX: Float,
    val holdSeconds: Float,
    /** Per-note speed multiplier. */
    val speed: Float,
    /** Distance travelled by the judge line when the note reaches it. */
    val floorPosition: Float,
)

/**
 * One judge line plus its notes.
 *
 * Events are stored as flat keyframe arrays so a frame can binary search them:
 * moves use `[time, x, y]`, rotations and disappear events `[time, value]`,
 * speed events `[startSeconds, endSeconds, speed, floorAtStart]`.
 */
class PreviewLine(
    val notesAbove: List<PreviewNote>,
    val notesBelow: List<PreviewNote>,
    private val moves: FloatArray,
    private val rotates: FloatArray,
    private val disappears: FloatArray,
    private val speeds: FloatArray,
) {
    fun x(time: Float): Float = keyframeAt(moves, 3, time, 1, 0.5f)

    fun y(time: Float): Float = keyframeAt(moves, 3, time, 2, 0.5f)

    fun rotation(time: Float): Float = keyframeAt(rotates, 2, time, 1, 0f)

    fun alpha(time: Float): Float = keyframeAt(disappears, 2, time, 1, 1f)

    /** Distance the line has travelled at [time]; negative times count nothing. */
    fun floorAt(time: Float): Float {
        if (speeds.isEmpty()) return 0f
        var floor = speeds[3]
        for (index in 0 until speeds.size / 4) {
            val base = index * 4
            val start = speeds[base]
            val end = speeds[base + 1]
            val speed = speeds[base + 2]
            if (time <= start) return speeds[base + 3]
            floor = speeds[base + 3] + (minOf(time, end) - start) * speed
            if (time < end) return floor
        }
        return floor
    }
}

/** One "noise field" block, the `blockAreaList` entry Phigros 4.0.0 added. */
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
    /** `[time, x, y]` — centre of the block as a fraction of the screen. */
    private val moves: FloatArray,
    /** `[time, scaleX, scaleY]`. */
    private val scales: FloatArray,
    /** `[time, degrees, anchorX, anchorY]`. */
    private val rotates: FloatArray,
) {
    fun alpha(time: Float): Float {
        if (time < appearTime || time >= disappearTime) return 0f
        val fade = (enableTime - appearTime).coerceIn(0f, FADE_IN_SECONDS)
        if (fade <= 0f) return 1f
        return ((time - appearTime) / fade).coerceIn(0f, 1f)
    }

    /** Ready blocks blink three times before they turn solid, like the game does. */
    fun isBlinking(time: Float): Boolean =
        time < enableTime && enableTime - time <= BLINK_WINDOW && alpha(time) >= 1f

    fun centerX(time: Float): Float = keyframeAt(moves, 3, time, 1, (left + right) / 2f)

    fun centerY(time: Float): Float = keyframeAt(moves, 3, time, 2, (bottom + top) / 2f)

    fun scaleX(time: Float): Float = keyframeAt(scales, 3, time, 1, 1f)

    fun scaleY(time: Float): Float = keyframeAt(scales, 3, time, 2, 1f)

    fun rotation(time: Float): Float = keyframeAt(rotates, 4, time, 1, 0f)

    fun anchorX(time: Float): Float = keyframeAt(rotates, 4, time, 2, centerX(time))

    fun anchorY(time: Float): Float = keyframeAt(rotates, 4, time, 3, centerY(time))

    private companion object {
        const val FADE_IN_SECONDS = 0.5f
        const val BLINK_WINDOW = 0.5f
    }
}

/** Everything the preview tab needs from one chart file. */
class ChartPreview(
    val bpm: Float,
    val duration: Float,
    val noteCount: Int,
    val lines: List<PreviewLine>,
    val blockAreas: List<PreviewBlockArea>,
) {
    companion object {
        /** Music time cannot exceed this; keeps a broken chart from hanging the UI. */
        private const val MAX_SECONDS = 3600f

        /** One unit of the chart format is 1/32 of a beat, so T -> seconds is T * 1.875 / BPM. */
        private const val UNIT_TO_BEAT = 1.875f

        fun parse(json: String): ChartPreview? = runCatching {
            val root = JSONObject(json)
            val lineArray = root.optJSONArray("judgeLineList") ?: return@runCatching null
            val lines = ArrayList<PreviewLine>(lineArray.length())
            var noteCount = 0
            var duration = 0f
            var bpm = 0f
            for (index in 0 until lineArray.length()) {
                val lineJson = lineArray.optJSONObject(index) ?: continue
                val lineBpm = lineJson.float("bpm", 0f)
                if (lineBpm <= 0f) continue
                if (bpm == 0f) bpm = lineBpm
                val secondsPerUnit = UNIT_TO_BEAT / lineBpm
                val speeds = parseSpeeds(lineJson.optJSONArray("speedEvents"), secondsPerUnit)
                val notesAbove = parseNotes(lineJson.optJSONArray("notesAbove"), secondsPerUnit, speeds)
                val notesBelow = parseNotes(lineJson.optJSONArray("notesBelow"), secondsPerUnit, speeds)
                noteCount += notesAbove.size + notesBelow.size
                notesAbove.forEach { duration = maxOf(duration, it.time + it.holdSeconds) }
                notesBelow.forEach { duration = maxOf(duration, it.time + it.holdSeconds) }
                lines += PreviewLine(
                    notesAbove = notesAbove,
                    notesBelow = notesBelow,
                    moves = parseMoves(lineJson.optJSONArray("judgeLineMoveEvents"), secondsPerUnit),
                    rotates = parseScalar(lineJson.optJSONArray("judgeLineRotateEvents"), secondsPerUnit),
                    disappears = parseScalar(lineJson.optJSONArray("judgeLineDisappearEvents"), secondsPerUnit),
                    speeds = speeds,
                )
            }
            if (lines.isEmpty()) return@runCatching null
            ChartPreview(
                bpm = bpm,
                duration = (duration + 1.5f).coerceAtMost(MAX_SECONDS),
                noteCount = noteCount,
                lines = lines,
                blockAreas = parseBlockAreas(root.optJSONArray("blockAreaList")),
            )
        }.getOrNull()

        private fun parseSpeeds(array: JSONArray?, secondsPerUnit: Float): FloatArray {
            if (array == null || array.length() == 0) return FloatArray(0)
            val data = FloatArray(array.length() * 4)
            var floor = 0f
            var written = 0
            for (index in 0 until array.length()) {
                val event = array.optJSONObject(index) ?: continue
                val start = timeValue(event.opt("startTime")) * secondsPerUnit
                val end = timeValue(event.opt("endTime")) * secondsPerUnit
                val speed = event.float("value", 0f)
                data[written] = start
                data[written + 1] = end
                data[written + 2] = speed
                data[written + 3] = floor
                written += 4
                floor += (end - start) * speed
            }
            return if (written == data.size) data else data.copyOf(written)
        }

        private fun parseNotes(
            array: JSONArray?,
            secondsPerUnit: Float,
            speeds: FloatArray,
        ): List<PreviewNote> {
            if (array == null || array.length() == 0) return emptyList()
            val notes = ArrayList<PreviewNote>(array.length())
            for (index in 0 until array.length()) {
                val note = array.optJSONObject(index) ?: continue
                val time = timeValue(note.opt("time")) * secondsPerUnit
                if (time > ChartPreview.MAX_SECONDS) continue
                val type = when (note.optInt("type", 0)) {
                    1 -> NoteType.TAP
                    2 -> NoteType.DRAG
                    3 -> NoteType.HOLD
                    4 -> NoteType.FLICK
                    else -> continue
                }
                val holdSeconds = if (type == NoteType.HOLD) {
                    timeValue(note.opt("holdTime")) * secondsPerUnit
                } else {
                    0f
                }
                notes += PreviewNote(
                    type = type,
                    time = time,
                    positionX = note.float("positionX", 0.5f),
                    holdSeconds = holdSeconds,
                    speed = note.float("speed", 1f),
                    floorPosition = floorAt(speeds, time),
                )
            }
            return notes
        }

        private fun floorAt(speeds: FloatArray, time: Float): Float {
            if (speeds.isEmpty()) return 0f
            var floor = speeds[3]
            for (index in 0 until speeds.size / 4) {
                val base = index * 4
                val start = speeds[base]
                val end = speeds[base + 1]
                if (time <= start) return speeds[base + 3]
                floor = speeds[base + 3] + (minOf(time, end) - start) * speeds[base + 2]
                if (time < end) return floor
            }
            return floor
        }

        private fun parseMoves(array: JSONArray?, secondsPerUnit: Float): FloatArray {
            if (array == null || array.length() == 0) return FloatArray(0)
            val data = FloatArray(array.length() * 3)
            var written = 0
            for (index in 0 until array.length()) {
                val event = array.optJSONObject(index) ?: continue
                val end = event.optJSONObject("end")
                data[written] = timeValue(event.opt("endTime")) * secondsPerUnit
                data[written + 1] = end?.float("x", 0.5f) ?: 0.5f
                data[written + 2] = end?.float("y", 0.5f) ?: 0.5f
                written += 3
            }
            return if (written == data.size) data else data.copyOf(written)
        }

        private fun parseScalar(array: JSONArray?, secondsPerUnit: Float): FloatArray {
            if (array == null || array.length() == 0) return FloatArray(0)
            val data = FloatArray(array.length() * 2)
            var written = 0
            for (index in 0 until array.length()) {
                val event = array.optJSONObject(index) ?: continue
                data[written] = timeValue(event.opt("endTime")) * secondsPerUnit
                data[written + 1] = event.float("end", 0f)
                written += 2
            }
            return if (written == data.size) data else data.copyOf(written)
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
                    moves = blockKeyframes(obj.optJSONArray("moveEvents"), 3) { event, out, base ->
                        val position = event.optJSONObject("endPosition")
                        out[base] = event.float("time", 0f)
                        out[base + 1] = position?.float("x", 0f) ?: 0f
                        out[base + 2] = position?.float("y", 0f) ?: 0f
                    },
                    scales = blockKeyframes(obj.optJSONArray("scaleEvents"), 3) { event, out, base ->
                        val scale = event.optJSONObject("scale")
                        out[base] = event.float("time", 0f)
                        out[base + 1] = scale?.float("x", 1f) ?: 1f
                        out[base + 2] = scale?.float("y", 1f) ?: 1f
                    },
                    rotates = blockKeyframes(obj.optJSONArray("rotateEvents"), 4) { event, out, base ->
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

        private inline fun blockKeyframes(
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

        /** Chart times are `[integer, numerator, denominator]` in 1/32 beat units. */
        private fun timeValue(any: Any?): Float = when (any) {
            null -> 0f
            is Number -> any.toFloat()
            is JSONArray -> when {
                any.length() >= 3 && any.optDouble(2) != 0.0 ->
                    any.optDouble(0).toFloat() + any.optDouble(1).toFloat() / any.optDouble(2).toFloat()
                any.length() >= 1 -> any.optDouble(0).toFloat()
                else -> 0f
            }
            is JSONObject -> timeValue(any.opt("value"))
            else -> 0f
        }
    }
}

/**
 * Value of [slot] in a `[time, value, value2, …]` keyframe array at [time],
 * interpolated linearly from the previous keyframe.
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

/** Absolute difference helper kept for the preview's fade-out maths. */
private fun JSONObject.float(key: String, fallback: Float): Float =
    if (has(key) && !isNull(key)) optDouble(key, fallback.toDouble()).toFloat() else fallback
