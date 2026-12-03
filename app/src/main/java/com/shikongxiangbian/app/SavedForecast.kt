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
        appendLine("【具体事项】${plain.matter ?: "无法判断"}")
        appendLine("保存时间　$savedAt")
        appendLine("依据　${plain.reason}")
        append("排盘　$chart")
    }

    fun pendingEntry(): String {
        val fields = listOf(date, savedAt, scope.name, period.toString(), signature,
            plain.directions.joinToString("、"), plain.matter.orEmpty(), plain.reason, plain.ruleKey.orEmpty(), chart)
        return PREFIX + fields.joinToString("|") { Base64.getUrlEncoder().withoutPadding().encodeToString(it.toByteArray(Charsets.UTF_8)) }
    }

    companion object {
        private const val PREFIX = "PRED1|"

        fun capture(reading: StructuredReading, date: String, savedAt: String): SavedForecast =
            SavedForecast(date, savedAt, reading.scope, reading.period, reading.signature, reading.plain,
                reading.natal.visibleHidden + " " + reading.layers.joinToString("、") { it.label + it.ganZhi })

        fun pending(entry: String): SavedForecast? {
            if (!entry.startsWith(PREFIX)) return null
            return runCatching {
                val fields = entry.removePrefix(PREFIX).split('|').map {
                    Base64.getUrlDecoder().decode(it).toString(Charsets.UTF_8)
                }
                require(fields.size == 10)
                SavedForecast(fields[0], fields[1], AnalysisScope.valueOf(fields[2]), fields[3].toLong(), fields[4],
                    PlainReading(fields[5].split("、").filter(String::isNotEmpty), fields[6].ifEmpty { null },
                        fields[7], fields[8].ifEmpty { null }), fields[9])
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
