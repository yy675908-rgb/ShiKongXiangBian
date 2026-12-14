package com.shikongxiangbian.app

import java.time.LocalDateTime

enum class AnalysisScope(val label: String, val dynamicCount: Int) {
    YEAR("流年", 1),
    MONTH("流月", 2),
    DAY("流日", 3),
    HOUR("流时", 4)
}

data class NatalBaseline(
    val season: String,
    val dayMaster: String,
    val roots: String,
    val sourceOutlet: String,
    val visibleHidden: String
)

data class InteractionEvidence(
    val plane: String,
    val sourceLabel: String,
    val sourceSymbol: String,
    val targetLabels: List<String>,
    val targetSymbols: List<String>,
    val relation: String,
    val weight: Int,
    val directConflict: Boolean = false,
    val resultElement: String? = null
)

data class StructuredLayer(
    val order: Int,
    val label: String,
    val ganZhi: String,
    val tenGod: String,
    val latentThemes: List<String>,
    val stemRelations: List<InteractionEvidence>,
    val branchRelations: List<InteractionEvidence>,
    val structures: List<InteractionEvidence>
)

data class PalaceActivation(
    val pillar: String,
    val level: String,
    val reasons: List<String>
)

data class PlainReading(
    val directions: List<String>,
    val matter: String?,
    val reason: String,
    val ruleKey: String? = null,
    val alternatives: List<String> = emptyList(),
    val limit: String? = null,
    val outlooks: List<TopicOutlook> = emptyList()
) {
    val headline: String get() = "方向：" + directions.joinToString("、").ifBlank { "无法判断" }
    val prediction: String get() = when {
        matter != null && outlooks.isNotEmpty() -> "可能的事：$matter。"
        matter != null -> "具体事项：$matter。"
        alternatives.isNotEmpty() -> "并列的推测：" + alternatives.joinToString("；") + "。"
        outlooks.isNotEmpty() -> outlooks.joinToString("；") { it.line }
        else -> limit ?: "具体事项：无法判断。"
    }
}

data class StructuredReading(
    val scope: AnalysisScope,
    val natal: NatalBaseline,
    val layers: List<StructuredLayer>,
    val plain: PlainReading,
    val palaces: List<PalaceActivation>,
    val signature: String,
    val period: Long,
    val memoryBefore: String,
    val work: WorkPath
)

object StructuredAnalysisEngine {
    private data class Node(
        val label: String,
        val gan: String,
        val zhi: String,
        val hiddenGan: List<String>,
        val natal: Boolean
    )

    internal val ganElement = mapOf(
        "甲" to "木", "乙" to "木", "丙" to "火", "丁" to "火", "戊" to "土",
        "己" to "土", "庚" to "金", "辛" to "金", "壬" to "水", "癸" to "水"
    )
    internal val zhiElement = mapOf(
        "子" to "水", "丑" to "土", "寅" to "木", "卯" to "木", "辰" to "土", "巳" to "火",
        "午" to "火", "未" to "土", "申" to "金", "酉" to "金", "戌" to "土", "亥" to "水"
    )
    private val hidden = mapOf(
        "子" to listOf("癸"), "丑" to listOf("己", "癸", "辛"), "寅" to listOf("甲", "丙", "戊"),
        "卯" to listOf("乙"), "辰" to listOf("戊", "乙", "癸"), "巳" to listOf("丙", "戊", "庚"),
        "午" to listOf("丁", "己"), "未" to listOf("己", "丁", "乙"), "申" to listOf("庚", "壬", "戊"),
        "酉" to listOf("辛"), "戌" to listOf("戊", "辛", "丁"), "亥" to listOf("壬", "甲")
    )
    internal val generates = mapOf("木" to "火", "火" to "土", "土" to "金", "金" to "水", "水" to "木")
    internal val controls = mapOf("木" to "土", "土" to "水", "水" to "火", "火" to "金", "金" to "木")

    private fun pair(a: String, b: String) = listOf(a, b).sorted().joinToString("")

