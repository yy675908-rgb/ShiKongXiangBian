package com.shikongxiangbian.app

import com.shikongxiangbian.app.StructuredAnalysisEngine.ganElement
import com.shikongxiangbian.app.StructuredAnalysisEngine.generates

/** Experimental interpretation. Never feeds profession labels back into the main forecast. */
data class WorkPath(
    val natal: String,
    val luck: String,
    val year: String,
    val month: String?,
    val evidence: String
) {
    fun report() = listOfNotNull("原局　$natal", "大运　$luck", "流年　$year", month?.let { "流月　$it" },
        "取象依据　$evidence").joinToString("\n")
}

internal object WorkPathEngine {
    // Relative to the day element, in generating order.
    private enum class Axis(val label: String, val task: String) {
        PEER("比劫", "协同分工"), OUTPUT("食伤", "成果交付"), MONEY("财", "经费与资源"),
        OFFICE("官杀", "职责与标准"), KNOWLEDGE("印", "专业知识与凭据")
    }

    private data class Pattern(val a: Axis, val b: Axis, val title: String, val question: String) {
        val axes = setOf(a, b)
    }

    private val patterns = listOf(
        Pattern(Axis.OFFICE, Axis.KNOWLEDGE, "重资质与规范的专业工作", "专业材料能否通过审核"),
        Pattern(Axis.KNOWLEDGE, Axis.OUTPUT, "研究、教学或技术写作", "能否把掌握的知识整理成可交付的成果"),
        Pattern(Axis.OUTPUT, Axis.MONEY, "产品开发或有偿技术服务", "交付成果后能否取得报酬"),
        Pattern(Axis.MONEY, Axis.OFFICE, "运营或项目管理", "可用资源能否满足项目要求"),
        Pattern(Axis.OUTPUT, Axis.OFFICE, "技术执行或质量控制", "交付的成果能否达标"),
        Pattern(Axis.PEER, Axis.MONEY, "合作经营或资源协调", "合作方如何分配资源"),
        Pattern(Axis.PEER, Axis.OUTPUT, "团队创作或协同生产", "分工能否按时产生成果")
    )

    private data class Support(val visible: List<String>, val roots: Set<String>, val usable: Boolean) {
        val ready get() = visible.isNotEmpty() && roots.isNotEmpty() && usable
    }

    // The same assumptions about hidden water must be used throughout each comparison.
    private class State(sites: List<Site>, elements: Map<Axis, String>, preserve: Boolean) {
        private val force = ForceState(sites, preserve)
        private val data = elements.mapValues { (_, e) ->
            val stems = sites.filter { it.label != "日柱" && it.stem == e }.map { it.label + it.gan }.sorted()
            Support(stems, force.rootKeys(e), force.active(e))
        }
        operator fun get(axis: Axis) = data.getValue(axis)
        fun supports(p: Pattern) = p.axes.all { this[it].ready }
    }

    private enum class Delta(val text: String) {
        OPEN("开始起作用"), BLOCK("失去有效支撑"), GAIN("添根"), LOSS("根气减少"), MOVE("根的位置改变")
    }

    private fun changes(from: State, to: State): Map<Axis, Delta> = buildMap {
        for (axis in Axis.entries) {
            val a = from[axis]
            val b = to[axis]
            val delta = when {
                a.ready != b.ready -> if (b.ready) Delta.OPEN else Delta.BLOCK
                !a.ready -> continue
                a.roots.size < b.roots.size -> Delta.GAIN
                a.roots.size > b.roots.size -> Delta.LOSS
                a.roots != b.roots -> Delta.MOVE
                else -> continue
            }
            put(axis, delta)
        }
    }

    private fun Map<Axis, Delta>.description() = entries.joinToString("，") {
        it.key.label + "（" + it.key.task + "）" + it.value.text
    }.ifBlank { "原有职业相关条件未见明显变化" }

