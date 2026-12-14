package com.shikongxiangbian.app

import com.shikongxiangbian.app.StructuredAnalysisEngine.controls
import com.shikongxiangbian.app.StructuredAnalysisEngine.ganElement
import com.shikongxiangbian.app.StructuredAnalysisEngine.generates
import com.shikongxiangbian.app.StructuredAnalysisEngine.zhiElement

internal enum class Shift { NEW, EMERGES, ROOT_CONTACT, SWITCH }
internal data class Transition(val gan: String, val reason: String, val kind: Shift, val bound: Boolean = false, val grows: Boolean = true)

internal enum class ChangeSize { CONTINUING, CONTACT, SUPPORT, DEPENDENCY }

internal data class ElementChange(val element: String, val grows: Boolean, val size: ChangeSize, val reason: String, val atPillar: Boolean)
internal data class PathChange(
    val size: ChangeSize, val changes: List<ElementChange>, val basis: String, val sourceActive: Boolean
)

private data class Site(val label: String, val gan: String, val zhi: String, val roots: List<String>, val natal: Boolean) {
    val stem = ganElement.getValue(gan)
    val main = zhiElement.getValue(zhi)
    val name get() = label + gan + zhi
    // Identical dynamic branches reinforce the same root. Two different natal pillars are distinct roots.
    val rootKey get() = if (natal) label else "运支$zhi"
}

private data class Backing(val season: Boolean, val mainRoot: Boolean, val rootCount: Int, val supplied: Boolean) {
    val anchored get() = rootCount > 0 || season || supplied

    // Resolve control only when there is an advantage and no contrary line of evidence.
    fun outweighs(other: Backing): Boolean {
        val comparisons = listOf(season.compareTo(other.season), mainRoot.compareTo(other.mainRoot),
            rootCount.compareTo(other.rootCount), supplied.compareTo(other.supplied))
        return anchored && comparisons.all { it >= 0 } && comparisons.any { it > 0 }
    }
}

private class ForceState(val sites: List<Site>, val keepWaterInClashingEarth: Boolean = false) {
    private val month = sites.single { it.label == "月柱" }.main
    private val elements = generates.keys
    private val raw = elements.associateWith { e -> sites.filter { e in it.roots } }

    private fun backing(element: String, roots: Map<String, List<Site>>): Backing {
        val own = roots.getValue(element)
        val parent = generates.entries.first { it.value == element }.key
        val supplied = sites.any { it.stem == parent } && roots.getValue(parent).isNotEmpty()
        return Backing(month == element || generates[month] == element, own.any { it.main == element },
            own.distinctBy { it.rootKey }.size, supplied)
    }

    private val originalPower = elements.associateWith { backing(it, raw) }
    // A branch clash alone moves a pillar. Only mark an individual hidden element's root
    // as impaired when the opponent actually controls it and can prevail here.
    private val roots = raw.mapValues { (element, positions) -> positions.filterNot { target ->
        sites.any { opponent ->
            StructuredAnalysisEngine.branchesClash(target.zhi, opponent.zhi) &&
                !(keepWaterInClashingEarth && target.main == "土" && opponent.main == "土" && element == "水") &&
                controls[opponent.main] == element && originalPower.getValue(opponent.main).outweighs(originalPower.getValue(element))
        }
    } }
    private val power = elements.associateWith { backing(it, roots) }
    private val stems = sites.map { it.stem }.toSet()

    // Strict dominance above cannot form a cycle. A restrained stem cannot in turn restrain a third.
    private fun controllerOf(element: String): String? {
        val opponent = controls.entries.first { it.value == element }.key
        return opponent.takeIf {
            it in stems && power.getValue(it).outweighs(power.getValue(element)) && controllerOf(it) == null
        }
    }

    val controllers = elements.associateWith(::controllerOf)
    fun active(e: String) = e in stems && anchored(e) && controllers[e] == null
    fun anchored(e: String): Boolean {
        val own = power.getValue(e)
        if (own.rootCount > 0 || own.season) return true
        val provider = generates.entries.first { it.value == e }.key
        return own.supplied && controllers[provider] == null
    }
    fun rootKeys(e: String) = roots.getValue(e).map { it.rootKey }.toSet()
    fun rootNames(e: String) = roots.getValue(e).distinctBy { it.rootKey }.map { it.label + it.zhi }.sorted()
    fun stemNames(e: String) = sites.filter { it.stem == e }.map { it.label + it.gan }.sorted()

