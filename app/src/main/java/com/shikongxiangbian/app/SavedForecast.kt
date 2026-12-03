package com.shikongxiangbian.app

import java.util.Base64

/** The original, including the rule used to judge it, survives later engine or history changes. */
internal data class SavedForecast(
    val date: String,
    val savedAt: String,
    val scope: AnalysisScope,
    val period: Long,
    val signature: String,
    val plain: PlainReading,
    val chart: String
) {
    fun original(): String = buildString {
        appendLine("$date　${scope.label}")
        appendLine("【方向】${plain.directions.joinToString("、").ifBlank { "无法判断" }}")
        when {
            plain.matter != null -> appendLine("【具体事项】${plain.matter}")
            plain.alternatives.isNotEmpty() -> {
                appendLine("【并列推测】" + plain.alternatives.joinToString("；"))
                plain.limit?.let { appendLine(it) }
            }
            else -> appendLine("【具体事项】${plain.limit ?: "无法判断"}")
        }
        appendLine("保存时间　$savedAt")
        appendLine("依据　${plain.reason}")
        append("排盘　$chart")
    }

    fun pendingEntry(): String {
        val fields = listOf(date, savedAt, scope.name, period.toString(), signature,
            plain.directions.joinToString("、"), plain.matter.orEmpty(), plain.reason, plain.ruleKey.orEmpty(), chart)
        val hasDetail = plain.alternatives.isNotEmpty() || plain.limit != null
        val data = if (hasDetail) fields + listOf(plain.limit.orEmpty()) + plain.alternatives else fields
        val prefix = if (hasDetail) DETAIL_PREFIX else PREFIX
        return prefix + data.joinToString("|") { Base64.getUrlEncoder().withoutPadding().encodeToString(it.toByteArray(Charsets.UTF_8)) }
    }

    companion object {
        private const val PREFIX = "PRED1|"
        private const val DETAIL_PREFIX = "PRED2|"

        fun capture(reading: StructuredReading, date: String, savedAt: String): SavedForecast =
            SavedForecast(date, savedAt, reading.scope, reading.period, reading.signature, reading.plain,
                reading.natal.visibleHidden + " " + reading.layers.joinToString("、") { it.label + it.ganZhi })

        fun pending(entry: String): SavedForecast? {
            val prefix = when {
                entry.startsWith(PREFIX) -> PREFIX
                entry.startsWith(DETAIL_PREFIX) -> DETAIL_PREFIX
                else -> return null
            }
            return runCatching {
                val fields = entry.removePrefix(prefix).split('|').map {
                    Base64.getUrlDecoder().decode(it).toString(Charsets.UTF_8)
                }
                require(if (prefix == PREFIX) fields.size == 10 else fields.size == 11 || fields.size == 13)
                SavedForecast(fields[0], fields[1], AnalysisScope.valueOf(fields[2]), fields[3].toLong(), fields[4],
                    PlainReading(fields[5].split("、").filter(String::isNotEmpty), fields[6].ifEmpty { null },
                        fields[7], fields[8].ifEmpty { null }, alternatives = fields.drop(11),
                        limit = fields.getOrNull(10)?.ifEmpty { null }), fields[9])
            }.getOrNull()
        }
    }
}

internal object ReadingRecords {
    private const val SEPARATOR = "\u001e"

    fun entries(raw: String): List<String> = raw.split(SEPARATOR).filter(String::isNotBlank)

    fun pin(entries: List<String>, saved: SavedForecast): String {
        val alreadySaved = entries.mapNotNull(SavedForecast::pending).any { it.signature == saved.signature && it.period == saved.period }
        return (if (alreadySaved) entries else listOf(saved.pendingEntry()) + entries).joinToString(SEPARATOR)
    }

    fun complete(entries: List<String>, saved: SavedForecast, actual: String, result: StructuredCalibration): String {
        val original = saved.pendingEntry()
        val completed = buildString {
            appendLine(saved.original())
            if (actual.isNotBlank()) appendLine("实际经历　" + actual.replace(SEPARATOR, " "))
            append("核对结果　" + result.result)
        }
        return (listOf(completed) + entries.filter { it != original }).joinToString(SEPARATOR)
    }
}
