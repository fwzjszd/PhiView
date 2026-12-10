package com.phigros.query.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.net.UnknownHostException
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.net.ssl.SSLException

/**
 * Queries the TapTap cloud save of Phigros and converts it into a score report.
 *
 * API flow documented by 7aGiven/PhigrosLibrary and catrong/phi-plugin:
 *  users/me -> gamesaves -> gameFile (zip) -> gameRecord (AES) -> RKS / Best 27.
 */
class PhigrosClient(context: Context) {

    private val songDatabase = SongDatabase(context.applicationContext)
    private val tagDatabase = TagDatabase(context.applicationContext)

    suspend fun query(sessionToken: String, global: Boolean): QueryResult = withContext(Dispatchers.IO) {
        val credentials = if (global) GLOBAL else CN
        try {
            val user = requestJson(
                url = "${credentials.baseUrl}/users/me",
                session = sessionToken,
                credentials = credentials,
            )
            val objectId = user.optString("objectId")
            if (objectId.isBlank()) throw IOException("Session Token 对应的账号信息无效")

            val playerName = user.optString("nickname")
                .ifBlank { user.optString("username") }
                .ifBlank { "Phigros Player" }

            val where = """{"user":{"__type":"Pointer","className":"_User","objectId":"$objectId"}}"""
            val savesUrl = buildString {
                append(credentials.baseUrl).append("/gamesaves/?skip=0&limit=100")
                append("&where=").append(URLEncoder.encode(where, "UTF-8"))
                append("&include=cover,gameFile")
            }
            val saves = requestJson(savesUrl, sessionToken, credentials)
                .optJSONArray("results")
                ?: throw IOException("云存档列表为空，请先在 Phigros 中上传存档")

            var latest: JSONObject? = null
            var latestTime = ""
            val rksHistory = ArrayList<RksPoint>()
            for (index in 0 until saves.length()) {
                val item = saves.optJSONObject(index) ?: continue
                if (item.optJSONObject("gameFile") == null) continue
                val modified = saveTimestamp(item)
                val historySummary = SaveParser.parseSummary(
                    item.optString("summary").takeIf { it.isNotBlank() },
                )
                if (historySummary.rankingScore > 0.0 && modified.isNotBlank()) {
                    val timestamp = runCatching {
                        Instant.parse(modified).toEpochMilli()
                    }.getOrDefault(0L)
                    if (timestamp > 0L) {
                        rksHistory += RksPoint(timestamp, historySummary.rankingScore)
                    }
                }
                if (latest == null || modified > latestTime) {
                    latest = item
                    latestTime = modified
                }
            }
            val save = latest ?: throw IOException("未找到可用的云存档，请确认已开启云存档同步")
            val history = rksHistory
                .sortedBy { it.timestamp }
                .distinctBy { it.timestamp }

            val summary = SaveParser.parseSummary(save.optString("summary").takeIf { it.isNotBlank() })
            val saveUrl = save.getJSONObject("gameFile").optString("url")
            if (saveUrl.isBlank()) throw IOException("云存档下载地址无效")

            val zipBytes = requestBytes(saveUrl)
            val recordBytes = SaveParser.extractGameRecord(zipBytes)
            val charts = SaveParser.parseGameRecord(recordBytes)
            // The challenge rank lives in gameProgress, which is downloaded
            // with the save itself; reading it here keeps it in sync with the
            // rest of the freshly parsed data instead of the cloud summary.
            val progress = SaveParser.parseGameProgress(zipBytes)

            songDatabase.ensureLoaded()
            val missingSongs = charts.keys.filter { songDatabase.find(it) == null }
            if (missingSongs.isNotEmpty()) {
                songDatabase.fetchMissing(missingSongs)
            }
            val records = ArrayList<ScoreRecord>(charts.size * 2)
            charts.forEach { (key, levels) ->
                val info = songDatabase.find(key)
                // Slots 0..4: EZ / HD / IN / AT / LEGACY. Legacy charts still hold
                // scores in the save but never participate in RKS or B30.
                for (level in 0..4) {
                    val score = levels.getOrNull(level) ?: continue
                    val rank = SaveParser.rankNames[level]
                    val difficulty = info?.difficulties?.get(rank) ?: 0.0
                    records += ScoreRecord(
                        songId = key,
                        songName = info?.name ?: key.substringBeforeLast('.'),
                        composer = info?.composer.orEmpty(),
                        rank = rank,
                        difficulty = difficulty,
                        score = score.score,
                        accuracy = score.accuracy,
                        effectiveRks = SaveParser.effectiveRks(score.accuracy, difficulty),
                        fullCombo = score.fullCombo,
                    )
                }
            }

            // Official ranking only uses the four regular difficulties.
            val rankedRecords = records.filter { it.rank != "LEGACY" }
            val ranked = rankedRecords.sortedWith(
                compareByDescending<ScoreRecord> { it.effectiveRks }
                    .thenByDescending { it.score },
            )
            // Official RKS / phi-plugin: P1-P3 (three highest phi charts) plus
            // B1-B27 (top 27 of all records) = 30 slots. A phi chart may therefore
            // appear both as P1-P3 and again inside B1-B27.
            val best = ranked.take(30)
            val best27Records = ranked.take(27)
            val phiRecords = rankedRecords
                .filter { it.isPhi }
                .sortedWith(
                    compareByDescending<ScoreRecord> { it.effectiveRks }
                        .thenByDescending { it.score },
                )
                .take(3)
            val b30Slots = phiRecords + best27Records
            // B28-B30 complete the Best 30 list for reference only; they never
            // take part in the RKS calculation.
            val b30Extra = best.drop(27)
            val best30Average = if (best.isEmpty()) {
                0.0
            } else {
                best.sumOf { it.effectiveRks } / best.size
            }
            val top27 = best27Records.sumOf { it.effectiveRks }
            val phiContribution = phiRecords.sumOf { it.effectiveRks }
            val computedRks = (top27 + phiContribution) / 30.0
            // The histogram average is the average of the 30 official slots, so it
            // always equals RKS even when the player has fewer than 30 records.
            val b30Average = computedRks
            val rksBase = summary.rankingScore.takeIf { it > 0.0 } ?: computedRks
            val analysis = ChartAnalyzer.analyze(rankedRecords, rksBase, tagDatabase)
            val recommendations = TagRecommender.recommend(
                analysis = analysis,
                records = rankedRecords,
                tags = tagDatabase,
                songs = songDatabase,
                playerRks = rksBase,
            )

            val statsByDifficulty = SaveParser.rankNames.take(4).map { rank ->
                val rankRecords = rankedRecords.filter { it.rank == rank }
                DifficultyStat(
                    rank = rank,
                    clearCount = rankRecords.count { it.score >= 700_000 },
                    fullComboCount = rankRecords.count { it.fullCombo },
                    phiCount = rankRecords.count { it.isPhi },
                )
            }

            QueryResult(
                playerName = playerName,
                avatar = summary.avatar.orEmpty(),
                rankingScore = summary.rankingScore.takeIf { it > 0.0 } ?: computedRks,
                computedRks = computedRks,
                challengeModeRank = progress.challengeModeRank
                    .takeIf { it > 0 }
                    ?: summary.challengeModeRank,
                updatedAt = formatTime(saveTimestamp(save)),
                best = best,
                b30Slots = b30Slots,
                phiSlotCount = phiRecords.size,
                b30Extra = b30Extra,
                best30Average = best30Average,
                b30Average = b30Average,
                playedCount = rankedRecords.size,
                phiCount = rankedRecords.count { it.isPhi },
                fullComboCount = rankedRecords.count { it.fullCombo },
                statsByDifficulty = statsByDifficulty,
                money = progress.money,
                analysis = analysis,
                recommendations = recommendations,
                rksHistory = history,
                allRecords = records,
            )
        } catch (e: SocketTimeoutException) {
            throw IOException("网络连接超时，请检查网络后重试", e)
        } catch (e: UnknownHostException) {
            throw IOException("无法连接到 TapTap 服务器，请检查网络", e)
        } catch (e: SSLException) {
            throw IOException("安全连接失败，请稍后重试", e)
        }
    }

