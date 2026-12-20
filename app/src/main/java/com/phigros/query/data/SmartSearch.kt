package com.phigros.query.data

import java.util.Locale
import kotlin.math.abs

/**
 * Lightweight, fully offline "natural language -> structured query" engine for
 * the song search page. No model, no network: a small set of Chinese/English
 * keywords is parsed into numeric conditions (BPM, chart constant, duration,
 * note count), a difficulty constraint, a composer/title/tag filter, and a
 * human-readable explanation that is shown back to the user.
 *
 * Design goal: cover the "small questions" players actually ask, e.g.
 * "bpm最接近138", "定数13以上的IN", "时长超过3分钟", "曲师是Frums".
 */

/** A song enriched with the fields the smart query can look at. */
data class SmartSong(
    val info: SongInfo,
    val bpm: Double?,
    val lengthSeconds: Int?,
    val notes: Map<String, NoteCounts>,
    val tagNamesByRank: Map<String, Set<String>>,
) {
    val name: String get() = info.name
    val composer: String get() = info.composer
    val difficulties: Map<String, Double> get() = info.difficulties
}

enum class SmartField { BPM, CONST, LENGTH, NOTES }

enum class SmartRelation { NEAREST, MIN, MAX, EQ }

data class SmartCondition(
    val field: SmartField,
    val relation: SmartRelation,
    val value: Double,
    val rank: String? = null,
)

data class SmartQuery(
    val conditions: List<SmartCondition> = emptyList(),
    val rank: String? = null,
    val composer: String? = null,
    val title: String? = null,
    val tags: List<String> = emptyList(),
    val explanation: String = "",
    val hasStructure: Boolean = false,
)

object SmartSearch {

    private data class FieldWords(val field: SmartField, val words: List<String>)

    private val FIELD_WORDS = listOf(
        FieldWords(SmartField.BPM, listOf("bpm", "速度", "曲速", "speed", "bps")),
        FieldWords(SmartField.CONST, listOf("定数", "系数", "难度分", "const", "等级")),
        FieldWords(SmartField.LENGTH, listOf("时长", "长度", "多长", "几分钟", "duration", "length")),
        FieldWords(SmartField.NOTES, listOf("物量", "音符", "note", "键数", "键型数")),
    )

    private val RANK_WORDS = listOf(
        "EZ" to listOf("ez", "easy", "简单", "入门"),
        "HD" to listOf("hd", "hard", "困难"),
        "IN" to listOf("in", "expert", "专家"),
        "AT" to listOf("at", "another", "魔王"),
    )

    // Longer phrases first so "最接近" wins over "接近", "以上" over "上".
    private val RELATIONS = listOf(
        "最接近" to SmartRelation.NEAREST,
        "接近" to SmartRelation.NEAREST,
        "大约" to SmartRelation.NEAREST,
        "左右" to SmartRelation.NEAREST,
        "约" to SmartRelation.NEAREST,
        "不小于" to SmartRelation.MIN,
        "不少于" to SmartRelation.MIN,
        "大于" to SmartRelation.MIN,
        "超过" to SmartRelation.MIN,
        "高于" to SmartRelation.MIN,
        "以上" to SmartRelation.MIN,
        "不大于" to SmartRelation.MAX,
        "小于" to SmartRelation.MAX,
        "低于" to SmartRelation.MAX,
        "不到" to SmartRelation.MAX,
        "以内" to SmartRelation.MAX,
        "以下" to SmartRelation.MAX,
        "等于" to SmartRelation.EQ,
        "是" to SmartRelation.EQ,
        "为" to SmartRelation.EQ,
    )

    private val RELATION_CHARS = mapOf(
        '≥' to SmartRelation.MIN, '>' to SmartRelation.MIN,
        '≤' to SmartRelation.MAX, '<' to SmartRelation.MAX,
        '≈' to SmartRelation.NEAREST, '~' to SmartRelation.NEAREST,
        '=' to SmartRelation.EQ,
    )

