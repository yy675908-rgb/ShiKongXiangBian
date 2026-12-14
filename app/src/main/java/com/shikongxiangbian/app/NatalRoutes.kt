package com.shikongxiangbian.app

import com.shikongxiangbian.app.StructuredAnalysisEngine.branchesClash
import com.shikongxiangbian.app.StructuredAnalysisEngine.controls
import com.shikongxiangbian.app.StructuredAnalysisEngine.generates

/** Compare only corroborated stems. Neither a hidden middle element nor the day
 * stem can silently turn a control relation into a three-stem path. */
internal class NatalRoutes(sites: List<Site>) {
    private val order = listOf("年柱", "月柱", "日柱", "时柱")
    private val chart = order.map { name -> sites.single { it.label == name } }
    private val states = listOf(ForceState(chart), ForceState(chart, true))
    private val month = chart[1]
    private fun rooted(site: Site, element: String) = states.all { site.label in it.rootKeys(element) }
    private val visible = chart.filter { s -> s != chart[2] && chart.any { rooted(it, s.stem) } &&
        states.all { it.active(s.stem) } }
    private fun position(s: Site) = order.indexOf(s.label)
    data class Route(val from: Site, val to: Site, val via: Site?, val seasonal: Boolean,
                     val adjacent: Boolean, val contested: Boolean, val localRoots: Int) {
        val detail get() = listOfNotNull(from, via, to).joinToString("、") { it.label + it.gan } +
            listOfNotNull(if (seasonal) "得月令主气" else null,
                if (via != null) "中间有通关线索" else if (adjacent) "相邻" else "隔位",
                if (contested) "所坐地支逢冲" else null, "${localRoots}端坐根").joinToString("，", "（", "）")
    }
    private val routes = visible.flatMap { a ->
        visible.mapNotNull { b ->
            if (generates[a.stem] != b.stem && controls[a.stem] != b.stem) return@mapNotNull null
            val range = minOf(position(a), position(b))..maxOf(position(a), position(b))
            val mid = visible.singleOrNull { s -> position(s) in range && generates[a.stem] == s.stem &&
                generates[s.stem] == b.stem && chart.none { branchesClash(it.zhi, s.zhi) } }
            val ends = listOf(a,b)
            Route(a, b, mid, ends.any { it.stem == month.main && rooted(month, it.stem) },
                range.last - range.first == 1, ends.any { s -> chart.any { branchesClash(it.zhi, s.zhi) } },
                ends.count { rooted(it, it.stem) })
        }
    }
    // Interpretive priority, never a probability. Keep exact ties.
    private val priority = compareBy<Route>({ it.via != null }, { it.seasonal },
        { it.adjacent }, { !it.contested }, { it.localRoots })
    fun between(a: String, b: String) = routes.filter {
        setOf(it.from.stem, it.to.stem) == setOf(a,b)
    }.maxWithOrNull(priority)
    fun <T> leaders(options: List<T>, route: (T) -> Route?): List<T> {
        val ranked = options.mapNotNull { item -> route(item)?.let { item to it } }
        val best = ranked.map { it.second }.maxWithOrNull(priority) ?: return emptyList()
        return ranked.filter { priority.compare(it.second, best) == 0 }.map { it.first }
    }
}
