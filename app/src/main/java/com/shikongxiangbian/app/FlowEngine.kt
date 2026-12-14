package com.shikongxiangbian.app

import com.shikongxiangbian.app.StructuredAnalysisEngine.controls
import com.shikongxiangbian.app.StructuredAnalysisEngine.ganElement
import com.shikongxiangbian.app.StructuredAnalysisEngine.generates

/** Compare complete states before translating any element into a life domain. */
internal object FlowEngine {
    private val elements = generates.keys
    private fun parent(e: String) = generates.entries.single { it.value == e }.key
    private fun attacker(e: String) = controls.entries.single { it.value == e }.key

    private enum class Role(val nameCn: String, val topic: String, val objectName: String, val action: String) {
        PEER("比劫", "协作与分工", "可分担任务的人手", "和他人分工"),
        OUTPUT("食伤", "表达与成果", "能拿出来的成果", "完成并展示成果"),
        WEALTH("财", "收支与资源", "可用的钱款和物资", "安排收支和资源"),
        DUTY("官杀", "工作或学业要求", "明确的任务要求", "按要求完成任务"),
        SEAL("印", "学习与材料", "可用的资料和指导", "准备材料或学习")
    }

    private fun role(day: String, e: String) = when (e) {
        day -> Role.PEER
        generates[day] -> Role.OUTPUT
        controls[day] -> Role.WEALTH
        attacker(day) -> Role.DUTY
        else -> Role.SEAL
    }

    private enum class Kind { ROOT, REVEAL, FORMATION, FIRST_ROOT, LINK, SWITCH, BRIDGE }
    private enum class Contact(val label: String) {
        JOIN("干合"), CLASH("干冲"), BOTH_CLASH("干支同冲"), JOIN_CLASH("干合支冲")
    }

    private data class Change(
        val element: String, val kind: Kind, val gain: Boolean, val detail: String,
        val via: String? = null, val conflict: Boolean = false,
        val contacts: Map<String, Contact> = emptyMap()
    ) {
        val identity get() = listOf(element, kind, gain, via, conflict, contacts)
    }

    private fun List<String>.names() = joinToString("、").ifEmpty { "无" }

    private class Frame(val force: ForceState) {
        val exposed = force.sites.groupBy { it.stem }
        val month = force.sites.single { it.label == "月柱" }
        fun visible(e: String) = exposed[e].orEmpty().any { it.label != "日柱" }
        fun usable(e: String) = visible(e) && force.active(e)
        fun carrier(e: String) = force.stemNames(e).names()
        // The day stem can conduct a generating sequence. It does not by itself
        // establish the presence of a peer or collaborator.
        fun source(e: String) = force.active(parent(e))
        fun tension(e: String) = force.active(attacker(e)) && usable(e)
        fun through(e: String) = tension(e) && source(e) && force.rootKeys(parent(e)).isNotEmpty()
    }

