package com.phigros.query.ui

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import com.phigros.query.R
import com.phigros.query.data.NoteType
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * Plays the official Phigros hit sounds with the lowest latency Android offers.
 *
 * The sounds are the addressable `TrackFile/SE/HitSong0..2` assets shipped by
 * Pigeon Games: [R.raw.hit_tap] for Tap/Hold, [R.raw.hit_drag] for Drag and
 * [R.raw.hit_flick] for Flick. The audio data is trimmed to start exactly on
 * the transient and preloaded into static low-latency [AudioTrack] voices, so
 * triggering a hit is just a `play()` call with no decoding or buffer queueing
 * delay. Several voices per sound allow chords / rapid streams to overlap
 * (same-frame chords are merged by the caller into one slightly louder voice
 * to avoid comb filtering).
 */
internal class HitSoundPlayer(context: Context) {

    private class Clip(
        val samples: ShortArray,
        val sampleRate: Int,
        val channelCount: Int,
    )

    private class Voice(private val clip: Clip) {
        private val track: AudioTrack? = runCatching {
            val format = AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(clip.sampleRate)
                .setChannelMask(
                    if (clip.channelCount == 1) AudioFormat.CHANNEL_OUT_MONO
                    else AudioFormat.CHANNEL_OUT_STEREO
                )
                .build()
            val bytes = clip.samples.size * Short.SIZE_BYTES
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_GAME)
                        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                        .build()
                )
                .setAudioFormat(format)
                .setBufferSizeInBytes(bytes)
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
                .build()
                .also { created ->
                    // MODE_STATIC reports STATE_NO_STATIC_DATA until the PCM is written,
                    // so only an uninitialized track is treated as a failure here.
                    if (created.state == AudioTrack.STATE_UNINITIALIZED) {
                        created.release()
                        throw IllegalStateException("AudioTrack not initialized")
                    }
                    created.write(clip.samples, 0, clip.samples.size)
                }
        }.getOrNull()

        fun play(volume: Float) {
            val output = track ?: return
            runCatching {
                if (output.playState == AudioTrack.PLAYSTATE_PLAYING) {
                    output.stop()
                }
                // MODE_STATIC keeps the PCM resident; reloadStaticData rewinds
                // the buffer to sample 0 without touching the mixer pipeline.
                output.reloadStaticData()
                output.setVolume(volume)
                output.play()
            }
        }

        fun release() {
            runCatching { track?.release() }
        }
    }

    private val pools: List<List<Voice>>
    private val nextVoice = IntArray(SOUND_COUNT)

    init {
        val clips = arrayOf(
            loadClip(context, R.raw.hit_tap),
            loadClip(context, R.raw.hit_drag),
            loadClip(context, R.raw.hit_flick),
        )
        pools = List(SOUND_COUNT) { index ->
            val clip = clips[index] ?: return@List emptyList()
            List(VOICE_COUNT[index]) { Voice(clip) }
        }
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
        val pool = pools[index]
        if (pool.isEmpty()) return
        val boost = (1f + CHORD_BOOST * (simultaneous - 1).coerceIn(0, 4)).coerceAtMost(1.5f)
        val volume = (MASTER_VOLUME * TYPE_GAIN[index] * boost).coerceIn(0f, 1f)
        val voiceIndex = nextVoice[index] % pool.size
        nextVoice[index] = voiceIndex + 1
        pool[voiceIndex].play(volume)
    }

    fun release() {
        pools.forEach { pool -> pool.forEach { it.release() } }
    }

    private fun loadClip(context: Context, resId: Int): Clip? = runCatching {
        val bytes = context.resources.openRawResource(resId).use { it.readBytes() }
        parseWav(bytes)
    }.getOrNull()

    /** Parses a standard RIFF/WAVE PCM16 file bundled in res/raw. */
    private fun parseWav(bytes: ByteArray): Clip? {
        if (bytes.size < 44) return null
        val buffer = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        if (buffer.int != 0x46464952) return null // "RIFF"
        buffer.int // overall size
        if (buffer.int != 0x45564157) return null // "WAVE"
        var channels = 0
        var sampleRate = 0
        var bits = 0
        var samples: ShortArray? = null
        while (buffer.remaining() >= 8) {
            val chunkId = buffer.int
            val chunkSize = buffer.int
            if (chunkSize < 0 || chunkSize > buffer.remaining()) return null
            when (chunkId) {
                0x20746d66 -> { // "fmt "
                    if (chunkSize < 16) return null
                    val format = buffer.short.toInt() and 0xFFFF
                    if (format != 1) return null // PCM only
                    channels = buffer.short.toInt() and 0xFFFF
                    sampleRate = buffer.int
                    buffer.int // byte rate
                    buffer.short // block align
                    bits = buffer.short.toInt() and 0xFFFF
                    buffer.position(buffer.position() + (chunkSize - 16))
                }
                0x61746164 -> { // "data"
                    if (bits != 16 || channels !in 1..2 || chunkSize % Short.SIZE_BYTES != 0) return null
                    val count = chunkSize / Short.SIZE_BYTES
                    val data = ShortArray(count)
                    buffer.asShortBuffer().get(data)
                    buffer.position(buffer.position() + chunkSize)
                    samples = data
                }
                else -> buffer.position(buffer.position() + chunkSize)
            }
            if (chunkSize and 1 == 1 && buffer.remaining() > 0) buffer.get()
        }
        val data = samples ?: return null
        if (channels == 0 || sampleRate <= 0) return null
        return Clip(data, sampleRate, channels)
    }

    private companion object {
        const val SOUND_COUNT = 3
        const val SOUND_TAP = 0
        const val SOUND_DRAG = 1
        const val SOUND_FLICK = 2

        /** Static voices per sound type; taps are shortest and most frequent. */
        val VOICE_COUNT = intArrayOf(4, 2, 2)

        const val MASTER_VOLUME = 0.55f

        /** Drag is quieter and Flick slightly softer, matching in-game balance. */
        val TYPE_GAIN = floatArrayOf(1f, 0.5f, 0.8f)
        const val CHORD_BOOST = 0.12f
    }
}