    private fun requestJson(
        url: String,
        session: String,
        credentials: Credentials,
    ): JSONObject = JSONObject(requestText(url, session, credentials))

    private fun requestText(
        url: String,
        session: String?,
        credentials: Credentials? = null,
    ): String {
        val connection = open(url, session, credentials)
        return try {
            val code = connection.responseCode
            if (code !in 200..299) {
                val detail = connection.errorStream?.bufferedReader()?.use { it.readText() }.orEmpty()
                throw IOException(httpErrorMessage(code, detail))
            }
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    private fun requestBytes(url: String): ByteArray {
        val connection = open(url, session = null, credentials = null)
        return try {
            val code = connection.responseCode
            if (code !in 200..299) throw IOException("云存档下载失败（HTTP $code）")
            connection.inputStream.use { it.readBytes() }
        } finally {
            connection.disconnect()
        }
    }

    private fun open(
        url: String,
        session: String?,
        credentials: Credentials?,
    ): HttpURLConnection {
        val connection = URL(url).openConnection() as HttpURLConnection
        connection.connectTimeout = 15_000
        connection.readTimeout = 45_000
        connection.requestMethod = "GET"
        connection.setRequestProperty("Accept", "application/json")
        connection.setRequestProperty("User-Agent", "LeanCloud-CSharp-SDK/1.0.3")
        if (credentials != null) {
            connection.setRequestProperty("X-LC-Id", credentials.appId)
            connection.setRequestProperty("X-LC-Key", credentials.appKey)
        }
        if (!session.isNullOrBlank()) {
            connection.setRequestProperty("X-LC-Session", session)
        }
        return connection
    }

    private fun httpErrorMessage(code: Int, detail: String): String = when (code) {
        400 -> "请求被服务器拒绝，请检查 Session Token"
        401, 403 -> "Session Token 无效或已过期，请重新获取"
        404 -> "未找到云存档，请先在 Phigros 中同步存档"
        429 -> "请求过于频繁，请稍后再试"
        in 500..599 -> "TapTap 服务器暂时不可用（HTTP $code）"
        else -> if (detail.isBlank()) "网络请求失败（HTTP $code）" else "网络请求失败（HTTP $code）"
    }

    /** Extracts an ISO timestamp from a LeanCloud date, which may be an object like {"iso": "..."}. */
    private fun dateValue(value: Any?): String = when (value) {
        is JSONObject -> value.optString("iso")
        is String -> value
        else -> ""
    }

    private fun saveTimestamp(item: JSONObject): String =
        dateValue(item.opt("modifiedAt"))
            .ifBlank { dateValue(item.opt("updatedAt")) }
            .ifBlank { dateValue(item.opt("createdAt")) }

    private fun formatTime(raw: String): String {
        if (raw.isBlank()) return "未知时间"
        val zoned = DateTimeFormatter.ofPattern(SAVE_TIME_PATTERN, Locale.US)
            .withZone(ZoneId.systemDefault())
        val instant = runCatching { Instant.parse(raw) }.getOrNull()
        if (instant != null) return zoned.format(instant)
        // LeanCloud might omit the timezone designator; still render the same
        // unambiguous 24-hour clock instead of falling back to the raw string.
        val offset = runCatching { OffsetDateTime.parse(raw) }.getOrNull()
        if (offset != null) return zoned.format(offset.toInstant())
        val local = runCatching { LocalDateTime.parse(raw) }.getOrNull()
        if (local != null) return zoned.format(local.atZone(ZoneId.systemDefault()))
        return raw
    }

    private data class Credentials(
        val baseUrl: String,
        val appId: String,
        val appKey: String,
    )

    private companion object {
        const val SAVE_TIME_PATTERN = "yyyy/MM/dd HH:mm"

        val CN = Credentials(
            baseUrl = "https://rak3ffdi.cloud.tds1.tapapis.cn/1.1",
            appId = "rAK3FfdieFob2Nn8Am",
            appKey = "Qr9AEqtuoSVS3zeD6iVbM4ZC0AtkJcQ89tywVyi0",
        )
        val GLOBAL = Credentials(
            baseUrl = "https://kviehlel.cloud.ap-sg.tapapis.com/1.1",
            appId = "kviehleldgxsagpozb",
            appKey = "tG9CTm0LDD736k9HMM9lBZrbeBGRmUkjSfNLDNib",
        )
    }
}