    private fun changes(start: Frame, end: Frame, layer: StructuredLayer): List<Change> = buildList {
        val old = start.force
        val now = end.force
        val current = now.sites.last()
        for (e in elements) {
            val a = old.rootKeys(e)
            val b = now.rootKeys(e)
            val prior = start.usable(e)
            val next = end.usable(e)
            val wasVisible = start.visible(e)
            val relevant = wasVisible || end.visible(e) || old.sites.any { it.natal && it.main == e }
            val names = end.carrier(e)
            val roots = "${e}根由〔${old.rootNames(e).names()}〕变为〔${now.rootNames(e).names()}〕"
            val firstStem = current.stem == e && old.sites.none { it.gan == current.gan }
            val emerged = firstStem && next && old.sites.any {
                it.rootKey in b && current.gan in it.hidden
            }
            if (emerged) {
                val origins = old.sites.filter { it.rootKey in b && current.gan in it.hidden }.map { it.label + it.zhi }.sorted()
                add(Change(e, Kind.REVEAL, true, "${origins.names()}所藏的${current.gan}本期首次透出，为${layer.tenGod}"))
            }
            if (prior != next && !(e == old.sites.single { it.label == "日柱" }.stem && old.active(e) && now.active(e))) {
                val detail = when {
                    !next && now.controllers[e] != null -> "$names 受${end.carrier(now.controllers.getValue(e)!!)}制约"
                    !next -> "$names 失去支撑"
                    old.controllers[e] != null && wasVisible -> "${start.carrier(old.controllers.getValue(e)!!)}对$names 的制约解除"
                    wasVisible -> "$names 恢复作用"
                    old.sites.none { it.stem == e || e in it.roots } -> "此前全局无$e，$names 本期进入并起作用"
                    else -> "$names 本期开始起作用"
                }
                add(Change(e, Kind.SWITCH, next, detail.replace(" ", "")))
            }
            if (relevant && a != b) {
                val gained = b - a
                val lost = a - b
                val contacts = sortedMapOf<String, Contact>()
                if (current.rootKey in gained && next) {
                    for (site in old.sites) {
                        if (!site.natal || site.label == "日柱" || site.stem != e || site.gan !in current.hidden) continue
                        val hit = layer.stemRelations.singleOrNull { site.label in it.targetLabels } ?: continue
                        val clash = StructuredAnalysisEngine.branchesClash(site.zhi, current.zhi)
                        contacts[site.name] = when {
                            hit.directConflict -> if (clash) Contact.BOTH_CLASH else Contact.CLASH
                            "天干合" in hit.relation -> if (clash) Contact.JOIN_CLASH else Contact.JOIN
                            else -> continue
                        }
                    }
                }
                val exactContact = contacts.isNotEmpty()
                val kind = when {
                    a.isEmpty() || b.isEmpty() -> Kind.FIRST_ROOT
                    exactContact -> Kind.LINK
                    else -> Kind.ROOT
                }
                val links = contacts.entries.joinToString("、") { it.key + it.value.label }
                val basis = if (exactContact) "${current.name}与$links，同时${current.zhi}为${names}添根。$roots" else roots
                if (lost.isNotEmpty()) add(Change(e, kind, false, basis, conflict = gained.isNotEmpty()))
                if (gained.isNotEmpty()) add(Change(e, kind, true, basis, conflict = lost.isNotEmpty() || exactContact, contacts = contacts))
            }
            if (prior && next) {
                val p = parent(e)
                val enemy = attacker(e)
                if (start.tension(e) && end.tension(e) && start.through(e) != end.through(e)) {
                    val open = end.through(e)
                    val path = "${enemy}生${p}、${p}生$e"
                    add(Change(e, Kind.BRIDGE, open, "${enemy}克$e，${path}的通路" +
                        if (open) "本期接通" else "本期中断", p))
                } else {
                    if (start.source(e) != end.source(e)) {
                        val gain = end.source(e)
                        add(Change(e, Kind.LINK, gain, "${p}对${e}的生扶" + if (gain) "接通" else "中断", p))
                    }
                    if (start.tension(e) != end.tension(e)) {
                        val eased = !end.tension(e)
                        add(Change(e, Kind.LINK, eased, "${enemy}对${e}的制约" + if (eased) "减轻" else "出现",
                            enemy, !eased && end.through(e)))
                    }
                }
            }
            // A complete combination is evidence of convergence, never automatic conversion.
            for (formation in layer.structures.filter { it.resultElement == e }) {
                if (next && b.isNotEmpty()) add(Change(e, Kind.FORMATION, true, "${formation.relation}本期齐备，${names}有根"))
            }
        }
    }

    private data class Focus(val e: String, val facts: List<Change>, val rank: List<Int>)
    private fun compare(a: Focus, b: Focus): Int {
        for (i in a.rank.indices) if (a.rank[i] != b.rank[i]) return a.rank[i].compareTo(b.rank[i])
        return 0
    }

    private fun select(before: Frame, after: Frame, all: List<Change>): List<Focus> {
        val choices = all.groupBy { it.element }.map { (e, facts) ->
            val affected = all.filter { it.via == e }.map { it.element }.distinct()
            val natal = before.force.sites.filter { it.natal }
            val reaches = (affected + e).distinct().count { x -> natal.any {
                (it.stem == x && it.label != "日柱") || it.main == x
            } }
            val month = before.month
            val season = month.main == e || month.stem == e || facts.any {
                it.kind == Kind.REVEAL && after.force.sites.last().gan in month.hidden
            }
            val roleChanged = facts.any { it.kind == Kind.SWITCH } && before.visible(e)
            // Prioritise changes reaching actual natal recipients, then distinguish
            // a broken or restored route from ordinary reinforcement.
            val rank = listOf(
                (reaches > 0).compareTo(false),
                facts.any { it.kind == Kind.BRIDGE }.compareTo(false),
                roleChanged.compareTo(false),
                reaches, facts.maxOf { it.kind.ordinal },
                facts.any { Contact.BOTH_CLASH in it.contacts.values }.compareTo(false),
                season.compareTo(false), facts.map { it.kind }.distinct().size
            )
            Focus(e, facts, rank)
        }
        val best = choices.maxWithOrNull(::compare) ?: return emptyList()
        return choices.filter { compare(it, best) == 0 }.sortedBy { it.e }
    }