    fun dayBalance(day: String): NatalSupport {
        fun helps(e: String) = e == day || generates[e] == day
        val origin = sites.filter { it.natal }
        val natalElements = origin.filter { it.label != "日柱" }.map { it.stem } + origin.flatMap { it.roots }
        val oneSided = natalElements.all(::helps) || natalElements.none(::helps)
        val outside = roots.getValue(day).filter { it.label != "月柱" }.distinctBy { it.rootKey }
        val strongRoot = outside.size >= 2 || outside.any { it.main == day }
        val mainSupport = sites.filter { it.label != "月柱" && helps(it.main) && it in roots.getValue(it.main) }.distinctBy { it.rootKey }
        val helpers = sites.filter { it.label != "日柱" && helps(it.stem) && active(it.stem) }
            .distinctBy { if (it.natal) it.label else it.gan + it.zhi }
        val rootedHelper = helpers.any { rootKeys(it.stem).isNotEmpty() }
        val strength = when {
            oneSided -> null
            helps(month) && (strongRoot || helpers.size >= 2) -> true
            !helps(month) && outside.size >= 2 && (helpers.size >= 2 || mainSupport.size >= 2 && rootedHelper) -> true
            !helps(month) && (!strongRoot && helpers.size <= 1 || helpers.isEmpty()) -> false
            else -> null
        }
        val verdict = when {
            oneSided -> "全盘明显偏向一边，普通扶抑法不适用"
            strength == true -> "日主偏强"
            strength == false -> "日主偏弱"
            else -> "日主强弱分不清"
        }
        return NatalSupport(strength, "月令属$month。月柱以外能用的同五行根：${outside.map { it.label + it.zhi }.sorted().joinToString("、").ifEmpty { "无" }}。" +
            "能够生扶的天干：${helpers.map { it.label + it.gan }.sorted().joinToString("、").ifEmpty { "无" }}。$verdict。")
    }
}