    fun assess(natal: List<PillarView>, layers: List<StructuredLayer>): WorkPath {
        val birth = natal.sortedBy { it.label }.map { Site(it.label, it.gan, it.zhi, it.hiddenGan, true) }
        val day = birth.single { it.label == "日柱" }.stem
        val elements = Axis.entries.zip(generateSequence(day) { generates.getValue(it) }.take(5).toList()).toMap()
        val routes = NatalRoutes(birth)
        val input = layers.filter { it.label in setOf("大运", "流年", "流月") }.associate { l ->
            l.label to Site(l.label, l.ganZhi.take(1), l.ganZhi.takeLast(1), l.latentThemes.map { it.take(1) }, false)
        }
        // Only natal sites enter the baseline. No age, biography, event log or luck pillar.
        fun states(sites: List<Site>) = listOf(false, true).map { State(sites, elements, it) }
        val origin = states(birth)
        val candidates = patterns.filter { p -> origin.all { it.supports(p) } }
        fun route(p: Pattern) = routes.between(elements.getValue(p.a), elements.getValue(p.b))
        val leaders = routes.leaders(candidates, ::route)
        val base = when {
            leaders.isEmpty() -> "缺少能相互印证的条件，职业方向未定。"
            leaders.size > 2 -> "多种工作方式并列，职业方向未定。"
            else -> leaders.joinToString(" 或 ") { it.title }
        }
        val support = Axis.entries.filter { axis -> origin.all { it[axis].ready } }.joinToString("、") { axis ->
            val roots = origin[0][axis].roots.intersect(origin[1][axis].roots)
            val labels = birth.filter { it.label in roots }.joinToString("、") { it.label + it.zhi }
            origin.first()[axis].visible.joinToString("与") + "为" + axis.label + "（根在" + labels + "）"
        }
        val evidence = buildList {
            add("原局透出、有根且未被制住的十神（不计日干）：${support.ifBlank { "无" }}。")
            if (leaders.size in 1..2) for (p in leaders) {
                add("${p.a.label}与${p.b.label}并见，${route(p)?.detail}，试取${p.title}。")
            }
            for (p in candidates - leaders.toSet()) {
                add("次选${p.title}，${route(p)?.detail}。")
            }
        }.joinToString("")
        val luckSite = input["大运"]
        val luckSites = birth + listOfNotNull(luckSite)
        val luck = states(luckSites)
        fun common(a: List<State>, b: List<State>): Map<Axis, Delta> {
            val x = changes(a[0], b[0])
            val y = changes(a[1], b[1])
            return x.filter { (axis, d) -> y[axis] == d }
        }
        val decade = common(origin, luck)
        val reference = leaders.singleOrNull()
        val effect = if (reference == null) "" else {
            val affected = decade.filterKeys { it in reference.axes }
            val obstacles = affected.filterValues { it == Delta.LOSS || it == Delta.BLOCK }.keys
            val help = affected.filterValues { it == Delta.GAIN || it == Delta.OPEN }.keys
            buildString {
                if (help.isNotEmpty()) append("原局中的" + help.joinToString("、") { it.task } + "得到支持。")
                if (obstacles.isNotEmpty()) append(obstacles.joinToString("、") { it.task } + "方面的支持减弱。")
            }
        }
        val luckText = if (luckSite == null) "尚未起运，直接与原局比较。"
            else luckSite.gan + luckSite.zhi + "　" + decade.description() + "。" + effect
        val yearSite = input["流年"] ?: return WorkPath(base, luckText, "缺少流年。", null, evidence)
        val yearSites = luckSites + yearSite
        val year = states(yearSites)
        val annual = common(luck, year)
        val options = patterns.filter { p ->
            p.axes.any { it in annual } && year.all { it.supports(p) } && luck.none { it.supports(p) }
        }
        val current = leaders.filter { p -> p.axes.any { it in annual } && year.all { it.supports(p) } }
        val weakened = leaders.filter { p -> p.axes.any { annual[it] == Delta.BLOCK } }
        val annotation = when {
            options.size == 1 && options.single() in leaders -> "原局的工作条件在本年恢复。"
            options.size == 1 -> "本年新增可检验的方向：${options.single().title}。"
            options.size > 1 -> "新增方向不止一个，暂不区分。"
            current.size == 1 && current.single().axes.all { it in annual } ->
                "本年可核对${current.single().question}。"
            weakened.isNotEmpty() -> "原局推测的工作方向在本年受到制约。"
            else -> ""
        }
        val yearText = yearSite.gan + yearSite.zhi + "　" + annual.description() + "。" + annotation
        val monthText = input["流月"]?.let { site ->
            val layer = layers.single { it.label == "流月" }
            val now = states(yearSites + site)
            val monthly = common(year, now)
            val introduced = patterns.filter { p ->
                p.axes.any { monthly[it] == Delta.OPEN } && year.none { it.supports(p) } && now.all { it.supports(p) }
            }
            val relevant = (leaders + options + introduced).distinct().filter { p ->
                p.axes.any { it in monthly } && (year.all { it.supports(p) } || now.all { it.supports(p) })
            }
            val match = relevant.singleOrNull()
            val link = if (introduced.size > 1) "本月出现多种新组合，暂不定主次。"
            else if (introduced.size == 1 && introduced.single() !in leaders) {
                "本月新出现的工作线索为${introduced.single().title}，仅供本月核对。"
            } else if (match == null) "" else {
                val y = annual.filterKeys { it in match.axes }
                val m = monthly.filterKeys { it in match.axes }
                // Root count alone cannot identify an event. Look for a separate
                // direct contact on the changed natal stem or a functional switch.
                val touched = birth.filter { it.label != "日柱" && it.stem in m.keys.map(elements::getValue) &&
                    it.gan in site.hidden }.map { it.label }
                val hits = layer.stemRelations.filter { hit -> hit.targetLabels.any { it in touched } }
                val clash = hits.any { it.directConflict }
                val joined = hits.any { "天干合" in it.relation }
                val weak = m.filterValues { it == Delta.LOSS || it == Delta.BLOCK }.keys
                when {
                    weak.isNotEmpty() -> "本月阻力集中在" + weak.joinToString("、") { it.task } + "。"
                    m.any { (axis, d) -> d == Delta.OPEN && y[axis] == Delta.BLOCK } ->
                        "本年受到制约的条件在本月恢复。"
                    m.keys.all { it in y } && m.all { (axis, d) -> y[axis] == d } ->
                        "这一项延续流年变化，未见另一项依据。"
                    m.values.any { it == Delta.MOVE } -> "支撑位置改变，暂不能判断具体事项。"
                    clash -> "本月添根同时遇冲，原有安排可能调整。"
                    !joined && Delta.OPEN !in m.values -> "只有支撑增加，具体事项未定。"
                    match.axes.all { it in m } -> "两项条件在本月同时变化，可核对${match.question}。"
                    y.isNotEmpty() && m.keys.any { it !in y } && match.axes.all { it in y || it in m } ->
                        "流年与流月分别牵动两项条件，可核对${match.question}。"
                    else -> ""
                }
            }
            site.gan + site.zhi + "　" + monthly.description() + "。" + link
        }
        return WorkPath(base, luckText, yearText, monthText, evidence)
    }
}