    private data class Judgment(val outlook: TopicOutlook, val event: String?, val key: String)

    private fun interpret(day: String, f: Focus, before: Frame, after: Frame, all: List<Change>): Judgment {
        val e = f.e
        val r = role(day, e)
        val focus = f.facts.maxBy { it.kind }
        val gain = focus.gain
        val relevant = if (gain) after else before
        val producer = parent(e)
        val opponent = attacker(e)
        val hasTension = relevant.tension(e)
        val counter = hasTension && relevant.force.active(attacker(opponent))
        val mediated = relevant.through(e)
        val peerOnly = r == Role.PEER && !before.visible(e) && !after.visible(e)
        val support = if (producer == day && !relevant.visible(day)) "自己的投入" else role(day, producer).objectName
        // Evaluate support of the affected function. A change of pressure on a
        // different recipient cannot reverse that recipient's own verdict.
        val downstream = all.filter { it.via == e && it.kind == Kind.LINK }
        val receiver = downstream.singleOrNull { generates[e] == it.element }
        val evidence = f.facts.filter { it.kind >= Kind.FIRST_ROOT }.ifEmpty { f.facts }
        val signs = evidence.map { it.gain }.distinct()
        val bound = f.facts.any { it.conflict }
        val switched = focus.kind == Kind.SWITCH
        val contacts = f.facts.flatMap { it.contacts.values }.toSet()
        val doubleClash = Contact.BOTH_CLASH in contacts
        val clash = Contact.CLASH in contacts
        val join = Contact.JOIN in contacts
        val contested = hasTension && (switched || bound || focus.via == opponent)
        val topic = when {
            peerOnly -> "个人安排"
            doubleClash -> r.topic + "的安排变动"
            clash -> r.topic + "的调整"
            r == Role.DUTY && contested -> "成果与考核要求"
            receiver != null -> r.topic + "对" + role(day, receiver.element).topic + "的影响"
            else -> r.topic
        }
        val fortune = when {
            peerOnly -> Fortune.UNCLEAR
            signs.size > 1 -> Fortune.MIXED
            focus.kind == Kind.BRIDGE -> if (gain) Fortune.FAVORABLE else Fortune.ADVERSE
            bound || focus.kind <= Kind.FORMATION -> Fortune.UNCLEAR
            switched && !before.visible(e) && receiver == null -> Fortune.UNCLEAR
            !before.usable(e) && !after.usable(e) -> Fortune.UNCLEAR
            gain && !after.usable(e) -> Fortune.UNCLEAR
            gain && hasTension && !mediated && !counter -> Fortune.UNCLEAR
            gain -> Fortune.FAVORABLE
            else -> Fortune.ADVERSE
        }
        val basis = when {
            focus.kind == Kind.BRIDGE -> if (gain) "原有制约有了缓冲" else "原有缓冲失去支撑"
            peerOnly -> "日主自身的根发生变化，不能据此推到他人"
            switched && !gain -> "原先能起作用的${r.nameCn}已受制或失去支撑"
            hasTension && mediated -> "${opponent}克$e，同时可经${producer}转生$e"
            hasTension && counter -> "${opponent}克$e，另有${attacker(opponent)}制${opponent}的可能"
            hasTension -> "${opponent}克$e，未见有根的${producer}通关"
            else -> focus.detail
        }
        val rootLoss = (before.force.rootKeys(e) - after.force.rootKeys(e)).isNotEmpty()
        val summary = when {
            peerOnly -> "自身支撑有变化，尚不能确定具体安排。"
            focus.kind == Kind.BRIDGE -> if (gain) "可以借助${support}来${r.action}。"
                else "原来可以借助的${support}减少，${r.action}更费力。"
            fortune == Fortune.MIXED -> "${r.action}的条件有增有减。"
            doubleClash -> "原定安排可能被打断，重点看是否需要重新安排时间。"
            Contact.JOIN_CLASH in contacts -> "原有约定仍有牵连，但具体安排可能调整。"
            clash -> "原有要求与现有条件有冲突，可能需要调整做法。"
            join && r != Role.DUTY -> "已有安排相互牵连，重点看${r.action}是否需要配合其他事项。"
            r == Role.DUTY && contested && !gain -> if (rootLoss)
                "原有支持减少，按要求完成任务更费力，重点看成果能否达标。"
                else "落实任务受到牵制，重点看成果能否达标。"
            r == Role.DUTY && contested -> "重点看提交的成果能否满足要求。" +
                if (counter || mediated) "仍有调整余地。" else ""
            fortune == Fortune.UNCLEAR && bound -> "有新的支持，也有牵制，${r.action}仍有变数。"
            fortune == Fortune.UNCLEAR && focus.kind == Kind.ROOT -> if (gain)
                "${r.action}多了一处支持，主要条件仍与此前相同。" else "${r.action}少了一处支持，其他条件仍在。"
            fortune == Fortune.UNCLEAR -> "本期关注${r.objectName}，顺逆尚未分明。"
            gain -> "${r.action}得到更多支持。"
            else -> "${r.action}遇到的阻力增加。"
        }
        val independent = receiver != null && all.any { change ->
            change.element == receiver.element && change.via == null && change.gain == gain &&
                change.kind in setOf(Kind.ROOT, Kind.REVEAL, Kind.FORMATION, Kind.FIRST_ROOT)
        }
        val event = if (receiver != null && independent && receiver.gain == gain && !bound &&
            fortune in setOf(Fortune.ADVERSE, Fortune.FAVORABLE)) {
            val task = role(day, receiver.element)
            if (gain) "借助${r.objectName}来${task.action}" else "因${r.objectName}减少，重新安排如何${task.action}"
        } else null
        val key = "flow101:$e:${focus.kind}:$gain:${receiver?.element}"
        return Judgment(TopicOutlook(topic, fortune, basis, summary), event, key)
    }

