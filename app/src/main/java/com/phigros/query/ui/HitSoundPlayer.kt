package com.phigros.query.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import com.phigros.query.R
import com.phigros.query.data.NoteType

/**
 * Plays the official Phigros hit sounds with low latency.
 *
 * The sounds are the addressable `TrackFile/SE/HitSong0..2` assets shipped by
 * Pigeon Games: [R.raw.hit_tap] for Tap/Hold, [R.raw.hit_drag] for Drag and
 * [R.raw.hit_flick] for Flick. All three are preloaded into a [SoundPool] so
 * triggering a hit is just a `play()` call; streams may overlap (the pool caps
 * polyphony at [MAX_STREAMS]) and same-frame chords are merged by the caller
 * into one slightly louder voice to avoid comb filtering.
 */
internal class HitSoundPlayer(context: Context) {

    private val soundPool: SoundPool = SoundPool.Builder()
        .setMaxStreams(MAX_STREAMS)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_GAME)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        .build()

    private val loaded = BooleanArray(SOUND_COUNT)
    private val soundIds = IntArray(SOUND_COUNT) { 0 }

    init {
        soundPool.setOnLoadCompleteListener { _, sampleId, status ->
            val index = soundIds.indexOf(sampleId)
            if (index >= SOUND_TAP && index <= SOUND_FLICK && status == 0) {
                loaded[index] = true
            }
        }
        soundIds[SOUND_TAP] = soundPool.load(context, R.raw.hit_tap, 1)
        soundIds[SOUND_DRAG] = soundPool.load(context, R.raw.hit_drag, 1)
        soundIds[SOUND_FLICK] = soundPool.load(context, R.raw.hit_flick, 1)
    }

    /**
     * Plays the click for a note [type]; [simultaneous] is how many notes of
     * that same sound arrived in the same frame (chords share one voice).
     */
    fun play(type: Int, simultaneous: Int = 1) {
        val index = when (type) {
            NoteType.DRAG -> SOUND_DRAG
            NoteType.FLICK -> SOUND_FLICK
            else -> SOUND_TAP
        }
        if (!loaded[index]) return
        val id = soundIds[index]
        if (id <= 0) return
        val boost = (1f + CHORD_BOOST * (simultaneous - 1).coerceIn(0, 4)).coerceAtMost(1.5f)
        val volume = (MASTER_VOLUME * TYPE_GAIN[index] * boost).coerceIn(0f, 1f)
        soundPool.play(id, volume, volume, 1, 0, 1f)
    }

    fun release() {
        soundPool.release()
    }

    private companion object {
        const val SOUND_COUNT = 3
        const val SOUND_TAP = 0
        const val SOUND_DRAG = 1
        const val SOUND_FLICK = 2

        const val MAX_STREAMS = 8
        const val MASTER_VOLUME = 0.55f

        /** Drag is quieter and Flick slightly softer, matching in-game balance. */
        val TYPE_GAIN = floatArrayOf(1f, 0.5f, 0.8f)
        const val CHORD_BOOST = 0.12f
    }
}