/** Re-evaluate the same chart with, and without, the selected time layer. */
internal class ChartDynamics private constructor(
    private val natal: ForceState, private val before: ForceState, private val after: ForceState, private val current: Site
) {
    private val period = current.name
    private fun names(values: List<String>) = values.joinToString("、").ifEmpty { "无" }

    fun balanceAtEntry(day: String): NatalSupport {
        val original = natal.dayBalance(day)
        if (natal === before) return original
        val entering = before.dayBalance(day)
        val reason = if (original.reason == entering.reason) "本命及进入本期前：${original.reason}"
            else "本命：${original.reason}\n进入本期前：${entering.reason}"
        return entering.copy(reason = reason)
    }

    // A root of the same element is not necessarily the very stem that has emerged.
    // Keep exact stems for 透干 and use the surviving root set for viability.
    fun transitions(chart: AnalysisSnapshot, layer: StructuredLayer): List<Transition> = buildList {
        val month = chart.natal.single { it.label == "月柱" }
        val stem = current.stem
        val first = before.sites.none { it.gan == current.gan }
        val rooted = after.rootKeys(stem)
        val monthRoot = month.label in rooted
        if (first && after.active(stem)) {
            if (current.gan in month.hiddenGan && monthRoot) {
                add(Transition(current.gan, "月令${month.zhi}藏${current.gan}，到${period}才透出${layer.tenGod}，月支的根仍在", Shift.EMERGES))
            } else if (before.sites.none { it.stem == stem || stem in it.roots } && current.rootKey in rooted) {
                add(Transition(current.gan, "此前干支没有$stem，${period}带来${layer.tenGod}，在${current.zhi}有根", Shift.NEW))
            }
        }
        for (p in chart.natal.filter { it.label != "日柱" }.sortedBy { it.label }) {
            val e = ganElement.getValue(p.gan)
            val from = before.active(e)
            val to = after.active(e)
            val here = p.label + p.ganZhi
            val contact = layer.stemRelations.single { p.label in it.targetLabels }
            val freshRoot = current.rootKey !in before.rootKeys(e) && current.rootKey in after.rootKeys(e)
            val exact = layer.latentThemes.any { it.startsWith(p.gan) }
            if (to && freshRoot && exact && ("天干合" in contact.relation || contact.directConflict)) {
                val kind = if (contact.directConflict) "相冲" else "相合"
                add(Transition(p.gan, "${period}与${here}的天干$kind，同时${current.zhi}藏${p.gan}，使${p.tenGod}多了一处根",
                    Shift.ROOT_CONTACT, "天干合" in contact.relation))
            } else if (from != to) {
                val detail = assess(p, setOf(e), stem, false, false).changes
                    .firstOrNull { it.size == ChangeSize.DEPENDENCY && it.atPillar } ?: continue
                add(Transition(p.gan, "${here}的${p.tenGod}发生变化，${detail.reason}", Shift.SWITCH, grows = to))
            }
        }
    }

    fun activeStems() = after.sites.filter { it.label != "日柱" && after.active(it.stem) }
        .sortedBy { it.label }.map { it.gan to (it.label + it.gan) }

    fun activeBefore(element: String) = before.active(element)

    fun changedCarrierElement(label: String, plane: String): String? {
        val carrier = before.sites.singleOrNull { it.label == label } ?: return null
        return when (plane) {
            "天干" -> carrier.stem.takeIf { before.active(it) != after.active(it) }
            "地支" -> carrier.main.takeIf {
                (carrier.rootKey in before.rootKeys(it)) != (carrier.rootKey in after.rootKeys(it))
            }
            else -> null
        }
    }

    private val withoutPrior = mutableMapOf<String, ChartDynamics>()
    fun dependsOnPrior(label: String, pillar: PillarView, element: String, change: PathChange): Boolean {
        val alternate = withoutPrior.getOrPut(label) {
            val earlier = before.sites.filter { it.label != label }
            ChartDynamics(natal, ForceState(earlier, before.keepWaterInClashingEarth),
                ForceState(earlier + current, before.keepWaterInClashingEarth), current)
        }
        val alone = alternate.assess(pillar, setOf(element), current.stem, false, false)
        val same = alone.changes.map { it.grows to it.size }.toSet()
        return change.changes.any { it.size == ChangeSize.DEPENDENCY && (it.grows to it.size) !in same }
    }

    fun sourceAvailable(element: String): Boolean =
        if (element == current.stem) after.active(element) else after.anchored(element)

    fun assess(pillar: PillarView, elements: Set<String>, source: String, repeat: Boolean, direct: Boolean): PathChange {
        val local = natal.sites.single { it.label == pillar.label }
        val tied = elements.filter { it in local.roots || it == local.stem && local.label != "日柱" }.sorted()
        val changes = mutableListOf<ElementChange>()
        for (element in tied) {
            val was = before.rootKeys(element)
            val now = after.rootKeys(element)
            val lostHere = local.label in was && local.label !in now
            val regainedHere = local.label !in was && local.label in now
            val isStem = local.stem == element && local.label != "日柱"
            val rootChanged = was != now && (lostHere || regainedHere || isStem || local.main == element)
            if (rootChanged) {
                val grows = when {
                    now.isEmpty() -> false
                    was.isEmpty() -> true
                    lostHere -> false
                    regainedHere -> true
                    else -> now.size > was.size
                }
                if (lostHere || regainedHere || was.size != now.size) {
                    val size = if (was.isEmpty() || now.isEmpty()) ChangeSize.DEPENDENCY else ChangeSize.SUPPORT
                    val what = if (grows) "多了支撑" else "支撑减少"
                    val original = natal.rootNames(element)
                    val birth = if (original.isEmpty()) "原局${element}没有根" else "原局${element}的根在${names(original)}"
                    val beforeText = if (original == before.rootNames(element)) "" else "。进入本期前的根：${names(before.rootNames(element))}"
                    val remaining = if (now.isEmpty()) (if (was.size == 1) "唯一的根受损" else "原有的根都受损") else "能用的根在${names(after.rootNames(element))}"
                    val reason = "$birth$beforeText。加入${period}后，$remaining，$what"
                    changes += ElementChange(element, grows, size, reason, lostHere || regainedHere)
                }
            }

            val from = before.active(element)
            val to = after.active(element)
            if (from != to && (isStem || local.label in was || local.label in now)) {
                val blocker = if (to) before.controllers[element] else after.controllers[element]
                val controller = blocker?.let { (if (to) before else after).stemNames(it) }.orEmpty()
                val reason = if (to) {
                    if (controller.isNotEmpty()) "${period}加入后，${names(controller)}对${element}的制约减弱"
                    else if (before.stemNames(element).isNotEmpty()) "${period}加入后，原先已透的${element}得到支撑"
                    else "${period}加入后，${element}在天干透出并得到支撑"
                } else {
                    if (controller.isNotEmpty()) "${period}加入后，${names(controller)}制住原先能起作用的${element}"
                    else "${period}加入后，原先能起作用的${element}失去支撑"
                }
                changes += ElementChange(element, to, if (from || isStem) ChangeSize.DEPENDENCY else ChangeSize.SUPPORT, reason, isStem)
            }

            // Follow an actual source of a natal stem. Interpret the change at its recipient.
            if (isStem && (from || to) && before.rootKeys(element).isEmpty()) {
                val provider = generates.entries.first { it.value == element }.key
                val fedBefore = before.active(provider)
                val fedAfter = after.active(provider)
                if (fedBefore != fedAfter) {
                    val support = if (fedAfter) "得到" else "失去"
                    changes += ElementChange(element, fedAfter, if (from != to) ChangeSize.DEPENDENCY else ChangeSize.SUPPORT,
                        "${local.label}${local.gan}原先没有自己的根。加入${period}后，${support}${provider}的生扶", true)
                }
            }
        }
        val available = sourceAvailable(source)
        val limited = if (!available && source == current.stem) {
            val blocker = after.controllers[source]
            if (blocker != null) "本期天干${current.gan}受${names(after.stemNames(blocker))}制约"
            else "本期天干${current.gan}缺少根和生扶"
        } else ""
        val localRoot = local.main
        val targetBacking = if (direct && source != localRoot && localRoot in tied && local.label in before.rootKeys(localRoot) &&
            local.label in after.rootKeys(localRoot)) {
            val others = after.rootNames(localRoot).filterNot { it == local.label + local.zhi }
            if (others.isEmpty()) "${local.label}${local.zhi}仍是${localRoot}唯一的根"
            else "${local.label}${local.zhi}受作用后，${localRoot}仍有${names(others)}支撑"
        } else ""
        val highest = changes.maxOfOrNull { it.size }
        val size = highest ?: if (repeat || !direct) ChangeSize.CONTINUING else ChangeSize.CONTACT
        val basis = listOfNotNull(limited.ifEmpty { null }, targetBacking.ifEmpty { null },
            "较早时段已经作用于同一处，本期仍在延续".takeIf { repeat && highest == null }).joinToString("。")
        return PathChange(size, changes.distinct(), basis, available)
    }

    companion object {
        private fun originalSites(chart: AnalysisSnapshot) = chart.natal.map { p ->
            Site(p.label, p.gan, p.zhi, p.hiddenGan.map(ganElement::getValue).distinct(), true)
        }

        fun natalBalance(chart: AnalysisSnapshot) = ForceState(originalSites(chart)).dayBalance(ganElement.getValue(chart.dayMaster))

        fun compare(chart: AnalysisSnapshot, layers: List<StructuredLayer>, keepWaterInClashingEarth: Boolean = false): ChartDynamics {
            val original = originalSites(chart)
            val periods = layers.map { layer ->
                Site(layer.label, layer.ganZhi.first().toString(), layer.ganZhi.last().toString(),
                    layer.latentThemes.map { ganElement.getValue(it.first().toString()) }.distinct(), false)
            }
            val natal = ForceState(original, keepWaterInClashingEarth)
            val previous = if (periods.size == 1) natal else ForceState(original + periods.dropLast(1), keepWaterInClashingEarth)
            return ChartDynamics(natal, previous, ForceState(original + periods, keepWaterInClashingEarth), periods.last())
        }
    }
}
