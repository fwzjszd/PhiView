package com.phigros.query.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Base64
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

class SaveParserTest {

    private val key = Base64.getDecoder().decode("6Jaa0qVAJZuXkZCLiOa/Ax5tIZVu+taKUN1V1nqwkks=")
    private val iv = Base64.getDecoder().decode("Kk/wisgNYwcAV8WVGMgyUw==")

    @Test
    fun parsesSyntheticGameRecord() {
        val plain = ByteArrayOutputStream()
        writeVarInt(plain, 2)

        writeString(plain, "Credits.Frums.0")
        writeVarInt(plain, 0)
        plain.write(0b1111)
        plain.write(0b1010)
        writeLevel(plain, 1_000_000, 100f)
        writeLevel(plain, 999_999, 99.5f)
        writeLevel(plain, 950_000, 98f)
        writeLevel(plain, 900_000, 95f)

        writeString(plain, "Glaciaxion.SunsetRay.0")
        writeVarInt(plain, 0)
        plain.write(0b0111)
        plain.write(0b0000)
        writeLevel(plain, 1_000_000, 100f)
        writeLevel(plain, 900_000, 96f)
        writeLevel(plain, 800_000, 88f)

        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
        val encrypted = cipher.doFinal(plain.toByteArray())

        val entry = ByteArrayOutputStream().apply {
            write(1) // record version
            write(encrypted) // raw AES-CBC ciphertext, not Base64
        }.toByteArray()

        val record = SaveParser.parseGameRecord(entry)

        assertEquals(2, record.size)
        val credits = record.getValue("Credits.Frums.0")
        assertEquals(1_000_000, credits[0]!!.score)
        assertEquals(100.0, credits[0]!!.accuracy, 0.001)
        assertTrue(credits[0]!!.fullCombo)
        assertTrue(credits[1]!!.fullCombo) // FC bit
        assertEquals(98.0, credits[2]!!.accuracy, 0.001)
        assertNull(credits[4])

        val glaciaxion = record.getValue("Glaciaxion.SunsetRay.0")
        assertNull(glaciaxion[3])
        assertEquals(800_000, glaciaxion[2]!!.score)
    }

    @Test
    fun parsesSummaryPayload() {
        val summary = ByteArrayOutputStream().apply {
            write(2) // save version
            write(0xBD) // 445 little endian
            write(0x01)
            writeFloatLE(this, 15.35f)
            writeVarInt(this, 100) // game version
            writeString(this, "avatar_1")
            repeat(4) { writeShortLE(this, 10) }
            repeat(4) { writeShortLE(this, 5) }
            repeat(4) { writeShortLE(this, 2) }
        }.toByteArray()

        val parsed = SaveParser.parseSummary(Base64.getEncoder().encodeToString(summary))
        assertEquals(2, parsed.saveVersion)
        assertEquals(445, parsed.challengeModeRank)
        assertEquals(15.35, parsed.rankingScore, 0.001)
        assertEquals(100, parsed.gameVersion)
        assertEquals("avatar_1", parsed.avatar)
    }

    @Test
    fun parsesGameProgressChallengeRankAndMoney() {
        val payload = ByteArrayOutputStream().apply {
            write(0b0001) // packed progress flags
            writeString(this, "") // completed chapters
            writeVarInt(this, 3) // songUpdateInfo
            writeShortLE(this, 445) // challengeModeRank
            repeat(5) { writeVarInt(this, 10) } // KiB / MiB / GiB / TiB / PiB
        }.toByteArray()

        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.ENCRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
        val encrypted = cipher.doFinal(payload)
        val entry = ByteArrayOutputStream().apply {
            write(1) // entry version
            write(encrypted)
        }.toByteArray()

        val zip = ByteArrayOutputStream().apply {
            ZipOutputStream(this).use { stream ->
                stream.putNextEntry(ZipEntry("gameProgress"))
                stream.write(entry)
                stream.closeEntry()
            }
        }.toByteArray()

        val progress = SaveParser.parseGameProgress(zip)
        assertEquals(445, progress.challengeModeRank)
        assertEquals(listOf(10, 10, 10, 10, 10), progress.money)
    }

    @Test
    fun computesEffectiveRks() {
        assertEquals(15.8, SaveParser.effectiveRks(100.0, 15.8), 0.0001)
        assertEquals(0.0, SaveParser.effectiveRks(69.9, 15.0), 0.0001)
        val expected = 15.0 * ((99.0 - 55.0) / 45.0) * ((99.0 - 55.0) / 45.0)
        assertEquals(expected, SaveParser.effectiveRks(99.0, 15.0), 0.0001)
    }

    private fun writeLevel(stream: ByteArrayOutputStream, score: Int, acc: Float) {
        writeIntLE(stream, score)
        writeFloatLE(stream, acc)
    }

    private fun writeString(stream: ByteArrayOutputStream, value: String) {
        val bytes = value.toByteArray(Charsets.UTF_8)
        writeVarInt(stream, bytes.size)
        stream.write(bytes)
    }

    private fun writeVarInt(stream: ByteArrayOutputStream, value: Int) {
        if (value > 127) {
            stream.write((value and 0x7F) or 0x80)
            stream.write(value ushr 7)
        } else {
            stream.write(value)
        }
    }

    private fun writeIntLE(stream: ByteArrayOutputStream, value: Int) {
        stream.write(value and 0xFF)
        stream.write((value ushr 8) and 0xFF)
        stream.write((value ushr 16) and 0xFF)
        stream.write((value ushr 24) and 0xFF)
    }

    private fun writeFloatLE(stream: ByteArrayOutputStream, value: Float) {
        val bytes = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putFloat(value).array()
        stream.write(bytes)
    }

    private fun writeShortLE(stream: ByteArrayOutputStream, value: Int) {
        stream.write(value and 0xFF)
        stream.write((value ushr 8) and 0xFF)
    }
}
