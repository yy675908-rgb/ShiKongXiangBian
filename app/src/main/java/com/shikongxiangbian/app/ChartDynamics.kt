package com.shikongxiangbian.app

import com.shikongxiangbian.app.StructuredAnalysisEngine.controls
import com.shikongxiangbian.app.StructuredAnalysisEngine.ganElement
import com.shikongxiangbian.app.StructuredAnalysisEngine.generates
import com.shikongxiangbian.app.StructuredAnalysisEngine.zhiElement

internal data class Site(val label: String, val gan: String, val zhi: String, val hidden: List<String>, val natal: Boolean) {
    val roots = hidden.map(ganElement::getValue).distinct()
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

internal class ForceState(val sites: List<Site>, val keepWaterInClashingEarth: Boolean = false) {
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
}