    private val ganHe = setOf(pair("甲", "己"), pair("乙", "庚"), pair("丙", "辛"), pair("丁", "壬"), pair("戊", "癸"))
    private val ganChong = setOf(pair("甲", "庚"), pair("乙", "辛"), pair("丙", "壬"), pair("丁", "癸"))
    private val liuHe = setOf(pair("子", "丑"), pair("寅", "亥"), pair("卯", "戌"), pair("辰", "酉"), pair("巳", "申"), pair("午", "未"))
    private val chong = setOf(pair("子", "午"), pair("丑", "未"), pair("寅", "申"), pair("卯", "酉"), pair("辰", "戌"), pair("巳", "亥"))
    private val hai = setOf(pair("子", "未"), pair("丑", "午"), pair("寅", "巳"), pair("卯", "辰"), pair("申", "亥"), pair("酉", "戌"))
    private val po = setOf(pair("子", "酉"), pair("丑", "辰"), pair("寅", "亥"), pair("卯", "午"), pair("巳", "申"), pair("未", "戌"))
    internal fun branchesClash(a: String, b: String) = pair(a, b) in chong
    internal fun branchesJoin(a: String, b: String) = pair(a, b) in liuHe
    internal fun stemsJoin(a: String, b: String) = pair(a, b) in ganHe

    private val pairXing = setOf(
        pair("寅", "巳"), pair("巳", "申"), pair("寅", "申"),
        pair("丑", "戌"), pair("戌", "未"), pair("丑", "未"), pair("子", "卯")
    )
    private val selfXing = setOf("辰", "午", "酉", "亥")
    private val halfCombine = mapOf(
        pair("申", "子") to "水", pair("子", "辰") to "水",
        pair("亥", "卯") to "木", pair("卯", "未") to "木",
        pair("寅", "午") to "火", pair("午", "戌") to "火",
        pair("巳", "酉") to "金", pair("酉", "丑") to "金"
    )

    private val natalPillars = listOf("年柱", "月柱", "日柱", "时柱")

    private fun layersFor(snapshot: AnalysisSnapshot, scope: AnalysisScope, natalNodes: List<Node>): List<StructuredLayer> {
        val incoming = buildList {
            snapshot.daYun?.let {
                val gan = it.ganZhi.substring(0, 1)
                val zhi = it.ganZhi.substring(1, 2)
                add(Node("大运", gan, zhi, hidden[zhi].orEmpty(), natal = false))
            }
            snapshot.dynamic.take(scope.dynamicCount).forEach { p ->
                add(Node(p.label, p.gan, p.zhi, p.hiddenGan, natal = false))
            }
        }

        val layers = mutableListOf<StructuredLayer>()
        val field = natalNodes.toMutableList()
        incoming.forEachIndexed { index, node ->
            val stems = field.map { stemEvidence(node, it) }
            val branches = field.mapNotNull { branchEvidence(node, it) }
            val structures = structureEvidence(node, field)
            layers += StructuredLayer(
                order = index + 1,
                label = node.label,
                ganZhi = node.gan + node.zhi,
                tenGod = GanZhiEngine.tenGod(snapshot.dayMaster, node.gan),
                latentThemes = node.hiddenGan.map { "${it}${GanZhiEngine.tenGod(snapshot.dayMaster, it)}" },
                stemRelations = stems,
                branchRelations = branches,
                structures = structures
            )
            field += node
        }

        return layers
    }

    fun analyze(
        snapshot: AnalysisSnapshot,
        target: LocalDateTime,
        scope: AnalysisScope,
        memoryRaw: String
    ): StructuredReading {
        val natalNodes = snapshot.natal.map { p ->
            Node(p.label, p.gan, p.zhi, p.hiddenGan, natal = true)
        }
        val layers = layersFor(snapshot, scope, natalNodes)
        val previous = if (scope == AnalysisScope.MONTH && layers.lastOrNull()?.label == scope.label)
            GanZhiEngine.previousMonth(snapshot, target)?.let { layersFor(it, scope, natalNodes) } else null
        val palaces = buildPalaces(layers)
        val signature = buildSignature(snapshot, scope, layers.lastOrNull(), palaces, layers)
        val period = GanZhiEngine.periodIndex(snapshot, target, scope)
        val history = StructuredCalibrationEngine.history(memoryRaw, signature, period, target)
        val first = FlowEngine.read(snapshot, scope, layers, history, false, previous)
        val branches = natalNodes.map { it.zhi }.toSet() + layers.map { it.ganZhi.takeLast(1) }
        val earthClashes = listOf("丑未", "辰戌").filter { pair -> pair.all { it.toString() in branches } }
        val plain = if (earthClashes.isEmpty() || layers.lastOrNull()?.label != scope.label) first else {
            val second = FlowEngine.read(snapshot, scope, layers, history, true, previous)
            compareEarthClashReadings(first, second, earthClashes.joinToString("、") { it + "冲" })
        }
        return StructuredReading(
            scope, natalBaseline(snapshot, natalNodes), layers, plain, palaces,
            signature, period, ForecastAudit.summary(memoryRaw, signature, period, target) + "\n含回看记录的具体事项核对：" + history.summary,
            WorkPathEngine.assess(snapshot.natal, layers)
        )
    }