    /** Build the enrich index once; all lookups are in-memory. */
    fun buildIndex(
        songs: List<SongInfo>,
        details: SongDetailRepository,
        tagDb: TagDatabase,
    ): List<SmartSong> {
        val tagDefs = tagDb.definitions()
        return songs.map { info ->
            val meta = details.meta(info.id)
            SmartSong(
                info = info,
                bpm = parseBpm(meta?.bpm),
                lengthSeconds = parseDuration(meta?.length),
                notes = meta?.notes.orEmpty(),
                tagNamesByRank = info.difficulties.keys.associateWith { rank ->
                    (tagDb.chart(info.id, rank)?.votes?.keys.orEmpty())
                        .mapNotNull { tagDefs[it]?.name }
                        .toSet()
                },
            )
        }
    }

    /** Parse free-form text into a structured query. */
    fun parse(raw: String, allTagNames: Collection<String>): SmartQuery {
        var text = normalize(raw)
        if (text.isBlank()) return SmartQuery()

        val conditions = mutableListOf<SmartCondition>()
        val clues = mutableListOf<String>()
        var consumed = text

        // 1) Duration written as m:ss or mm:ss (must run before the generic
        //    numeric regex, otherwise the minutes digits get consumed first).
        val timeRegex = Regex("(?:时长|长度|多长|几分钟|duration|length)\\s*([^\\d]{0,6}?)\\s*(\\d{1,2})\\s*[:：]\\s*(\\d{1,2})", RegexOption.IGNORE_CASE)
        var tm = timeRegex.find(consumed)
        while (tm != null) {
            val min = tm.groupValues[2].toIntOrNull() ?: 0
            val sec = tm.groupValues[3].toIntOrNull() ?: 0
            val relation = detectRelation(tm.groupValues[1]) ?: SmartRelation.EQ
            val total = (min * 60 + sec).toDouble()
            conditions += SmartCondition(SmartField.LENGTH, relation, total)
            clues += describe(SmartField.LENGTH, relation, total, null)
            consumed = consumed.replace(tm.value, " ")
            tm = timeRegex.find(consumed)
        }

        // 1b) Duration written as "X分Y秒" / "X分钟Y秒".
        val cnTimeRegex = Regex("(?:时长|长度|多长|几分钟)?\\s*([^\\d]{0,4}?)(\\d{1,3})\\s*分(?:钟)?\\s*(\\d{1,2})\\s*秒", RegexOption.IGNORE_CASE)
        var cm = cnTimeRegex.find(consumed)
        while (cm != null) {
            val min = cm.groupValues[2].toIntOrNull() ?: 0
            val sec = cm.groupValues[3].toIntOrNull() ?: 0
            val relation = detectRelation(cm.groupValues[1]) ?: SmartRelation.EQ
            val total = (min * 60 + sec).toDouble()
            conditions += SmartCondition(SmartField.LENGTH, relation, total)
            clues += describe(SmartField.LENGTH, relation, total, null)
            consumed = consumed.replace(cm.value, " ")
            cm = cnTimeRegex.find(consumed)
        }

        // 2) Numeric field conditions (BPM / constant / duration / notes).
        for (fw in FIELD_WORDS) {
            val wordAlt = fw.words.joinToString("|") { Regex.escape(it) }
            val regex = Regex(
                "(?:$wordAlt)\\s*([^\\d]{0,6}?)\\s*(\\d{1,4}(?:\\.\\d+)?)\\s*([^\\d\\s]{0,3})",
                RegexOption.IGNORE_CASE,
            )
            var match = regex.find(consumed)
            while (match != null) {
                val before = match.groupValues[1]
                val after = match.groupValues[3]
                val rawValue = match.groupValues[2].toDoubleOrNull()
                if (rawValue != null && rawValue > 0) {
                    val relation = detectRelation(before + after) ?: SmartRelation.EQ
                    var value = rawValue
                    if (fw.field == SmartField.LENGTH && needsMinuteScale(before + after, rawValue)) {
                        value *= 60.0
                    }
                    val rank = if (fw.field == SmartField.CONST || fw.field == SmartField.NOTES) {
                        detectRank(before + after)
                    } else null
                    conditions += SmartCondition(fw.field, relation, value, rank)
                    clues += describe(fw.field, relation, value, rank)
                }
                consumed = consumed.replace(match.value, " ")
                match = regex.find(consumed)
            }
        }

        // 3) Difficulty constraint.
        var rank: String? = null
        for ((canonical, words) in RANK_WORDS) {
            if (words.any { containsWord(consumed, it) }) {
                rank = canonical
                clues += "$canonical 难度"
                consumed = removeWords(consumed, words)
                break
            }
        }

        // 4) Composer.
        var composer: String? = null
        val composerRegex = Regex("(?:曲师|作者|作曲|composer)\\s*(?:是|为|叫|=)?\\s*([^\\s,，。的]+)", RegexOption.IGNORE_CASE)
        composerRegex.find(consumed)?.let { m ->
            composer = m.groupValues[1].trim()
            clues += "曲师含 ${composer}"
            consumed = consumed.replace(m.value, " ")
        }

        // 5) Tags (match by visible tag name).
        val foundTags = mutableListOf<String>()
        for (tagName in allTagNames.sortedByDescending { it.length }) {
            if (tagName.isNotBlank() && consumed.contains(tagName, ignoreCase = true)) {
                foundTags += tagName
                clues += "标签：$tagName"
                consumed = consumed.replace(tagName, " ")
            }
        }

        // 6) Remaining text becomes a title keyword.
        val title = cleanupRemainder(consumed)
        if (!title.isNullOrBlank()) clues += "曲名含 $title"

        val structured = conditions.isNotEmpty() || rank != null || composer != null || foundTags.isNotEmpty()
        return SmartQuery(
            conditions = conditions,
            rank = rank,
            composer = composer,
            title = title,
            tags = foundTags,
            explanation = clues.joinToString(" · "),
            hasStructure = structured || !title.isNullOrBlank(),
        )
    }

