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
    val limit: String? = null
) {
    val headline: String get() = "方向：" + directions.joinToString("、").ifBlank { "无法判断" }
    val prediction: String get() = when {
        matter != null -> "具体事项：$matter。"
        alternatives.isNotEmpty() -> "并列的推测：" + alternatives.joinToString("；") + "。"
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
    val memoryBefore: String
)

object StructuredAnalysisEngine {
    private data class Node(
        val label: String,
        val gan: String,
        val zhi: String,
        val hiddenGan: List<String>,
        val natal: Boolean
    )

    private val ganElement = mapOf(
        "甲" to "木", "乙" to "木", "丙" to "火", "丁" to "火", "戊" to "土",
        "己" to "土", "庚" to "金", "辛" to "金", "壬" to "水", "癸" to "水"
    )
    private val zhiElement = mapOf(
        "子" to "水", "丑" to "土", "寅" to "木", "卯" to "木", "辰" to "土", "巳" to "火",
        "午" to "火", "未" to "土", "申" to "金", "酉" to "金", "戌" to "土", "亥" to "水"
    )
    private val hidden = mapOf(
        "子" to listOf("癸"), "丑" to listOf("己", "癸", "辛"), "寅" to listOf("甲", "丙", "戊"),
        "卯" to listOf("乙"), "辰" to listOf("戊", "乙", "癸"), "巳" to listOf("丙", "戊", "庚"),
        "午" to listOf("丁", "己"), "未" to listOf("己", "丁", "乙"), "申" to listOf("庚", "壬", "戊"),
        "酉" to listOf("辛"), "戌" to listOf("戊", "辛", "丁"), "亥" to listOf("壬", "甲")
    )
    private val generates = mapOf("木" to "火", "火" to "土", "土" to "金", "金" to "水", "水" to "木")
    private val controls = mapOf("木" to "土", "土" to "水", "水" to "火", "火" to "金", "金" to "木")

    private fun pair(a: String, b: String) = listOf(a, b).sorted().joinToString("")

    private val ganHe = setOf(pair("甲", "己"), pair("乙", "庚"), pair("丙", "辛"), pair("丁", "壬"), pair("戊", "癸"))
    private val ganChong = setOf(pair("甲", "庚"), pair("乙", "辛"), pair("丙", "壬"), pair("丁", "癸"))
    private val liuHe = setOf(pair("子", "丑"), pair("寅", "亥"), pair("卯", "戌"), pair("辰", "酉"), pair("巳", "申"), pair("午", "未"))
    private val chong = setOf(pair("子", "午"), pair("丑", "未"), pair("寅", "申"), pair("卯", "酉"), pair("辰", "戌"), pair("巳", "亥"))
    private val hai = setOf(pair("子", "未"), pair("丑", "午"), pair("寅", "巳"), pair("卯", "辰"), pair("申", "亥"), pair("酉", "戌"))
    private val po = setOf(pair("子", "酉"), pair("丑", "辰"), pair("寅", "亥"), pair("卯", "午"), pair("巳", "申"), pair("未", "戌"))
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

    fun analyze(
        snapshot: AnalysisSnapshot,
        target: LocalDateTime,
        scope: AnalysisScope,
        memoryRaw: String
    ): StructuredReading {
        val natalNodes = snapshot.natal.map { p ->
            Node(p.label, p.gan, p.zhi, p.hiddenGan, natal = true)
        }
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

        val palaces = buildPalaces(layers)
        val signature = buildSignature(snapshot, scope, layers.lastOrNull(), palaces, layers)
        val period = GanZhiEngine.periodIndex(snapshot, target, scope)
        val history = StructuredCalibrationEngine.history(memoryRaw, signature, period, target)
        val plain = buildPlainReading(snapshot, scope, layers, history)
        return StructuredReading(
            scope, natalBaseline(snapshot, natalNodes), layers, plain, palaces,
            signature, period, history.summary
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

    private data class Matter(val direction: String, val action: String? = null)
    private data class Interpretation(val matter: Matter, val explanation: String)
    private enum class Origin { NATAL_STEM, NATAL_ROOT, EARLIER, GROUP }
    private data class Clue(val text: String, val origin: Origin, val theme: String) {
        // A natal theme appearing in both the stem and the root is one corroborating theme.
        val vote get() = (if (origin == Origin.NATAL_ROOT) Origin.NATAL_STEM else origin) to theme
    }
    private data class Route(
        val matter: Matter,
        val reasons: List<String>,
        val strength: Int,
        val confirmations: Int,
        val visible: Boolean,
        val key: String
    )

    private val routeOrder = compareBy<Route>({ it.strength }, { it.confirmations }, { it.visible })

    private fun bestRoutes(routes: List<Route>): List<Route> {
        val top = routes.maxWithOrNull(routeOrder) ?: return emptyList()
        return routes.filter { routeOrder.compare(it, top) == 0 }
    }

    private fun ruleKey(routes: List<Route>) = routes.map { it.key }.distinct().sorted().joinToString("&")
    private fun reasons(routes: List<Route>) = routes.flatMap { it.reasons }.distinct().joinToString("。", postfix = "。")

    private fun buildPlainReading(
        snapshot: AnalysisSnapshot,
        scope: AnalysisScope,
        layers: List<StructuredLayer>,
        history: ReadingHistory
    ): PlainReading {
        val current = layers.lastOrNull()?.takeIf { it.label == scope.label }
            ?: return PlainReading(emptyList(), null, "缺少${scope.label}干支。")
        val earlier = layers.dropLast(1).asReversed()
        val routes = snapshot.natal.flatMap { pillar -> routesFor(snapshot, scope, current, earlier, pillar) }
        if (routes.isEmpty()) {
            return PlainReading(emptyList(), null, "${current.label}${current.ganZhi}与本命四柱没有可用的直接关系。",
                limit = "这个时段没有单独指向某件事的线索。")
        }

        // A direction and a dated action answer different questions. Rank comparable actions together.
        val concrete = routes.filter { it.matter.action != null }
        val allowed = concrete.filterNot { history.repeatedMiss(it.key) }
        val byAction = allowed.groupBy { it.matter.action!! }
            .filterValues { paths -> !history.missedTogether(paths.map { it.key }.toSet()) }
            .mapValues { (_, paths) -> bestRoutes(paths) }
        val best = bestRoutes(byAction.values.flatten())
        if (best.isEmpty()) {
            val broad = bestRoutes(routes)
            val directions = broad.map { it.matter.direction }.distinct().sorted().takeIf { it.size <= 2 }.orEmpty()
            val limit = when {
                concrete.isNotEmpty() -> "相同条件下的具体推测以前已多次落空。"
                directions.isEmpty() -> "线索分散在几件不同的事上。"
                broad.all { it.confirmations == 0 } -> "还缺一条能印证具体事项的线索。"
                else -> "能看出涉及的方面，具体会做什么还分不清。"
            }
            return PlainReading(directions, null, reasons(broad), limit = limit)
        }
        val tied = best.groupBy { it.matter.action!! }
        val past = if (tied.size > 1) tied.values.singleOrNull { paths ->
            history.hitTogether(paths.map { it.key }.toSet())
        } else null
        val chosen = past ?: tied.values.singleOrNull()
        if (chosen != null) {
            val directions = chosen.map { it.matter.direction }.distinct().sorted()
            val explanation = reasons(chosen) + if (past != null) "\n以前相同条件下，你至少两次确认这件事发生过。" else ""
            return PlainReading(directions, chosen.first().matter.action, explanation, ruleKey(chosen))
        }
        val directions = best.map { it.matter.direction }.distinct().sorted().takeIf { it.size <= 2 }.orEmpty()
        val alternatives = tied.keys.sorted().takeIf { it.size == 2 }.orEmpty()
        val limit = if (alternatives.isNotEmpty()) "这两件事的依据一样多，暂时分不清。"
            else "有几种同样说得通的解释，暂时分不清。"
        return PlainReading(directions, null, reasons(best), alternatives = alternatives, limit = limit)
    }

    private fun earlierContact(layer: StructuredLayer, pillar: String): InteractionEvidence? =
        layer.branchRelations.firstOrNull {
            pillar in it.targetLabels && ("冲" in it.relation.split("＋") || it.relation == "六合")
        } ?: layer.structures.firstOrNull { it.resultElement != null && pillar in it.targetLabels }
        ?: layer.stemRelations.firstOrNull { pillar in it.targetLabels && (it.directConflict || "天干合" in it.relation) }

    private fun routesFor(
        snapshot: AnalysisSnapshot,
        scope: AnalysisScope,
        current: StructuredLayer,
        earlier: List<StructuredLayer>,
        pillar: PillarView
    ): List<Route> {
        val branch = current.branchRelations.firstOrNull { pillar.label in it.targetLabels }
        val stem = current.stemRelations.firstOrNull {
            pillar.label in it.targetLabels && (it.directConflict || "天干合" in it.relation)
        }
        val formations = current.structures.filter { it.resultElement != null && pillar.label in it.targetLabels }
        val groupClues = current.structures.filter { it.directConflict && pillar.label in it.targetLabels && it.relation.contains("三刑") }
        if (branch == null && stem == null && formations.isEmpty() && groupClues.isEmpty()) return emptyList()
        val relations = branch?.relation.orEmpty().split("＋")
        val clash = "冲" in relations
        val joined = "六合" in relations && "破" !in relations && "刑" !in relations
        val friction = relations.any { it == "刑" || it == "破" || it == "害" } || groupClues.isNotEmpty()
        val strength = when {
            clash -> 5
            formations.isNotEmpty() -> 4
            joined -> 3
            friction || stem != null -> 2
            else -> 1
        }
        val sourceZhi = current.ganZhi.last().toString()
        val visibleGroup = godGroup(current.tenGod)
        val sources = linkedMapOf(visibleGroup to "${current.label}天干${current.ganZhi.first()}为${current.tenGod}")
        val formed = formations.groupBy { elementTenGodGroup(snapshot.dayMaster, it.resultElement!!) }
        formed.forEach { (group, hits) -> sources.putIfAbsent(group, "${hits.first().relation}对应$group") }

        val context = mutableMapOf<String, MutableList<Clue>>()
        fun addClue(group: String, text: String, origin: Origin) {
            context.getOrPut(group) { mutableListOf() }.add(Clue(text, origin, group))
        }
        if (pillar.label != "日柱") addClue(godGroup(pillar.tenGod), "${pillar.label}天干${pillar.gan}为${pillar.tenGod}", Origin.NATAL_STEM)
        pillar.hiddenTenGod.firstOrNull()?.let { root ->
            addClue(godGroup(root), "${pillar.zhi}中主气为$root", Origin.NATAL_ROOT)
        }
        // Prefer the nearest time layer that actually reaches this pillar.
        val echo = earlier.firstNotNullOfOrNull { layer -> earlierContact(layer, pillar.label)?.let { layer to it } }
        if (echo != null) {
            val (period, contact) = echo
            addClue(godGroup(period.tenGod),
                "${period.label}${period.ganZhi}也作用于${pillar.label}（${contact.relation}），天干为${period.tenGod}", Origin.EARLIER)
        }
        current.latentThemes.firstOrNull()?.let { mainQi ->
            val group = godGroup(mainQi.drop(1))
            if (sourceZhi != pillar.zhi && group in context) {
                sources.putIfAbsent(group, "${current.label}地支${sourceZhi}中主气为${mainQi.drop(1)}")
            }
        }
        val path = buildList {
            if (branch != null) add("${current.label}${current.ganZhi}与${pillar.label}${pillar.ganZhi}的地支关系为${branch.relation}")
            if (stem != null) add("${current.label}${current.ganZhi}与${pillar.label}${pillar.ganZhi}的天干关系为${stem.relation}")
            for (hit in formations + groupClues) {
                val partners = hit.targetLabels.zip(hit.targetSymbols).joinToString("、") { (label, zhi) -> label + zhi }
                add("${current.label}${sourceZhi}与${partners}构成${hit.relation}")
            }
        }
        val relationKey = formations.map { it.relation }.sorted().joinToString("+") + "/" + branch?.relation.orEmpty()
        return sources.flatMap { (group, source) ->
            // The trine's own central branch and the day stem cannot corroborate themselves.
            val same = context[group].orEmpty().filterNot {
                it.origin == Origin.NATAL_ROOT && group in formed && group != visibleGroup
            }.distinctBy { it.origin }.toMutableList()
            if (group == visibleGroup) formed[group]?.firstOrNull()?.let { same.add(Clue(it.relation, Origin.GROUP, group)) }
            val paired = context.mapNotNull { (other, clues) ->
                val interpretation = pairedMatter(pillar.label, group, other) ?: return@mapNotNull null
                if (pillar.label == "月柱" && setOf(group, other) == setOf("财", "印")) {
                    // Documents and expenses point to receipts. Naming reimbursement also needs
                    // a separate indication of a formal procedure on this same pillar.
                    val procedure = context["官杀"].orEmpty()
                    if (procedure.isNotEmpty()) {
                        return@mapNotNull Interpretation(Matter("工作收支", "提交一笔报销申请"),
                            "费用、单据和审核要求同时出现，推测会申请报销") to (same + clues + procedure)
                    }
                }
                interpretation to (same + clues)
            }
            val candidates = paired.ifEmpty {
                val matter = interpret(pillar.label, group, scope, clash, joined, snapshot.gender)
                val meaning = when (group) {
                    "印" -> "印在这里取学习和资料的意思"
                    "财" -> if (matter.direction == "感情") "这里按日柱的关系看感情" else "财在这里指钱和支出"
                    "食伤" -> "食伤在这里指表达或做出作品"
                    "官杀" -> if (matter.direction == "感情") "这里按日柱的关系看感情" else "官杀在这里指工作或学业上的要求"
                    else -> "比劫在这里指身边的同辈"
                }
                listOf(Interpretation(matter, meaning) to same)
            }
            candidates.map { (interpretation, evidence) ->
                val matter = interpretation.matter
                val clues = evidence.distinct()
                val origins = clues.map { it.origin }.toSet()
                val supported = when {
                    clues.isEmpty() -> false
                    strength >= 3 -> true
                    // A branch relation needs independent stem or earlier-period support. A stem-only
                    // relation needs root or earlier-period support. A repeated branch alone is insufficient.
                    strength == 2 -> (branch != null && stem != null) ||
                        Origin.EARLIER in origins ||
                        (friction && (Origin.NATAL_STEM in origins || group == visibleGroup && Origin.NATAL_ROOT in origins)) ||
                        (stem != null && Origin.NATAL_ROOT in origins)
                    else -> Origin.EARLIER in origins && echo?.first?.ganZhi != current.ganZhi
                }
                val explanation = if (supported && matter.action != null) listOf(interpretation.explanation) else emptyList()
                Route(
                    if (supported) matter else matter.copy(action = null),
                    (explanation + path + source + clues.map { it.text }).distinct(),
                    strength, clues.distinctBy { it.vote }.size, group == visibleGroup, "${pillar.label}:$group:$relationKey:${matter.action.orEmpty()}"
                )
            }
        }
    }

    private fun pairedMatter(pillar: String, current: String, other: String): Interpretation? {
        val themes = setOf(current, other)
        return when {
            pillar == "月柱" && themes == setOf("官杀", "印") -> Interpretation(Matter("学业与工作", "提交一份材料供审核"), "这条规则把官杀理解为审核要求，把印理解为书面材料")
            pillar == "月柱" && themes == setOf("财", "印") -> Interpretation(Matter("工作收支", "核对一笔工作费用的票据"), "财指费用，印指单据，合起来推测为核对票据")
            pillar == "月柱" && themes == setOf("官杀", "食伤") -> Interpretation(Matter("学业与工作", "参加一次考核"), "食伤指当面表达，官杀指考核要求")
            pillar == "时柱" && themes == setOf("食伤", "印") -> Interpretation(Matter("写作", "修改一份稿件"), "食伤指写作，印指文字材料")
            pillar in setOf("年柱", "日柱") && themes == setOf("财", "比劫") -> Interpretation(Matter("共同开支", "和别人分摊一笔费用"), "财指费用，比劫指同辈，合起来推测为分摊开支")
            pillar == "日柱" && themes == setOf("财", "印") -> Interpretation(Matter("日常开支", "核对一笔家庭账单"), "日柱取日常生活，财指费用，印指单据")
            pillar == "日柱" && themes == setOf("官杀", "印") -> Interpretation(Matter("个人手续", "提交办理个人手续所需的材料"), "日柱取个人事务，官杀指手续要求，印指书面材料")
            pillar == "年柱" && themes == setOf("比劫", "印") -> Interpretation(Matter("朋友往来", "和熟人交换学习资料"), "年柱取人际往来，比劫指同辈，印指学习资料")
            pillar == "时柱" && themes == setOf("比劫", "食伤") -> Interpretation(Matter("个人作品", "与别人合做一件作品"), "时柱取作品，食伤指创作，比劫指同伴")
            pillar == "时柱" && themes == setOf("官杀", "印") -> Interpretation(Matter("个人计划", "按要求修改一份计划书"), "时柱取计划，官杀指要求，印指书面材料")
            else -> null
        }
    }

    private fun interpret(
        pillar: String,
        group: String,
        scope: AnalysisScope,
        clash: Boolean,
        join: Boolean,
        gender: Int
    ): Matter {
        val short = scope == AnalysisScope.DAY || scope == AnalysisScope.HOUR
        return when (pillar) {
            "月柱" -> when (group) {
                "印" -> Matter("学习", if (short) "上一节课" else "参加培训")
                "官杀" -> Matter("学业与工作", "参加一次考核")
                "食伤" -> Matter("学业与工作", if (short) "做一次口头汇报" else "汇报一项工作进展")
                "财" -> Matter("工作收支", "核对一笔工作费用")
                else -> Matter("团队分工", if (clash) "团队重新分配工作" else "与同事商定分工")
            }
            "年柱" -> when (group) {
                "比劫" -> Matter("朋友往来", when { clash -> "原定的聚会改期"; join -> "和朋友见面"; else -> null })
                else -> Matter("家庭与人际往来")
            }
            "日柱" -> when {
                (gender == 0 && group == "官杀") || (gender == 1 && group == "财" && join) ->
                    Matter("感情", if (join) "和有好感的人见面" else null)
                group == "财" -> Matter("日常开支", "支付一笔家用")
                group == "比劫" && join -> Matter("日常往来", "和熟人见面")
                else -> Matter("日常生活")
            }
            else -> when (group) {
                "食伤" -> Matter("个人作品", if (short) "修改自己的作品" else "提交一件作品")
                "印" -> Matter("个人计划", "为一项计划收集资料")
                "财" -> Matter("个人计划的开支", "为一项计划购买用品")
                else -> Matter("个人计划")
            }
        }
    }

    private fun buildSignature(
        snapshot: AnalysisSnapshot,
        scope: AnalysisScope,
        deepest: StructuredLayer?,
        palaces: List<PalaceActivation>,
        layers: List<StructuredLayer>
    ): String {
        val tokens = linkedSetOf<String>()
        tokens += "engine=local-rule-v2"
        tokens += "chart=${snapshot.gender}:${snapshot.natal.joinToString("/") { it.ganZhi }}"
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

    private fun godGroup(god: String): String = when (god) {
        "比肩", "劫财", "比劫" -> "比劫"
        "食神", "伤官", "食伤" -> "食伤"
        "正财", "偏财", "财" -> "财"
        "正官", "七杀", "官杀" -> "官杀"
        "正印", "偏印", "印" -> "印"
        else -> god
    }

    private fun elementTenGodGroup(dayMaster: String, element: String): String {
        val me = ganElement[dayMaster].orEmpty()
        return when {
            me == element -> "比劫"
            generates[me] == element -> "食伤"
            controls[me] == element -> "财"
            controls[element] == me -> "官杀"
            generates[element] == me -> "印"
            else -> ""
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
