package com.shikongxiangbian.app

enum class Fortune(val label: String) {
    FAVORABLE("偏吉"), ADVERSE("偏凶"), MIXED("吉凶都有"), UNCLEAR("吉凶未定")
}

data class TopicOutlook(val topic: String, val fortune: Fortune, val note: String, val summary: String = "") {
    val line: String get() = if (topic.isEmpty()) fortune.label else "$topic · ${fortune.label}"
}

/** A limited 扶抑 reading. Inputs are natal evidence, never answers supplied after the event. */
internal data class NatalSupport(val strong: Boolean?, val reason: String) {
    fun favorable(group: String): Boolean {
        require(strong != null)
        return strong != (group == "印" || group == "比劫")
    }

    companion object {
        fun assess(chart: AnalysisSnapshot): NatalSupport {
            val month = chart.natal.single { it.label == "月柱" }
            val master = chart.dayMaster
            fun peer(stem: String) = GanZhiEngine.tenGod(master, stem) in setOf("比肩", "劫财")
            fun helps(stem: String) = peer(stem) || GanZhiEngine.tenGod(master, stem) in setOf("正印", "偏印")
            val season = month.hiddenGan.firstOrNull() ?: return NatalSupport(null, "月支缺少藏干。")
            val branches = chart.natal.filter { it.label != "月柱" }
            // Count support outside the month separately from the seasonal evidence.
            val roots = branches.filter { it.hiddenGan.any(::peer) }
            val solidRoot = roots.size >= 2 || roots.any { it.hiddenGan.firstOrNull()?.let(::peer) == true }
            val mainSupports = branches.filter { it.hiddenGan.firstOrNull()?.let(::helps) == true }
            val stems = chart.natal.filter { it.label != "日柱" }
            val helpers = stems.filter { helps(it.gan) }
            val rootedHelper = helpers.any { helper ->
                chart.natal.any { branch -> branch.hiddenGan.any { GanZhiEngine.tenGod(helper.gan, it) in setOf("比肩", "劫财") } }
            }
            val wholeChart = stems.map { it.gan } + chart.natal.flatMap { it.hiddenGan }
            val oneSided = wholeChart.all(::helps) || wholeChart.none(::helps)
            val strength = when {
                oneSided -> null
                helps(season) && (solidRoot || helpers.size >= 2) -> true
                !helps(season) && roots.size >= 2 && (helpers.size >= 2 || mainSupports.size >= 2 && rootedHelper) -> true
                !helps(season) && (!solidRoot && helpers.size <= 1 || helpers.isEmpty()) -> false
                else -> null
            }
            val rootsText = roots.joinToString("、") { it.label + it.zhi }.ifEmpty { "无" }
            val helperText = helpers.joinToString("、") { it.label + it.gan }.ifEmpty { "无" }
            val rootHelp = if (rootedHelper) "，其中有天干在地支有根" else ""
            val verdict = when {
                oneSided -> "全盘明显偏向一边，普通扶抑法不适用"
                strength == true -> "按扶抑法取日主偏强"
                strength == false -> "按扶抑法取日主偏弱"
                else -> "月令、根气与天干的支持不足以分清强弱"
            }
            return NatalSupport(strength, "日主$master，月支${month.zhi}的主气是$season。其余三支中同五行的根：$rootsText。其余天干中生扶日主的有：$helperText$rootHelp。$verdict。")
        }
    }
}
