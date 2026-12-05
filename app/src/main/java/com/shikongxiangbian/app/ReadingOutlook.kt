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
        fun assess(chart: AnalysisSnapshot): NatalSupport = ChartDynamics.natalBalance(chart)
    }
}