    /** Apply a parsed query to the enrich index. */
    fun execute(index: List<SmartSong>, query: SmartQuery): List<SmartSong> {
        if (!query.hasStructure) return index.sortedBy { it.name.lowercase() }

        var result = index
        for (cond in query.conditions) {
            if (cond.relation == SmartRelation.NEAREST) continue // ranking stage
            result = result.filter { matchesCondition(it, cond) }
        }
        query.rank?.let { r -> result = result.filter { it.difficulties.containsKey(r) } }
        query.composer?.let { c ->
            result = result.filter { it.composer.contains(c, ignoreCase = true) }
        }
        query.title?.let { t ->
            result = result.filter {
                it.name.contains(t, ignoreCase = true) ||
                    it.info.id.contains(t, ignoreCase = true)
            }
        }
        query.tags.forEach { tag ->
            result = result.filter { song ->
                song.tagNamesByRank.values.any { names ->
                    names.any { it.contains(tag, ignoreCase = true) }
                }
            }
        }

        val nearest = query.conditions.filter { it.relation == SmartRelation.NEAREST }
        result = if (nearest.isNotEmpty()) {
            result.sortedWith(
                compareBy<SmartSong> { song ->
                    nearest.sumOf { cond -> distance(song, cond) * distance(song, cond) }
                }.thenBy { it.name.lowercase() },
            )
        } else {
            result.sortedBy { it.name.lowercase() }
        }
        return result
    }

    // ---------- internals ----------

    private fun normalize(raw: String): String = raw
        .trim()
        .map { if (it in '０'..'９') ('0'.code + (it - '０')).toChar() else it }
        .joinToString("")
        .replace("．", ".")
        .replace("：", ":")
        .replace("，", " ")
        .replace("。", " ")

    private fun detectRelation(s: String): SmartRelation? {
        for (ch in s) {
            RELATION_CHARS[ch]?.let { return it }
        }
        for ((word, rel) in RELATIONS) {
            if (s.contains(word, ignoreCase = true)) return rel
        }
        return null
    }

    private fun needsMinuteScale(context: String, value: Double): Boolean {
        if (context.contains("分钟") || context.contains("min", true) ||
            context.contains("小时") || context.contains('h', true)
        ) return true
        // "时长3" almost certainly means minutes, not seconds.
        return value in 1.0..10.0
    }

    private fun detectRank(s: String): String? {
        for ((canonical, words) in RANK_WORDS) {
            if (words.any { containsWord(s, it) }) return canonical
        }
        return null
    }

    private fun containsWord(text: String, word: String): Boolean {
        if (word.length > 2 || word.any { it.code > 127 }) {
            return text.contains(word, ignoreCase = true)
        }
        // Short latin tokens must be whole words to avoid "in" inside "Introduction".
        return Regex("\\b${Regex.escape(word)}\\b", RegexOption.IGNORE_CASE).containsMatchIn(text)
    }

