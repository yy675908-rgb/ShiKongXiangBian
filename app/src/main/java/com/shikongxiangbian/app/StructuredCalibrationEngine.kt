package com.shikongxiangbian.app

import java.time.LocalDateTime

data class StructuredCalibration(
    val result: String,
    val actualDomains: List<String>,
    val text: String,
    val memoryAfter: String,
    val memoryRaw: String,
    val topicResults: List<String> = emptyList()
) {
    val reviewSummary get() = if (topicResults.isEmpty()) result else
        (topicResults + listOfNotNull(result.takeIf { it in EventReview.entries.map(EventReview::label) }?.let { "具体事项：$it" })).joinToString("。")
}

internal enum class ObservedOutcome(val label: String, val forecastEquivalent: Fortune?) {
    FAVORABLE("较顺利", Fortune.FAVORABLE), ADVERSE("不顺利", Fortune.ADVERSE),
    MIXED("有好有坏", Fortune.MIXED), UNEVENTFUL("平稳", null)
}

internal data class TopicReview(val topic: String, val matches: Boolean, val actual: ObservedOutcome? = null)

enum class EventReview(val label: String) {
    HAPPENED("发生了"), MISSED("没发生"), UNKNOWN("说不清")
}

internal data class ReadingHistory(
    val summary: String,
    val reviews: Map<String, List<EventReview>> = emptyMap()
) {
    fun hitTogether(keys: Set<String>) = reviews.keys.any { rule ->
        rule.split('&').all { it in keys } && repeatedHit(rule)
    }

    fun missedTogether(keys: Set<String>) = reviews.keys.any { rule ->
        rule.split('&').all { it in keys } && repeatedMiss(rule)
    }

    fun repeatedHit(rule: String): Boolean {
        val observations = reviews[rule].orEmpty()
        return observations.count { it == EventReview.HAPPENED } >= 2 && EventReview.MISSED !in observations
    }

    fun repeatedMiss(rule: String): Boolean {
        val observations = reviews[rule].orEmpty()
        return observations.count { it == EventReview.MISSED } >= 2 && EventReview.HAPPENED !in observations
    }
}

object StructuredCalibrationEngine {
    internal fun calibrate(
        saved: SavedForecast,
        actualEvent: String,
        memoryRaw: String,
        review: EventReview? = null,
        reviewedAt: LocalDateTime = LocalDateTime.now(),
        topics: List<TopicReview> = emptyList()
    ): StructuredCalibration {
        val plain = saved.plain
        val actual = classifyActual(actualEvent)
        val verified = review.takeIf { plain.matter != null && plain.ruleKey != null }
        val result = when {
            plain.alternatives.isNotEmpty() -> "两项并列，未判定"
            plain.matter == null -> "未作具体预测"
            verified == null -> "未核对"
            else -> verified.label
        }
        val text = plain.matter?.let { "原预测：$it。" } ?: "本次只记录实际经历。"
        val row = listOf(
            "V9", identity(saved.signature), saved.scope.name, saved.period.toString(),
            plain.ruleKey.orEmpty(), verified?.name.orEmpty(), reviewedAt.toString(), actual.joinToString(","), sanitize(actualEvent)
        ).joinToString("|")
        val audit = ForecastAudit.row(saved, reviewedAt, topics, verified)
        val updated = listOfNotNull(memoryRaw.trimEnd().ifBlank { null }, row, audit).joinToString("\n")
        val after = history(updated, saved.signature, saved.period + 1, reviewedAt).summary
        val topicResults = plain.outlooks.filter { it.topic.isNotEmpty() }.mapNotNull { forecast ->
            val check = topics.singleOrNull { it.topic == forecast.topic } ?: return@mapNotNull null
            val area = if (check.matches) "方向相符" else "方向不符"
            val observed = check.actual?.takeIf { check.matches }
            val verdict = when {
                observed == null -> ""
                forecast.fortune == Fortune.UNCLEAR -> "，实际${observed.label}"
                else -> {
                    val match = if (forecast.fortune == observed.forecastEquivalent) "吉凶相符" else "吉凶不符"
                    "，$match（实际${observed.forecastEquivalent?.label ?: observed.label}）"
                }
            }
            "${forecast.topic}：$area$verdict"
        }
        return StructuredCalibration(result, actual.toList(), text, after, updated, topicResults)
    }

