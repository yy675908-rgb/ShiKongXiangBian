package com.shikongxiangbian.app

import java.time.LocalDateTime

/** Only a frozen prediction made before the period and checked after its end is eligible. */
internal object ForecastAudit {
    private fun key(signature: String) = signature.split(",").filter {
        it.startsWith("chart=") || it.startsWith("birth=") || it.startsWith("sect=") ||
            it.startsWith("scope=") || it.startsWith("engine=")
    }.sorted().joinToString(";")

    fun row(saved: SavedForecast, checked: LocalDateTime, topics: List<TopicReview>, event: EventReview?): String? {
        if (saved.signature.split(",").none { it == "engine=flow-1.0" || it == "engine=flow-1.0.1" || it == "engine=flow-1.1.0" }) return null
        val savedAt = runCatching { LocalDateTime.parse(saved.savedAt.replace(' ', 'T')) }.getOrNull() ?: return null
        val sect = if ("sect=1" in saved.signature.split(",")) 1 else 2
        val empty = AnalysisSnapshot(emptyList(), emptyList(), "甲", 0, null, emptyList(), sect)
        if (GanZhiEngine.periodIndex(empty, savedAt, saved.scope) >= saved.period ||
            GanZhiEngine.periodIndex(empty, checked, saved.scope) <= saved.period) return null
        val predictions = saved.plain.outlooks.filter { it.topic.isNotBlank() }
        val directions = mutableListOf<Char>()
        val outcomes = mutableListOf<Char>()
        for (prediction in predictions) {
            val review = topics.singleOrNull { it.topic == prediction.topic } ?: continue
            directions += if (review.matches) '+' else '-'
            if (review.matches && prediction.fortune != Fortune.UNCLEAR && review.actual != null) {
                outcomes += if (review.actual.forecastEquivalent == prediction.fortune) '+' else '-'
            }
        }
        val action = if (saved.plain.matter == null) "" else when (event) {
            EventReview.HAPPENED -> "+"
            EventReview.MISSED -> "-"
            else -> ""
        }
        return listOf("A1", key(saved.signature), saved.period, checked, predictions.size,
            directions.joinToString(""), outcomes.joinToString(""), action).joinToString("|")
    }

    fun summary(raw: String, signature: String, period: Long, at: LocalDateTime): String {
        val identity = key(signature)
        val rows = raw.lineSequence().filter { it.startsWith("A1|") }.map { it.split('|') }.filter {
            it.size == 8 && it[1] == identity && (it[2].toLongOrNull() ?: Long.MAX_VALUE) < period &&
                runCatching { LocalDateTime.parse(it[3]) <= at }.getOrDefault(false)
        }.distinctBy { it[2] }.toList()
        if (rows.isEmpty()) return "暂无事前保存、期后核对的往期记录。"
        fun ratio(i: Int): String {
            val marks = rows.joinToString("") { it[i] }
            return if (marks.isEmpty()) "未核对" else "${marks.count { it == '+' }}/${marks.length}"
        }
        val total = rows.sumOf { it[4].toIntOrNull() ?: 0 }
        return "事前保存并完成记录 ${rows.size} 期，主事未定 ${rows.count { it[4] == "0" }} 期。" +
            "\n共提出 $total 个方向。方向相符 ${ratio(5)}，方向相符且可判顺逆的事项中，顺逆相符 ${ratio(6)}。具体事件发生 ${ratio(7)}。"
    }
}