    private fun natalBaseline(snapshot: AnalysisSnapshot, natal: List<Node>): NatalBaseline {
        val dayElement = ganElement[snapshot.dayMaster].orEmpty()
        val month = natal.first { it.label == "月柱" }
        val roots = natal.flatMap { node ->
            node.hiddenGan.filter { ganElement[it] == dayElement }.map { "${node.label}${node.zhi}藏${it}" }
        }
        val visibleAndHidden = natal.flatMap { node -> listOf(node.label to node.gan) + node.hiddenGan.map { "${node.label}藏" to it } }
        val sources = visibleAndHidden.filter { (_, gan) ->
            ganElement[gan]?.let { generates[it] == dayElement } == true
        }.map { "${it.first}${it.second}" }.distinct()
        val outlets = visibleAndHidden.filter { (_, gan) -> generates[dayElement] == ganElement[gan] }.map { "${it.first}${it.second}" }.distinct()
        val visible = natal.joinToString("；") { "${it.label}${it.gan}${it.zhi}" }
        val hiddenText = natal.joinToString("；") { "${it.label}${it.zhi}藏${it.hiddenGan.joinToString("、")}" }
        return NatalBaseline(
            season = "月令${month.zhi}${zhiElement[month.zhi].orEmpty()}，${monthClimate(month.zhi)}。",
            dayMaster = "${snapshot.dayMaster}${dayElement}",
            roots = if (roots.isEmpty()) "四支藏干中没有与日主五行相同的天干。" else roots.joinToString("、"),
            sourceOutlet = "生源：${sources.ifEmpty { listOf("不显") }.joinToString("、")}；泄口：${outlets.ifEmpty { listOf("不显") }.joinToString("、")}。",
            visibleHidden = "$visible。$hiddenText。"
        )
    }

    private fun stemEvidence(source: Node, target: Node): InteractionEvidence {
        val relations = mutableListOf<String>()
        var weight = 1
        var directConflict = false
        val p = pair(source.gan, target.gan)
        if (source.gan == target.gan) {
            relations += "同干"
            weight = maxOf(weight, 3)
        }
        if (p in ganHe) {
            relations += "天干合"
            weight = maxOf(weight, 3)
        }
        if (p in ganChong) {
            relations += "天干冲"
            weight = maxOf(weight, 6)
            directConflict = true
        }
        relations += elementRelation(source.gan, target.gan)
        return InteractionEvidence(
            plane = "天干",
            sourceLabel = source.label,
            sourceSymbol = source.gan,
            targetLabels = listOf(target.label),
            targetSymbols = listOf(target.gan),
            relation = relations.distinct().joinToString("＋"),
            weight = weight,
            directConflict = directConflict
        )
    }

    private fun branchEvidence(source: Node, target: Node): InteractionEvidence? {
        val relations = mutableListOf<String>()
        var weight = 0
        var conflict = false
        var resultElement: String? = null
        val p = pair(source.zhi, target.zhi)
        if (source.zhi == target.zhi) {
            relations += if (source.zhi in selfXing) "同支＋自刑" else "同支"
            weight = maxOf(weight, if (source.zhi in selfXing) 6 else 4)
            conflict = source.zhi in selfXing
        }
        if (p in chong) {
            relations += "冲"
            weight = maxOf(weight, 6)
            conflict = true
        }
        if (p in liuHe) {
            relations += "六合"
            weight = maxOf(weight, 3)
        }
        if (p in pairXing) {
            relations += "刑"
            weight = maxOf(weight, 5)
            conflict = true
        }
        if (p in hai) {
            relations += "害"
            weight = maxOf(weight, 4)
        }
        if (p in po) {
            relations += "破"
            weight = maxOf(weight, 4)
        }
        halfCombine[p]?.let {
            relations += "半合${it}"
            weight = maxOf(weight, 2)
            resultElement = it
        }
        if (relations.isEmpty()) return null
        return InteractionEvidence(
            plane = "地支",
            sourceLabel = source.label,
            sourceSymbol = source.zhi,
            targetLabels = listOf(target.label),
            targetSymbols = listOf(target.zhi),
            relation = relations.distinct().joinToString("＋"),
            weight = weight,
            directConflict = conflict,
            resultElement = resultElement
        )
    }

