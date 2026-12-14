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
        val first = buildPlainReading(snapshot, scope, layers, history, keepWaterInClashingEarth = false)
        val branches = field.map { it.zhi }.toSet()
        val earthClashes = listOf("丑未", "辰戌").filter { pair -> pair.all { it.toString() in branches } }
        val plain = if (earthClashes.isEmpty()) first else {
            val second = buildPlainReading(snapshot, scope, layers, history, keepWaterInClashingEarth = true)
            compareEarthClashReadings(first, second, earthClashes.joinToString("、") { it + "冲" })
        }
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

    private enum class Subject(val title: String) {
        MONEY("钱款收支"), LEARNING_PAPERS("学习或办手续"), EXPRESSION("表达或创作"),
        STUDY("学习与培训"), RESPONSIBILITY("工作或学业上的职责"), ASSESSMENT("工作或学业考核"),
        QUALIFICATION("考试或资格审核"), APPROVAL("工作审批"), DOCUMENTS("学业或工作手续"),
        WORK_MONEY("工作上的收支"), RECEIPTS("费用核对"), EXPENSE_REVIEW("费用审核"),
        TEAM("团队分工"), PRESENTATION("汇报与展示"), FRIENDS("人际往来"), SHARED_COST("共同开支"),
        FAMILY_MONEY("家庭收支"), PERSONAL_PAPERS("个人手续"), HOME("日常生活"), LOVE("感情相处"),
        WRITING("写作与修改"), CREATION("个人作品"), PLAN("个人计划"),
        PLAN_COST("个人计划的开支"), WORK_CHANGE("岗位或工作安排有变"), STUDY_CHANGE("学业安排有变"),
        WORK_TRAVEL("因工作或学习换地点"), HOME_MOVE("出行或住处变动"), LOVE_CHANGE("感情相处有变")
    }

    private enum class Origin { NATAL_STEM, NATAL_ROOT, EARLIER, GROUP }
    private data class Clue(val text: String, val origin: Origin, val theme: String) {
        val vote get() = (if (origin == Origin.NATAL_ROOT) Origin.NATAL_STEM else origin) to theme
    }
    private data class Influence(val name: String, val group: String, val lost: Boolean = false, val observation: String? = null)
    private data class SubjectPath(
        val subject: Subject, val pillar: String, val group: String, val themes: Set<String>,
        val strength: Int, val confirmations: Int, val supported: Boolean, val visible: Boolean,
        val clash: Boolean, val joined: Boolean, val relation: String, val reasons: List<String>,
        val current: Influence, val additional: List<Influence>, val earlier: Influence?, val change: PathChange
    )
    private val subjectOrder = compareBy<SubjectPath>(
        { it.supported || it.change.size >= ChangeSize.SUPPORT && it.confirmations > 0 },
        { it.change.size }, { it.change.changes.any { effect -> effect.atPillar && effect.size == it.change.size } },
        { it.change.sourceActive || it.change.changes.isNotEmpty() },
        { it.strength }, { it.confirmations }, { it.visible })

    private fun bestPaths(paths: List<SubjectPath>): List<SubjectPath> {
        val top = paths.maxWithOrNull(subjectOrder) ?: return emptyList()
        return paths.filter { subjectOrder.compare(it, top) == 0 }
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

    /** Read the changed stem first. Other visible stems can explain its function,
     *  but an unchanged background alone cannot nominate an event. */
    private fun flowReading(
        snapshot: AnalysisSnapshot, dynamics: ChartDynamics, shifts: List<Transition>, balance: NatalSupport
    ): PlainReading {
        val active = dynamics.activeStems().map { (gan, label) -> GanZhiEngine.tenGod(snapshot.dayMaster, gan) to label }
        val strongest = shifts.maxOf(Transition::kind)
        val leading = shifts.filter { it.kind == strongest }
        val notes = mutableListOf<String>()
        val topics = leading.groupBy { godGroup(GanZhiEngine.tenGod(snapshot.dayMaster, it.gan)) }
        val results = topics.toSortedMap().map { (role, changes) ->
            val gods = changes.map { GanZhiEngine.tenGod(snapshot.dayMaster, it.gan) }
            val growing = changes.all { it.grows }
            fun companion(group: String) = active.firstOrNull { godGroup(it.first) == group }
            val seal = companion("印")
            val office = companion("官杀")
            val output = companion("食伤")
            val wealth = companion("财")
            val combined = changes.any { it.bound }
            val opposed = changes.any { it.kind == Shift.ROOT_CONTACT && !it.bound }
            val conflict = growing && (("正官" in gods && active.any { it.first == "伤官" }) ||
                ("伤官" in gods && active.any { it.first == "正官" }))
            var topic = broadSubject(role).title
            fun explain(pair: Pair<String, String>, text: String): String {
                notes += "${pair.second}为${pair.first}，仍能起作用。$text"
                return text
            }
            val summary = when {
                !growing -> "原先起作用的${gods.distinct().joinToString("、")}受到限制。"
                conflict -> {
                    topic = "工作或学业考核"
                    val other = active.first { it.first == if ("正官" in gods) "伤官" else "正官" }
                    explain(other, "伤官与正官同时起作用，着重看提交或展示的成果能否符合要求。" +
                        if (seal != null) "${seal.second}为${seal.first}，有制伤的可能。" else "")
                }
                role == "官杀" && seal != null || role == "印" && office != null -> {
                    topic = "学业或工作要求"
                    explain(if (role == "官杀") seal!! else office!!, "官杀生印，重点在按要求准备材料或学习。")
                }
                role == "食伤" && wealth != null || role == "财" && output != null -> {
                    topic = "成果与收入"
                    explain(if (role == "食伤") wealth!! else output!!, "食伤生财，重点在付出的劳动能否换来收入。")
                }
                role == "财" && office != null -> {
                    topic = "履行职责所需的资源"
                    explain(office, "财生官杀，重点在手头的资源能否支持任务。")
                }
                else -> changes.first().reason + "。"
            }
            val uncertain = combined || opposed || conflict || balance.strong == null || changes.map { it.grows }.distinct().size > 1
            val kind = when {
                uncertain -> Fortune.UNCLEAR
                balance.favorable(role) == growing -> Fortune.FAVORABLE
                else -> Fortune.ADVERSE
            }
            val caveat = when {
                combined -> "天干有合，得根也不能直接断顺利。"
                opposed -> "得根同时受冲，顺逆未定。"
                conflict -> "制约与表达并存，结果未定。"
                uncertain -> "扶抑方向未定。"
                else -> "按进入本期前的强弱，$role${if (growing) "增强" else "减弱"}，取${kind.label}。"
            }
            TopicOutlook(topic, kind, caveat, summary + if (combined || opposed) caveat else "")
        }
        val reasons = (shifts.sortedByDescending { it.kind }.map { it.reason + "。" } + notes + balance.reason +
            results.map { it.note }).distinct().joinToString("\n")
        if (results.size > 2) return unresolved("多项作用同时改变，主次未明。\n$reasons")
        return PlainReading(results.map { it.topic }, null, reasons, outlooks = results)
    }

    private fun buildPlainReading(
        snapshot: AnalysisSnapshot, scope: AnalysisScope, layers: List<StructuredLayer>, history: ReadingHistory,
        keepWaterInClashingEarth: Boolean
    ): PlainReading {
        val current = layers.lastOrNull()?.takeIf { it.label == scope.label }
            ?: return unresolved("缺少${scope.label}干支。")
        val earlier = layers.dropLast(1).asReversed()
        val dynamics = ChartDynamics.compare(snapshot, layers, keepWaterInClashingEarth)
        val elements = ganElement.values.distinct().associateBy { elementTenGodGroup(snapshot.dayMaster, it) }
        val paths = snapshot.natal.flatMap { subjectPaths(snapshot, scope, current, earlier, it, dynamics, elements) }
        val shifts = dynamics.transitions(snapshot, current)
        val decisive = paths.any { it.change.size == ChangeSize.DEPENDENCY }
        val balance = dynamics.balanceAtEntry(ganElement.getValue(snapshot.dayMaster))
        // A newly visible stem may already be represented by the same change at a
        // specific pillar. Preserve that location instead of counting the stem twice.
        val leaders = bestPaths(if (decisive) paths.filter { it.change.size == ChangeSize.DEPENDENCY } else paths)
        val localized = leaders.flatMap { it.change.changes }.map { it.element }.toSet()
        if (!decisive && shifts.any { it.kind >= Shift.ROOT_CONTACT || ganElement[it.gan] !in localized }) {
            return flowReading(snapshot, dynamics, shifts, balance)
        }
        if (paths.isEmpty()) return unresolved("${current.label}${current.ganZhi}与本命四柱没有可用的直接关系。")

        // Select subjects before looking at examples or past corrections. The existence of a
        // stock example must never decide which part of life, or which outcome, we display.
        val prior = earlier.firstOrNull()
        if (prior?.ganZhi == current.ganZhi && leaders.all { it.change.size == ChangeSize.CONTINUING }) {
            val wider = AnalysisScope.entries.find { it.label == prior.label }
            if (wider != null) {
                val previous = buildPlainReading(snapshot, wider, layers.dropLast(1), ReadingHistory(""), keepWaterInClashingEarth)
                val continuation = "${current.label}${current.ganZhi}与${prior.label}相同，原有判断延续。"
                return PlainReading(previous.directions, null, "$continuation\n${previous.reason}", outlooks =
                    previous.outlooks.map { it.copy(summary = listOf(continuation, it.summary).filter(String::isNotBlank).distinct().joinToString(" ")) })
            }
        }
        val bySubject = leaders.groupBy { it.subject }.toSortedMap(compareBy { it.title })
        val evidence = leaders.sortedBy { it.pillar + it.group }.flatMap { it.reasons }.distinct().joinToString("。", postfix = "。")
        if (leaders.all { it.change.size == ChangeSize.CONTINUING }) {
            return unresolved("${current.label}${current.ganZhi}只重复已有作用，未见新的主事。\n$evidence")
        }
        if (bySubject.size > 2) return unresolved("有三个以上同样有依据的方向，分不出哪件为主。\n$evidence")

        val outlooks = bySubject.map { (subject, group) -> judge(subject, group, balance, snapshot.dayMaster) }
        val notes = outlooks.map { it.note }
        val remaining = leaders.flatMap { it.change.changes }.map { it.reason }.distinct().filterNot { fact -> notes.any { fact in it } }
        val reasons = (listOf(evidence, balance.reason) + shifts.map { it.reason + "。" } + remaining + notes).distinct().joinToString("\n")
        val reading = PlainReading(bySubject.keys.map { it.title }, null, reasons, outlooks = outlooks)
        if (bySubject.size != 1 || scope == AnalysisScope.YEAR) return reading

        // Only examples for the chosen subject can be considered. A one-off errand is not an
        // annual forecast. A monthly example also needs a coarser period on this subject.
        val examples = leaders.filter { it.supported && it.change.size != ChangeSize.CONTINUING &&
            (it.change.sourceActive || it.change.changes.isNotEmpty()) &&
            (scope != AnalysisScope.MONTH || it.earlier?.group in it.themes) }
            .mapNotNull { path -> exampleFor(path)?.let { action ->
                action to "natal-v1:${path.pillar}:${path.group}:${path.relation}:$action"
            } }
            .distinct().filterNot { history.repeatedMiss(it.second) }
            .groupBy({ it.first }, { it.second })
            .filterValues { !history.missedTogether(it.toSet()) }
        val chosen = examples.entries.singleOrNull() ?: examples.entries.singleOrNull { history.hitTogether(it.value.toSet()) }
        return when {
            chosen != null -> reading.copy(matter = chosen.key, ruleKey = chosen.value.distinct().sorted().joinToString("&"))
            examples.size == 2 -> reading.copy(alternatives = examples.keys.sorted())
            else -> reading
        }
    }

    private fun judge(subject: Subject, paths: List<SubjectPath>, balance: NatalSupport, dayMaster: String): TopicOutlook {
        fun result(kind: Fortune, text: String, summary: String = "") = TopicOutlook(subject.title, kind, text, summary)
        if (balance.strong == null) return result(Fortune.UNCLEAR, "这张盘用扶抑法分不清吉凶。")
        if (paths.all { it.change.size == ChangeSize.CONTACT && it.additional.isEmpty() && !it.supported && !it.clash }) {
            return result(Fortune.UNCLEAR, "只有干支接触，未见这件事的支撑发生变化。")
        }
        if (paths.none { it.supported || it.change.size >= ChangeSize.SUPPORT || it.strength >= 3 }) {
            return result(Fortune.UNCLEAR, "本期对这件事的作用太弱，分不清有利还是不利。")
        }
        fun helps(effect: Influence) = balance.favorable(effect.group) != effect.lost
        fun explain(effect: Influence): String {
            effect.observation?.let { return it + if (helps(effect)) "，对这件事有利" else "，对这件事不利" }
            val verb = if (effect.lost) "受冲受制" else "起作用"
            return "${effect.name}的${effect.group}$verb，${if (helps(effect)) "对本命有利" else "对本命不利"}"
        }
        val judgments = paths.sortedBy { it.pillar + it.group }.map { path ->
            // Compare period influences only when they reach the same pillar and refer to
            // this subject. A clash alone says nothing about whether change is beneficial.
            val actual = path.change.changes
            val effects = if (actual.isNotEmpty()) {
                // Judge what became stronger or weaker at the natal recipient. A helper being
                // restrained is different from a new, unrooted helper simply failing to act.
                val main = actual.maxOf { it.size }
                actual.filter { it.size == main }.map { Influence(path.current.name, elementTenGodGroup(dayMaster, it.element), !it.grows, it.reason) }
                    .distinctBy { it.group to it.lost }
            } else {
                val additions = path.additional.filter { it.group != path.group || path.change.sourceActive }
                (listOfNotNull(path.current.takeIf { path.change.sourceActive }) + additions)
                    .distinctBy { it.group to it.lost }
            }
            if (effects.isEmpty()) return result(Fortune.UNCLEAR, path.change.basis.ifEmpty { "这件事在本期缺少能起作用的条件。" })
            val signs = effects.map(::helps).distinct()
            val kind = when {
                signs.size > 1 -> Fortune.MIXED
                signs.single() -> Fortune.FAVORABLE
                else -> Fortune.ADVERSE
            }
            kind to effects.distinct()
        }
        val agreed = judgments.map { it.first }.distinct().singleOrNull()
            ?: return result(Fortune.UNCLEAR, "同样有依据的取法，对吉凶的判断不同。")
        val effects = judgments.flatMap { it.second }.distinct()
        val summary = if (agreed == Fortune.MIXED) {
            fun side(effect: Influence): String {
                val theme = when (effect.group) {
                    "财" -> "钱款"
                    "印" -> "资料和帮助"
                    "官杀" -> "手续或考核"
                    "食伤" -> "表达和作品"
                    else -> "与人分工"
                }
                if (effect.lost) return if (helps(effect)) "${theme}方面的压力减轻" else "${theme}方面少了一份支持"
                val time = when {
                    effect.name.startsWith("大运") -> "较长时间看，"
                    effect.name.startsWith("流年") -> "当年"
                    effect.name.startsWith("流月") -> "当月"
                    effect.name.startsWith("流日") -> "当天"
                    else -> "这段时间"
                }
                return time + theme + if (helps(effect)) "方面较顺" else "方面有阻碍"
            }
            "${side(effects.first(::helps))}。${side(effects.first { !helps(it) })}。"
        } else ""
        return result(agreed, effects.joinToString("。", postfix = "。", transform = ::explain), summary)
    }

    private fun earlierContact(layer: StructuredLayer, pillar: String, currentBranch: InteractionEvidence? = null): InteractionEvidence? =
        layer.branchRelations.firstOrNull {
            pillar in it.targetLabels && ("冲" in it.relation.split("＋") || it.relation == "六合" ||
                currentBranch != null && it.sourceSymbol == currentBranch.sourceSymbol && it.relation == currentBranch.relation &&
                    it.relation.split("＋").any { type -> type in setOf("破", "刑", "害") })
        } ?: layer.structures.firstOrNull { it.resultElement != null && pillar in it.targetLabels }
        ?: layer.stemRelations.firstOrNull { pillar in it.targetLabels && (it.directConflict || "天干合" in it.relation) }

    private fun subjectPaths(
        snapshot: AnalysisSnapshot, scope: AnalysisScope, current: StructuredLayer, earlier: List<StructuredLayer>, pillar: PillarView,
        dynamics: ChartDynamics, elements: Map<String, String>
    ): List<SubjectPath> {
        val branch = current.branchRelations.firstOrNull { pillar.label in it.targetLabels }
        val stem = current.stemRelations.firstOrNull {
            pillar.label in it.targetLabels && (it.directConflict || "天干合" in it.relation)
        }
        val formations = current.structures.filter { it.resultElement != null && pillar.label in it.targetLabels }
        val penalties = current.structures.filter { it.directConflict && pillar.label in it.targetLabels && "三刑" in it.relation }
        if (branch == null && stem == null && formations.isEmpty() && penalties.isEmpty()) {
            return indirectPath(pillar, current, earlier, dynamics, elements, snapshot.gender)
        }
        val relations = branch?.relation.orEmpty().split("＋")
        val clash = "冲" in relations
        val joined = "六合" in relations && "破" !in relations && "刑" !in relations
        val friction = relations.any { it in setOf("刑", "破", "害") } || penalties.isNotEmpty()
        val strength = when {
            clash -> 5
            formations.isNotEmpty() -> 4
            joined -> 3
            friction || stem != null -> 2
            else -> 1
        }
        val longPeriod = scope == AnalysisScope.YEAR || scope == AnalysisScope.MONTH
        val birthYearBranch = snapshot.natal.single { it.label == "年柱" }.zhi
        val name = current.label + current.ganZhi
        val sourceZhi = current.ganZhi.last().toString()
        val visible = godGroup(current.tenGod)
        val sources = linkedMapOf(visible to "${current.label}天干${current.ganZhi.first()}为${current.tenGod}")
        val formed = formations.groupBy { elementTenGodGroup(snapshot.dayMaster, it.resultElement!!) }
        formed.forEach { (group, hits) -> sources.putIfAbsent(group, "${hits.first().relation}对应$group") }

        // A period can damage or restore a natal role different from the one on its own stem.
        // Look up that local change directly before assigning the subject.
        val localRoles = (pillar.hiddenTenGod + listOfNotNull(pillar.tenGod.takeIf { pillar.label != "日柱" })).distinct()
        val affected = localRoles.map(::godGroup).distinct().filter { group ->
            val change = dynamics.assess(pillar, setOf(elements.getValue(group)), elements.getValue(visible), false, true)
            change.changes.any { it.atPillar }
        }.toSet()

        val context = mutableMapOf<String, MutableList<Clue>>()
        fun addClue(group: String, text: String, origin: Origin) {
            context.getOrPut(group) { mutableListOf() }.add(Clue(text, origin, group))
        }
        if (pillar.label != "日柱") addClue(godGroup(pillar.tenGod), "${pillar.label}天干${pillar.gan}为${pillar.tenGod}", Origin.NATAL_STEM)
        pillar.hiddenTenGod.firstOrNull()?.let { root ->
            addClue(godGroup(root), "${pillar.zhi}中主气为$root", Origin.NATAL_ROOT)
        }
        val echoes = earlier.mapNotNull { layer -> earlierContact(layer, pillar.label, branch)?.let { layer to it } }
        val independentEcho = echoes.firstOrNull { (period, _) ->
            period.ganZhi != current.ganZhi && dynamics.activeBefore(ganElement.getValue(period.ganZhi.first().toString()))
        }
        if (independentEcho != null) {
            val (period, contact) = independentEcho
            addClue(godGroup(period.tenGod),
                "${period.label}${period.ganZhi}也作用于${pillar.label}（${contact.relation}），天干为${period.tenGod}", Origin.EARLIER)
        }
        current.latentThemes.firstOrNull()?.drop(1)?.let { mainQi ->
            val group = godGroup(mainQi)
            if (sourceZhi != pillar.zhi && group in context) {
                sources.putIfAbsent(group, "${current.label}地支${sourceZhi}中主气为$mainQi")
            }
        }
        val periodGroups = sources.keys.toSet()
        for (group in affected) sources.putIfAbsent(group, "${pillar.label}本身受影响的部分为$group")
        val contactText = buildList {
            if (branch != null) add("${name}与${pillar.label}${pillar.ganZhi}的地支关系为${branch.relation}")
            if (stem != null) add("${name}与${pillar.label}${pillar.ganZhi}的天干关系为${stem.relation}")
            for (hit in formations + penalties) {
                val partners = hit.targetLabels.zip(hit.targetSymbols).joinToString("、") { (label, zhi) -> label + zhi }
                add("${current.label}${sourceZhi}与${partners}构成${hit.relation}")
            }
        }
        val relation = (formations.map { it.relation } + listOfNotNull(branch?.relation, stem?.relation)).sorted().joinToString("/")
        val additions = formed.map { (group, hits) -> Influence(hits.first().relation, group) }
        val earlierInfluence = independentEcho?.first?.let { Influence(it.label + it.ganZhi, godGroup(it.tenGod)) }
        return sources.flatMap { (group, source) ->
            fun independent(clue: Clue): Boolean =
                !(clue.origin == Origin.NATAL_ROOT && group in formed && group != visible && clue.theme == group)
            val same = context[group].orEmpty().filter(::independent).toMutableList()
            if (group == visible) formed[group]?.firstOrNull()?.let { same.add(Clue(it.relation, Origin.GROUP, group)) }
            val paired = context.mapNotNull { (other, clues) ->
                if (group !in periodGroups && other !in affected && other !in periodGroups && other != earlierInfluence?.group) {
                    return@mapNotNull null
                }
                val subject = pairedSubject(pillar.label, group, other, context.keys, earlierInfluence?.group)
                    ?: return@mapNotNull null
                val procedure = if (subject == Subject.EXPENSE_REVIEW) context["官杀"].orEmpty() else emptyList()
                subject to (same + clues.filter(::independent) + procedure)
            }
            val candidates = paired.ifEmpty {
                val partnerContact = (joined || clash) && same.isNotEmpty()
                listOf(baseSubject(pillar.label, group, snapshot.gender, partnerContact) to same)
            }
            candidates.map { (subject, evidence) ->
                val clues = evidence.distinct()
                val origins = clues.map { it.origin }.toSet()
                val supported = when {
                    group in affected -> true
                    clues.isEmpty() -> false
                    strength >= 3 -> true
                    strength == 2 -> (branch != null && stem != null) || Origin.EARLIER in origins ||
                        (friction && (Origin.NATAL_STEM in origins || group == visible && Origin.NATAL_ROOT in origins)) ||
                        (stem != null && Origin.NATAL_ROOT in origins)
                    else -> Origin.EARLIER in origins
                }
                val themes = setOf(group) + clues.map { it.theme }
                val repeatedClash = independentEcho?.second?.relation?.split("＋")?.contains("冲") == true
                val travel = longPeriod && supported && clash && sourceZhi == travelBranch(birthYearBranch)
                val repeats = earlier.any { prior ->
                    val sameBranch = branch != null && prior.ganZhi.last() == current.ganZhi.last() &&
                        prior.branchRelations.any { pillar.label in it.targetLabels && it.relation == branch.relation }
                    val sameStem = stem != null && prior.ganZhi.first() == current.ganZhi.first() &&
                        prior.stemRelations.any { pillar.label in it.targetLabels && it.relation == stem.relation }
                    (branch == null || sameBranch) && (stem == null || sameStem) && (sameBranch || sameStem)
                } && formations.isEmpty()
                val change = dynamics.assess(pillar, themes.map(elements::getValue).toSet(), elements.getValue(group), repeats, true)
                val singleRole = if (paired.isNotEmpty()) singleLocalRole(change, snapshot.dayMaster, clues, formed.keys.intersect(themes)) else null
                val supportedSubject = singleRole?.let(::broadSubject) ?: subject
                val contextual = when {
                    singleRole != null -> supportedSubject
                    change.size == ChangeSize.CONTINUING -> subject
                    subject == Subject.LOVE && clash -> Subject.LOVE_CHANGE
                    travel && pillar.label == "日柱" && subject == Subject.HOME -> Subject.HOME_MOVE
                    travel && pillar.label == "月柱" && themes.any { it == "印" || it == "官杀" } &&
                        subject in changeableWork -> Subject.WORK_TRAVEL
                    longPeriod && supported && clash && repeatedClash && pillar.label == "月柱" && subject in changeableWork ->
                        if (earlierInfluence?.group == "印") Subject.STUDY_CHANGE else Subject.WORK_CHANGE
                    else -> subject
                }
                val movement = when (contextual) {
                    Subject.WORK_TRAVEL, Subject.HOME_MOVE -> listOf("年支${birthYearBranch}的驿马在$sourceZhi，本期又冲到${pillar.label}，取地点变化")
                    Subject.STUDY_CHANGE, Subject.WORK_CHANGE -> listOf("前一时段和本期都冲到月柱，取已有安排发生变化")
                    else -> emptyList()
                }
                val usedClues = if (singleRole == null) clues else clues.filter { it.theme == singleRole }
                val explanation = buildList {
                    addAll(contactText)
                    add(source)
                    addAll(usedClues.map { it.text })
                    addAll(movement)
                    if (singleRole != null) add("这处变化指向${contextual.title}")
                    if (change.basis.isNotBlank()) add(change.basis)
                }
                SubjectPath(contextual, pillar.label, group, themes,
                    strength, usedClues.distinctBy { it.vote }.size, supported, group == visible, clash, joined, relation,
                    explanation.distinct(), Influence(name, group), additions, earlierInfluence, change)
            }
        }
    }

    /** A single local change supports a broad subject. A composite reading needs another role in play. */
    private fun singleLocalRole(change: PathChange, dayMaster: String, clues: List<Clue>, formations: Set<String>): String? {
        val strongest = change.changes.filter { it.size == change.size }
        if (strongest.none { it.atPillar }) return null
        val element = strongest.map { it.element }.distinct().singleOrNull() ?: return null
        if (change.changes.any { it.atPillar && it.element != element }) return null
        val role = elementTenGodGroup(dayMaster, element)
        val hasSecondRole = formations.any { it != role } || clues.any {
            it.theme != role && (it.origin == Origin.EARLIER || it.origin == Origin.GROUP)
        }
        return role.takeUnless { hasSecondRole }
    }

    private fun broadSubject(role: String): Subject = when (role) {
        "财" -> Subject.MONEY
        "比劫" -> Subject.FRIENDS
        "印" -> Subject.LEARNING_PAPERS
        "食伤" -> Subject.EXPRESSION
        "官杀" -> Subject.RESPONSIBILITY
        else -> error("未知十神类别：$role")
    }

    private fun indirectPath(
        pillar: PillarView, current: StructuredLayer, earlier: List<StructuredLayer>, dynamics: ChartDynamics,
        elements: Map<String, String>, gender: Int
    ): List<SubjectPath> {
        // Trace a change through a previous carrier only if that carrier itself changed
        // and a natal dependency at its old destination changed too.
        val native = listOfNotNull(pillar.tenGod.takeIf { pillar.label != "日柱" }, pillar.hiddenTenGod.firstOrNull())
            .map(::godGroup).distinct()
        return earlier.flatMap { prior ->
            val hit = earlierContact(prior, pillar.label) ?: return@flatMap emptyList()
            val bridges = (current.stemRelations + current.branchRelations).filter { edge ->
                prior.label in edge.targetLabels && (edge.directConflict || edge.plane == "天干" && "克" in edge.relation)
            }
            bridges.flatMap bridge@{ edge ->
                val carrier = dynamics.changedCarrierElement(prior.label, edge.plane) ?: return@bridge emptyList()
                native.mapNotNull { group ->
                    val element = elements.getValue(group)
                    if (carrier != element && generates[carrier] != element && controls[carrier] != element) return@mapNotNull null
                    val change = dynamics.assess(pillar, setOf(element), carrier, false, false)
                    if (change.size != ChangeSize.DEPENDENCY || !dynamics.dependsOnPrior(prior.label, pillar, element, change)) return@mapNotNull null
                    val subject = baseSubject(pillar.label, group, gender, false)
                    val reason = "${current.label}${current.ganZhi}与${prior.label}${prior.ganZhi}发生${edge.relation}。${prior.label}原先通过${hit.relation}作用于${pillar.label}"
                    SubjectPath(subject, pillar.label, group, setOf(group), 0, 1, false, false, false, false,
                        edge.relation, listOf(reason), Influence(prior.label + prior.ganZhi, group), emptyList(), null, change)
                }
            }
        }.distinct()
    }

    private val changeableWork = setOf(Subject.RESPONSIBILITY, Subject.STUDY, Subject.QUALIFICATION,
        Subject.APPROVAL, Subject.DOCUMENTS, Subject.ASSESSMENT, Subject.TEAM)

    private fun travelBranch(year: String): String = when (year) {
        "申", "子", "辰" -> "寅"
        "寅", "午", "戌" -> "申"
        "亥", "卯", "未" -> "巳"
        "巳", "酉", "丑" -> "亥"
        else -> ""
    }

    private fun pairedSubject(
        pillar: String, group: String, other: String, context: Set<String>, earlier: String?
    ): Subject? {
        val pair = setOf(group, other)
        return when (pillar) {
            "月柱" -> when (pair) {
                setOf("官杀", "印") -> when (earlier) {
                    "印" -> Subject.QUALIFICATION
                    "官杀" -> Subject.APPROVAL
                    else -> Subject.DOCUMENTS
                }
                setOf("财", "印") -> if ("官杀" in context) Subject.EXPENSE_REVIEW else Subject.RECEIPTS
                setOf("官杀", "食伤") -> Subject.ASSESSMENT
                setOf("比劫", "财") -> Subject.SHARED_COST
                else -> null
            }
            "年柱" -> when (pair) {
                setOf("财", "比劫") -> Subject.SHARED_COST
                setOf("比劫", "印") -> Subject.FRIENDS
                else -> null
            }
            "日柱" -> when (pair) {
                setOf("财", "比劫") -> Subject.SHARED_COST
                setOf("财", "印") -> Subject.FAMILY_MONEY
                setOf("官杀", "印") -> Subject.PERSONAL_PAPERS
                else -> null
            }
            else -> when (pair) {
                setOf("食伤", "印") -> Subject.WRITING
                setOf("比劫", "食伤") -> Subject.EXPRESSION
                setOf("官杀", "印") -> Subject.PLAN
                else -> null
            }
        }
    }

    private fun baseSubject(pillar: String, group: String, gender: Int, partnerContact: Boolean): Subject =
        when (pillar) {
            "月柱" -> when (group) {
                "印" -> Subject.STUDY
                "官杀" -> Subject.RESPONSIBILITY
                "食伤" -> Subject.PRESENTATION
                "财" -> Subject.WORK_MONEY
                else -> Subject.TEAM
            }
            "年柱" -> if (group == "财") Subject.FAMILY_MONEY else Subject.FRIENDS
            "日柱" -> when {
                partnerContact && ((gender == 0 && group == "官杀") || (gender == 1 && group == "财")) -> Subject.LOVE
                group == "财" -> Subject.FAMILY_MONEY
                group == "比劫" -> Subject.FRIENDS
                else -> Subject.HOME
            }
            else -> when (group) {
                "食伤" -> Subject.CREATION
                "财" -> Subject.PLAN_COST
                else -> Subject.PLAN
            }
        }

    private fun exampleFor(path: SubjectPath): String? = when (path.subject) {
        Subject.EXPENSE_REVIEW -> "提交费用凭据供审核"
        Subject.RECEIPTS -> "核对一笔费用的凭据"
        Subject.QUALIFICATION -> "办理考试或资格审核手续"
        Subject.APPROVAL -> "提交工作材料供审批"
        Subject.DOCUMENTS, Subject.PERSONAL_PAPERS -> "提交办手续需要的材料"
        Subject.ASSESSMENT -> "参加一次考核"
        Subject.SHARED_COST -> when {
            path.pillar == "月柱" -> "与工作或学习上的同伴商定费用怎么分"
            path.clash -> "调整原有的费用分摊办法"
            else -> "和亲友商定一笔费用怎么分"
        }
        Subject.FAMILY_MONEY -> if ("印" in path.themes) "核对一笔家庭账目" else null
        Subject.WRITING -> "修改一份书面材料"
        Subject.TEAM -> if (path.joined || path.clash) "与同事重新商定分工" else null
        Subject.PLAN -> if ("官杀" in path.themes && "印" in path.themes) "按要求修改计划" else null
        Subject.LOVE -> if (path.joined) "与对方商量见面的安排" else null
        else -> null
    }

    private fun buildSignature(
        snapshot: AnalysisSnapshot,
        scope: AnalysisScope,
        deepest: StructuredLayer?,
        palaces: List<PalaceActivation>,
        layers: List<StructuredLayer>
    ): String {
        val tokens = linkedSetOf<String>()
        tokens += "engine=period-flow-v3"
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
