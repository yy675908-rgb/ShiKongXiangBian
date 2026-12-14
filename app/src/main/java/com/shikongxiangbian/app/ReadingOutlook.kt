package com.shikongxiangbian.app

enum class Fortune(val label: String) {
    FAVORABLE("偏吉"), ADVERSE("偏凶"), MIXED("吉凶都有"), UNCLEAR("吉凶未定")
}

data class TopicOutlook(val topic: String, val fortune: Fortune, val note: String, val summary: String = "") {
    val line: String get() = if (topic.isEmpty()) fortune.label else "$topic · ${fortune.label}"
}