    private fun removeWords(text: String, words: List<String>): String {
        var out = text
        for (word in words) {
            out = if (word.length <= 2 && word.all { it.code < 128 }) {
                out.replace(Regex("\\b${Regex.escape(word)}\\b", RegexOption.IGNORE_CASE), " ")
            } else {
                out.replace(word, " ", ignoreCase = true)
            }
        }
        return out
    }

    private fun cleanupRemainder(text: String): String? {
        val stop = listOf(
            "的", "了", "歌", "曲子", "曲目", "谱面", "搜索", "找", "帮我", "请问",
            "最接近", "接近", "大约", "左右", "以上", "以下", "以内", "超过",
            "大于", "小于", "是", "为", "的曲", "音乐", "有", "带",
        )
        var out = text
        stop.forEach { out = out.replace(it, " ") }
        val cleaned = out.replace(Regex("[\\s\\d\\.\\:：,，。、（）()\\[\\]【】《》<>≥≤≈~=]+"), " ").trim()
        return cleaned.takeIf { it.length >= 2 }
    }

    private fun describe(field: SmartField, relation: SmartRelation, value: Double, rank: String?): String {
        val fieldName = when (field) {
            SmartField.BPM -> "BPM"
            SmartField.CONST -> "${rank ?: ""}定数".trim()
            SmartField.LENGTH -> "时长"
            SmartField.NOTES -> "${rank ?: ""}物量".trim()
        }
        val shown = if (field == SmartField.LENGTH) formatDuration(value) else trimNumber(value)
        val op = when (relation) {
            SmartRelation.NEAREST -> "最接近"
            SmartRelation.MIN -> "≥"
            SmartRelation.MAX -> "≤"
            SmartRelation.EQ -> "="
        }
        return "$fieldName $op $shown"
    }

    private fun matchesCondition(song: SmartSong, cond: SmartCondition): Boolean {
        val v = valueOf(song, cond) ?: return false
        return when (cond.relation) {
            SmartRelation.MIN -> v >= cond.value - 1e-6
            SmartRelation.MAX -> v <= cond.value + 1e-6
            SmartRelation.EQ -> abs(v - cond.value) < 0.05
            SmartRelation.NEAREST -> true
        }
    }

    private fun distance(song: SmartSong, cond: SmartCondition): Double {
        val v = valueOf(song, cond) ?: return 1_000_000.0
        return abs(v - cond.value)
    }

    private fun valueOf(song: SmartSong, cond: SmartCondition): Double? = when (cond.field) {
        SmartField.BPM -> song.bpm
        SmartField.LENGTH -> song.lengthSeconds?.toDouble()
        SmartField.CONST -> {
            val ranks = if (cond.rank != null) listOf(cond.rank) else song.difficulties.keys.toList()
            ranks.mapNotNull { song.difficulties[it] }.maxOrNull()
        }
        SmartField.NOTES -> {
            val ranks = if (cond.rank != null) listOf(cond.rank) else song.notes.keys.toList()
            ranks.mapNotNull { song.notes[it]?.total?.toDouble() }.maxOrNull()
        }
    }

    private fun parseBpm(raw: String?): Double? {
        if (raw.isNullOrBlank() || raw == "--") return null
        val nums = Regex("\\d+(?:\\.\\d+)?").findAll(raw).map { it.value.toDoubleOrNull() }.filterNotNull().toList()
        if (nums.isEmpty()) return null
        return nums.average()
    }

    private fun parseDuration(raw: String?): Int? {
        if (raw.isNullOrBlank() || raw == "--") return null
        Regex("(\\d{1,2})\\s*[:：]\\s*(\\d{1,2})").find(raw)?.let { m ->
            val min = m.groupValues[1].toIntOrNull() ?: return null
            val sec = m.groupValues[2].toIntOrNull() ?: return null
            return min * 60 + sec
        }
        return null
    }

    private fun formatDuration(seconds: Double): String {
        val s = seconds.toInt()
        return "${s / 60}:${String.format(Locale.US, "%02d", s % 60)}"
    }

    private fun trimNumber(v: Double): String =
        if (v % 1.0 == 0.0) v.toInt().toString() else String.format(Locale.US, "%.1f", v)
}