    internal fun recomputeStructures(sites: List<Site>, current: Site): List<InteractionEvidence> {
        fun node(s: Site) = Node(s.label, s.gan, s.zhi, s.hidden, s.natal)
        return structureEvidence(node(current), sites.map(::node))
    }

    private fun structureEvidence(source: Node, field: List<Node>): List<InteractionEvidence> {
        val result = mutableListOf<InteractionEvidence>()
        val previousBranches = field.map { it.zhi }.toSet()
        val branches = previousBranches + source.zhi
        val structures = listOf(
            TripleStructure(setOf("申", "子", "辰"), "申子辰三合水", 4, "水"),
            TripleStructure(setOf("亥", "卯", "未"), "亥卯未三合木", 4, "木"),
            TripleStructure(setOf("寅", "午", "戌"), "寅午戌三合火", 4, "火"),
            TripleStructure(setOf("巳", "酉", "丑"), "巳酉丑三合金", 4, "金"),
            TripleStructure(setOf("亥", "子", "丑"), "亥子丑三会水", 4, "水"),
            TripleStructure(setOf("寅", "卯", "辰"), "寅卯辰三会木", 4, "木"),
            TripleStructure(setOf("巳", "午", "未"), "巳午未三会火", 4, "火"),
            TripleStructure(setOf("申", "酉", "戌"), "申酉戌三会金", 4, "金"),
            TripleStructure(setOf("寅", "巳", "申"), "寅巳申三刑齐", 6),
            TripleStructure(setOf("丑", "未", "戌"), "丑未戌三刑齐", 6),
            TripleStructure(setOf("辰", "戌", "丑", "未"), "辰戌丑未四墓库齐", 5)
        )
        structures.filter { branches.containsAll(it.need) && !previousBranches.containsAll(it.need) }.forEach { item ->
            val targets = field.filter { it.zhi in item.need }
            result += InteractionEvidence(
                plane = "组合",
                sourceLabel = source.label,
                sourceSymbol = source.zhi,
                targetLabels = targets.map { it.label },
                targetSymbols = targets.map { it.zhi },
                relation = item.name,
                weight = item.weight,
                directConflict = item.name.contains("刑"),
                resultElement = item.resultElement
            )
        }
        val natalHits = field.filter { it.natal && pair(source.zhi, it.zhi) in chong }
        if (natalHits.size > 1) {
            result += InteractionEvidence(
                plane = "组合",
                sourceLabel = source.label,
                sourceSymbol = source.zhi,
                targetLabels = natalHits.map { it.label },
                targetSymbols = natalHits.map { it.zhi },
                relation = "一支多冲",
                weight = 7,
                directConflict = true
            )
        }
        return result.distinctBy { it.relation + it.targetLabels.joinToString() }
    }

    private fun buildPalaces(layers: List<StructuredLayer>): List<PalaceActivation> {
        val evidence = layers.flatMap { it.branchRelations + it.structures }
        return natalPillars.mapNotNull { pillar ->
            val hits = evidence.filter { pillar in it.targetLabels }
            if (hits.isEmpty()) return@mapNotNull null
            val score = hits.sumOf { it.weight }.coerceAtMost(20)
            PalaceActivation(
                pillar = pillar,
                level = when {
                    score >= 10 -> "强"
                    score >= 5 -> "中"
                    else -> "条件性"
                },
                reasons = hits.sortedByDescending { it.weight }.map { "${it.sourceLabel}${it.sourceSymbol}：${it.relation}" }.distinct()
            )
        }.sortedByDescending { levelValue(it.level) }
    }

    private fun unresolved(reason: String) = PlainReading(emptyList(), null, reason,
        outlooks = listOf(TopicOutlook("", Fortune.UNCLEAR, reason.substringBefore('\n'), reason.substringBefore('\n'))))

