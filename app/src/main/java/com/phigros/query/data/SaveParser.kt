package com.phigros.query.data

import java.util.Base64
import java.util.zip.ZipInputStream
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Parser for the TapTap / Phigros cloud save format.
 *
 * The save archive contains a `gameRecord` entry whose payload is
 * `version byte + raw AES-256-CBC(records)`.
 * Format reference: 7aGiven/PhigrosLibrary and catrong/phi-plugin.
 */
object SaveParser {

    private const val AES_KEY_BASE64 = "6Jaa0qVAJZuXkZCLiOa/Ax5tIZVu+taKUN1V1nqwkks="
    private const val AES_IV_BASE64 = "Kk/wisgNYwcAV8WVGMgyUw=="

    private val aesKey: ByteArray by lazy { Base64.getMimeDecoder().decode(AES_KEY_BASE64) }
    private val aesIv: ByteArray by lazy { Base64.getMimeDecoder().decode(AES_IV_BASE64) }

    val rankNames = listOf("EZ", "HD", "IN", "AT", "LEGACY")

    /** Extract the `gameRecord` entry out of the outer save zip. */
    fun extractGameRecord(zipBytes: ByteArray): ByteArray =
        extractEntry(zipBytes, "gameRecord")
            ?: throw IllegalStateException("云存档中未找到 gameRecord，请确认存档版本")

    /**
     * Decode `gameProgress`, the save entry that carries the current challenge
     * mode rank and the in-game currency ("Data", [KiB, MiB, GiB, TiB, PiB]).
     * It is part of the downloaded save file, so both values refresh together
     * with the chart records on every query.
     */
    fun parseGameProgress(zipBytes: ByteArray): GameProgress {
        val entry = extractEntry(zipBytes, "gameProgress") ?: return GameProgress()
        if (entry.size < 2) return GameProgress()
        val payload = runCatching { decryptPayload(entry.copyOfRange(1, entry.size)) }
            .getOrNull() ?: return GameProgress()
        val reader = ByteReader(payload)
        return runCatching {
            reader.u8()          // progress flags
            reader.readString()  // completed chapters
            reader.varInt()      // songUpdateInfo
            val challengeModeRank = reader.u16le()
            GameProgress(
                challengeModeRank = challengeModeRank,
                money = List(5) { reader.varInt() },
            )
        }.getOrDefault(GameProgress())
    }

    private fun extractEntry(zipBytes: ByteArray, entryName: String): ByteArray? {
        ZipInputStream(zipBytes.inputStream()).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                val name = entry.name.substringAfterLast('/')
                if (name == entryName) {
                    return zip.readBytes()
                }
                entry = zip.nextEntry
            }
        }
        return null
    }

    /**
     * Decode `gameRecord` into chart key -> [EZ, HD, IN, AT, LEGACY] level list.
     */
    fun parseGameRecord(entry: ByteArray): Map<String, List<LevelScore?>> {
        require(entry.size >= 2) { "存档数据不完整" }
        val version = entry[0].toInt() and 0xFF
        if (version != 1) {
            throw IllegalStateException("存档格式版本已更新（$version），暂无法解析")
        }
        val payload = decryptPayload(entry.copyOfRange(1, entry.size))
        val reader = ByteReader(payload)
        val songCount = reader.varInt()
        val result = LinkedHashMap<String, List<LevelScore?>>(songCount)
        while (reader.remaining > 0) {
            val key = reader.readString()
            reader.skipVarInt()
            val levelMask = reader.u8()
            val fcMask = reader.u8()
            val levels = arrayOfNulls<LevelScore>(5)
            for (level in 0..4) {
                if ((levelMask ushr level) and 1 == 1) {
                    val score = reader.i32le()
                    val accuracy = reader.f32le().toDouble()
                    val fullCombo = (score == 1_000_000 && kotlin.math.abs(accuracy - 100.0) < 0.0001) ||
                        ((fcMask ushr level) and 1 == 1)
                    levels[level] = LevelScore(score, accuracy, fullCombo)
                }
            }
            result[key] = levels.toList()
        }
        return result
    }

    /** Decode the LeanCloud `summary` string (base64 binary). */
    fun parseSummary(encoded: String?): SaveSummary {
        if (encoded.isNullOrBlank()) return SaveSummary()
        return runCatching {
            val reader = ByteReader(Base64.getMimeDecoder().decode(encoded))
            val saveVersion = reader.u8()
            val challengeModeRank = reader.u16le()
            val rankingScore = reader.f32le().toDouble()
            val gameVersion = reader.varInt()
            val avatar = reader.readString()
            SaveSummary(
                saveVersion = saveVersion,
                challengeModeRank = challengeModeRank,
                rankingScore = rankingScore,
                gameVersion = gameVersion,
                avatar = avatar,
            )
        }.getOrDefault(SaveSummary())
    }

    fun effectiveRks(accuracy: Double, difficulty: Double): Double {
        if (difficulty <= 0.0) return 0.0
        return when {
            accuracy >= 100.0 -> difficulty
            accuracy < 70.0 -> 0.0
            else -> {
                val ratio = (accuracy - 55.0) / 45.0
                difficulty * ratio * ratio
            }
        }
    }

    private fun decryptPayload(cipherText: ByteArray): ByteArray {
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(
            Cipher.DECRYPT_MODE,
            SecretKeySpec(aesKey, "AES"),
            IvParameterSpec(aesIv),
        )
        return cipher.doFinal(cipherText)
    }
}

/** Little-endian / varint reader matching PhigrosLibrary's ByteReader. */
internal class ByteReader(private val data: ByteArray) {

    var position: Int = 0
        private set

    val remaining: Int get() = data.size - position

    fun u8(): Int {
        check(position < data.size) { "存档数据越界" }
        return data[position++].toInt() and 0xFF
    }

    fun u16le(): Int = u8() or (u8() shl 8)

    fun i32le(): Int {
        val b0 = u8()
        val b1 = u8()
        val b2 = u8()
        val b3 = u8()
        return b0 or (b1 shl 8) or (b2 shl 16) or (b3 shl 24)
    }

    fun f32le(): Float = Float.fromBits(i32le())

    fun varInt(): Int {
        val first = u8()
        return if (first > 127) {
            (first and 0x7F) or (u8() shl 7)
        } else {
            first
        }
    }

    fun skipVarInt() {
        varInt()
    }

    fun readString(): String {
        val length = varInt()
        check(position + length <= data.size) { "存档字符串越界" }
        val value = String(data, position, length, Charsets.UTF_8)
        position += length
        return value
    }
}