    fun read(chart: AnalysisSnapshot, scope: AnalysisScope, layers: List<StructuredLayer>, history: ReadingHistory,
             preserve: Boolean, previous: List<StructuredLayer>? = null): PlainReading {
        fun quiet(text: String, detail: String = "") = PlainReading(emptyList(), null,
            listOf(text, detail).filter { it.isNotEmpty() }.joinToString("\n"),
            outlooks = listOf(TopicOutlook("", Fortune.UNCLEAR, text, text)))
        val layer = layers.lastOrNull()?.takeIf { it.label == scope.label } ?: return quiet("缺少${scope.label}干支。")
        val natal = chart.natal.sortedBy { it.label }.map { Site(it.label, it.gan, it.zhi, it.hiddenGan, true) }
        fun sites(input: List<StructuredLayer>) = input.map { l -> Site(l.label, l.ganZhi.take(1), l.ganZhi.takeLast(1),
            l.latentThemes.map { it.take(1) }, false) }
        val periods = sites(layers)
        fun frame(sites: List<Site>) = Frame(ForceState(natal + sites, preserve))
        val day = ganElement.getValue(chart.dayMaster)
        val prior = periods.dropLast(1)
        val current = periods.last()
        val before = frame(prior)
        val after = frame(periods)
        val facts = changes(before, after, layer)
        val trail = buildList {
            val origin = frame(emptyList())
            val ready = elements.filter { origin.force.active(it) }.map { it + "（" + origin.carrier(it) + "）" }
            add("本命　月令${origin.month.zhi}，日主${chart.dayMaster}。有支撑且未受制的透干：${ready.names()}。")
            var previous = origin
            for (i in layers.indices) {
                val next = if (i == layers.lastIndex) after else frame(periods.take(i + 1))
                val delta = if (i == layers.lastIndex) facts else changes(previous, next, layers[i])
                val line = select(previous, next, delta).joinToString("、") {
                    val main = it.facts.maxBy { x -> x.kind }
                    it.e + "（" + role(day, it.e).nameCn + "）" + if (main.gain) "增强" else "减弱"
                }
                add(periods[i].name + "　" + line.ifEmpty { "无新增作用" })
                previous = next
            }
        }.joinToString("\n")
        if (facts.isEmpty()) return quiet("${current.name}未改变已有支撑和制约，暂不另断新事。", trail)
        val best = select(before, after, facts)
        val details = facts.sortedByDescending { it.kind }.map { it.detail }.distinct().joinToString("。", postfix = "。")
        val whyFirst = best.joinToString("\n") { f ->
            val change = f.facts.maxBy { it.kind }
            val main = when (change.kind) {
                Kind.BRIDGE -> "制约双方之间的通路改变"
                Kind.SWITCH -> "透干由${if (change.gain) "不可用转为可用" else "可用转为不可用"}"
                Kind.LINK -> "生扶或制约发生改变"
                Kind.FIRST_ROOT -> if (change.gain) "首次得根" else "原有的根全部受损"
                Kind.FORMATION -> "本期会合齐备"
                Kind.REVEAL -> "藏干本期透出"
                Kind.ROOT -> "原有根气增减"
            }
            "主看${f.e}（${role(day, f.e).nameCn}），$main。"
        }
        if (best.size > 2) return quiet("多处变化并列，分不出主事。", "$trail\n$details")
        val primary = best.flatMap { it.facts }.map { it.identity }.toSet()
        val dependencies = prior.filter { site ->
            val reduced = prior - site
            val reducedLayer = layer.copy(structures = StructuredAnalysisEngine.recomputeStructures(natal + reduced, current))
            val alternate = changes(frame(reduced), frame(reduced + current), reducedLayer)
            primary.any { key -> alternate.none { it.identity == key } }
        }
        val why = if (dependencies.isEmpty()) "" else "逐一移去${dependencies.map { it.name }.names()}，本期主要变化不能完整重现。"
        val results = best.map { interpret(day, it, before, after, facts) }
        // Compare like periods independently. Never stack two monthly pillars.
        val last = previous?.let { old ->
            val seq = sites(old)
            val entry = frame(seq.dropLast(1))
            val exit = frame(seq)
            val priorFacts = changes(entry, exit, old.last())
            select(entry, exit, priorFacts)
        }.orEmpty()
        val repeated = mutableSetOf<String>()
        val outlooks = results.mapIndexed { i, result ->
            val f = best[i]
            val old = last.singleOrNull { it.e == f.e }
            if (old == null) result.outlook else {
                val past = old.facts.maxBy { it.kind }
                val now = f.facts.maxBy { it.kind }
                val previousMonth = previous!!.last().ganZhi
                val lost = f.facts.any { it.kind == Kind.ROOT && !it.gain }
                val alreadyLost = old.facts.any { it.kind == Kind.ROOT && !it.gain }
                val prefix = when {
                    past.gain != now.gain -> "与上月${previousMonth}相比，作用方向反转。"
                    past.contacts.isNotEmpty() && now.contacts.isNotEmpty() && past.contacts != now.contacts ->
                        "上月${previousMonth}为${past.contacts.values.distinct().joinToString("、") { it.label }}，本月转为${now.contacts.values.distinct().joinToString("、") { it.label }}。"
                    past.identity == now.identity -> {
                        repeated += f.e
                        if (lost && !alreadyLost) "延续上月${previousMonth}的变化，本月又少了支撑。"
                        else "与上月${previousMonth}的主要作用相同，按延续看。"
                    }
                    else -> "与上月${previousMonth}同属一个方向，作用方式有变。"
                }
                val text = result.outlook.summary.removePrefix(if (lost && !alreadyLost && f.e in repeated) "原有支持减少，" else "")
                result.outlook.copy(summary = prefix + text)
            }
        }
        val lone = results.singleOrNull()?.takeIf { it.event != null && !history.repeatedMiss(it.key) && repeated.isEmpty() }
        val reason = (listOf(trail, whyFirst, why, details) + outlooks.map { it.note } +
            outlooks.map { it.summary.substringBefore("。") }.filter { "上月" in it })
            .filter { it.isNotBlank() }.distinct().joinToString("\n")
        return PlainReading(outlooks.map { it.topic }, lone?.event, reason, lone?.key, outlooks = outlooks)
    }
}