    internal fun compareEarthClashReadings(impaired: PlainReading, preserved: PlainReading, clashes: String): PlainReading {
        if (impaired == preserved) return impaired
        fun result(reading: PlainReading) = reading.outlooks.filter { it.topic.isNotEmpty() }
            .joinToString("、") { it.topic + it.fortune.label }.ifEmpty { "主事不明" }
        if (impaired.directions.toSet() != preserved.directions.toSet()) {
            return unresolved("盘中有${clashes}。把地支里藏的水算作受损，推到${result(impaired)}。保留这处水，推到${result(preserved)}。")
        }
        if (impaired.directions.isEmpty()) return unresolved("盘中有${clashes}。两种取法都分不出主事。")

        val preservedByTopic = preserved.outlooks.associateBy { it.topic }
        val outlooks = impaired.outlooks.map { first ->
            val second = preservedByTopic.getValue(first.topic)
            when {
                first == second -> first
                first.fortune != second.fortune -> {
                    val note = "按藏水受损来算，${first.fortune.label}。保留藏水，${second.fortune.label}。"
                    TopicOutlook(first.topic, Fortune.UNCLEAR, note, note)
                }
                else -> first.copy(note = "藏水的两种取法都判为${first.fortune.label}。",
                    summary = first.summary.takeIf { it == second.summary }.orEmpty())
            }
        }
        // A specific example must survive both readings with the same supporting rule.
        val sameOutcomes = impaired.outlooks.all { it.fortune == preservedByTopic.getValue(it.topic).fortune }
        val sameExample = sameOutcomes && impaired.matter == preserved.matter && impaired.ruleKey == preserved.ruleKey
        val alternatives = if (sameOutcomes) impaired.alternatives.intersect(preserved.alternatives.toSet()).toList() else emptyList()
        val commonReasons = impaired.reason.lines().intersect(preserved.reason.lines().toSet())
        val reasons = (commonReasons + outlooks.map { it.note }).joinToString("\n")
        return PlainReading(impaired.directions, impaired.matter.takeIf { sameExample }, reasons,
            ruleKey = impaired.ruleKey.takeIf { sameExample }, alternatives = alternatives.takeIf { it.size > 1 }.orEmpty(),
            outlooks = outlooks)
    }

    private fun buildSignature(
        snapshot: AnalysisSnapshot,
        scope: AnalysisScope,
        deepest: StructuredLayer?,
        palaces: List<PalaceActivation>,
        layers: List<StructuredLayer>
    ): String {
        val tokens = linkedSetOf<String>()
        tokens += "engine=flow-1.1.0"
        tokens += "chart=${snapshot.gender}:${snapshot.natal.sortedBy { natalPillars.indexOf(it.label) }.joinToString("/") { it.ganZhi }}"
        snapshot.birth?.let { tokens += "birth=$it" }
        tokens += "sect=${snapshot.lateZiSect}"
        tokens += "dayMaster=${snapshot.dayMaster}"
        snapshot.daYun?.let { tokens += "dayun=${it.ganZhi}" }
        tokens += "scope=${scope.name}"
        deepest?.let {
            tokens += "gan=${it.ganZhi.substring(0, 1)}"
            tokens += "zhi=${it.ganZhi.substring(1, 2)}"
            tokens += "god=${it.tenGod}"
            (it.branchRelations + it.structures).forEach { evidence ->
                evidence.targetLabels.zip(evidence.targetSymbols).forEach { (label, symbol) ->
                    tokens += "route=${it.label}${it.ganZhi}>$label$symbol:${evidence.relation}"
                }
            }
        }
        palaces.forEach { tokens += "palace=${it.pillar}" }
        layers.flatMap { it.branchRelations + it.structures }.map { it.relation }.distinct().forEach { tokens += "rel=$it" }
        if (layers.flatMap { it.stemRelations }.any { it.directConflict }) tokens += "profile=stem-conflict" else tokens += "profile=stem-stable"
        return tokens.sorted().joinToString(",")
    }

    private fun elementRelation(sourceGan: String, targetGan: String): String {
        val source = ganElement[sourceGan].orEmpty()
        val target = ganElement[targetGan].orEmpty()
        return when {
            source == target -> "${source}同气"
            generates[source] == target -> "${source}生${target}"
            generates[target] == source -> "${source}得${target}生"
            controls[source] == target -> "${source}克${target}"
            controls[target] == source -> "${source}受${target}制"
            else -> "五行关系未定"
        }
    }

    private fun monthClimate(zhi: String): String = when (zhi) {
        "寅", "卯" -> "春季"
        "辰" -> "春末"
        "巳", "午" -> "夏季"
        "未" -> "夏末"
        "申", "酉" -> "秋季"
        "戌" -> "秋末"
        "亥", "子" -> "冬季"
        "丑" -> "冬末"
        else -> "时令未定"
    }

    private fun levelValue(level: String): Int = when (level) { "强" -> 3; "中" -> 2; else -> 1 }

    private data class TripleStructure(
        val need: Set<String>,
        val name: String,
        val weight: Int,
        val resultElement: String? = null
    )
}