    private fun identity(signature: String): String {
        val tokens = signature.split(",")
        val chart = tokens.firstOrNull { it.startsWith("chart=") } ?: return ""
        return (listOf(chart) + tokens.filter { it.startsWith("birth=") || it.startsWith("sect=") }.sorted()).joinToString(";")
    }

    internal fun history(raw: String, signature: String, before: Long, asOf: LocalDateTime): ReadingHistory {
        if (raw.isBlank()) return ReadingHistory("没有以前的记录。")
        val chart = identity(signature)
        if (chart.isEmpty()) return ReadingHistory("没有这张命盘的记录。")
        val scope = signature.split(",").firstOrNull { it.startsWith("scope=") }?.substringAfter("=")
        val byPeriod = mutableMapOf<Pair<String, Long>, EventReview>()
        var sameChart = false
        for (line in raw.lineSequence()) {
            val fields = line.split('|', limit = 9)
            if (fields.size < 2) continue
            if (fields[0] == "V7" && identity(fields[1]) == chart.substringBefore(";")) sameChart = true
            if (fields[0] == "V8" && fields[1] == chart) sameChart = true
            if (fields[0] != "V9" || fields.size != 9 || fields[1] != chart) continue
            sameChart = true
            val period = fields[3].toLongOrNull() ?: continue
            if (fields[2] != scope || period >= before || fields[4].isEmpty()) continue
            val recorded = runCatching { LocalDateTime.parse(fields[6]) }.getOrNull() ?: continue
            if (recorded > asOf) continue
            val review = EventReview.entries.firstOrNull { it.name == fields[5] } ?: continue
            val key = fields[4] to period
            if (review == EventReview.UNKNOWN) byPeriod.remove(key)
            else byPeriod[key] = review
        }
        if (!sameChart) return ReadingHistory("没有同一本命的样本。")
        if (byPeriod.isEmpty()) return ReadingHistory("这张盘在此时间范围内还没有核对过的往期预测。")
        val confirmed = byPeriod.values.count { it == EventReview.HAPPENED }
        val summary = "以前核对过${byPeriod.size}条具体预测：发生${confirmed}条，没发生${byPeriod.size - confirmed}条。"
        return ReadingHistory(summary, byPeriod.entries.groupBy({ it.key.first }, { it.value }))
    }

    internal fun classifyActual(text: String): Set<String> {
        val groups = linkedMapOf(
            "身体健康" to listOf("鼻炎", "疼", "痛", "头晕", "失眠", "睡不着", "医院", "看病", "检查", "药", "不舒服", "感冒", "发热", "复诊"),
            "出行变动" to listOf("旅行", "旅游", "出门", "高铁", "飞机", "酒店", "搬家", "搬", "离开", "到达", "路上", "出差"),
            "财务资源" to listOf("花钱", "付款", "退款", "工资", "报销", "购物", "订单", "价格", "买了", "卖了", "收入", "支出"),
            "学业工作" to listOf("论文", "开题", "投稿", "实验", "研究任务", "培训", "上课", "考试", "升学", "录取", "入学", "研究生", "工作", "门诊", "导师", "老师", "项目", "学校", "材料", "审核"),
            "表达产出" to listOf("写作", "写了", "画画", "绘画", "乐器", "吉他", "架子鼓", "跳舞", "汇报", "演出", "作品", "代码", "软件"),
            "人际关系" to listOf(
                "朋友", "同学", "同事", "团队", "合作", "吵架", "见面", "聚会", "联系", "别人", "对方",
                "同门", "聊天", "闲聊", "沟通"
            ),
            "感情关系" to listOf("恋爱", "男友", "女友", "对象", "相亲", "约会", "分手", "结婚", "伴侣"),
            "家庭生活" to listOf("父母", "爸爸", "妈妈", "家里", "家庭", "房子", "住房", "做饭", "打扫", "装修", "亲戚"),
            "休闲享受" to listOf("吃饭", "好吃", "玩", "假期", "休息", "开心", "电影", "游戏", "逛街", "度假")
        )
        return groups.mapNotNull { (domain, words) -> domain.takeIf { words.any(text::contains) } }
            .toCollection(linkedSetOf())
    }

    private fun sanitize(text: String): String = text.replace("|", "／").replace('\r', ' ').replace('\n', ' ').trim()
}
