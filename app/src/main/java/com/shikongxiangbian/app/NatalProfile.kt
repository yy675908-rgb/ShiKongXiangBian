package com.shikongxiangbian.app

import com.shikongxiangbian.app.StructuredAnalysisEngine.branchesClash
import com.shikongxiangbian.app.StructuredAnalysisEngine.branchesJoin
import com.shikongxiangbian.app.StructuredAnalysisEngine.ganElement
import com.shikongxiangbian.app.StructuredAnalysisEngine.stemsJoin

internal data class NatalItem(val group: String, val title: String, val reading: String, val evidence: String)
internal data class NatalProfile(val pillars: List<PillarView>, val items: List<NatalItem>)

/** Deliberately no target time, luck pillar, events or user ratings in this interface. */
internal object NatalInterpreter {
    private val order = listOf("年柱", "月柱", "日柱", "时柱")
    private enum class Role(val label: String, val gods: Set<String>) {
        SELF("比劫", setOf("比肩","劫财")), OUTPUT("食伤", setOf("食神","伤官")),
        MONEY("财", setOf("正财","偏财")), DUTY("官杀", setOf("正官","七杀")),
        STUDY("印", setOf("正印","偏印"))
    }
    private fun role(god: String) = Role.entries.single { god in it.gods }
    private fun Site.mainGod(day: String) = GanZhiEngine.tenGod(day, hidden.first())
    private fun List<String>.names() = distinct().joinToString("、").ifBlank { "无" }

    internal fun lu(gan: String) = when (gan) {
        "甲" -> "寅"
        "乙" -> "卯"
        "丙","戊" -> "巳"
        "丁","己" -> "午"
        "庚" -> "申"
        "辛" -> "酉"
        "壬" -> "亥"
        "癸" -> "子"
        else -> error("天干无效")
    }

    internal fun blossom(branch: String): String = when (branch) {
        "寅","午","戌" -> "卯"
        "巳","酉","丑" -> "午"
        "申","子","辰" -> "酉"
        "亥","卯","未" -> "子"
        else -> error("地支无效")
    }

    fun assess(pillars: List<PillarView>, gender: Int): NatalProfile {
        val ordered = order.map { name -> pillars.single { it.label == name } }
        val sites = ordered.map { Site(it.label, it.gan, it.zhi, it.hiddenGan, true) }
        val (year, month, day, hour) = sites
        val early = listOf(year, month)
        val stems = sites - day
        val states = listOf(ForceState(sites), ForceState(sites, true))
        fun god(g: String) = GanZhiEngine.tenGod(day.gan, g)
        fun roots(e: String) = sites.filter { s -> states.all { s.label in it.rootKeys(e) } }
        fun stable(s: Site) = s != day && roots(s.stem).isNotEmpty() && states.all { it.active(s.stem) }
        fun anchors(r: Role) = stems.filter { role(god(it.gan)) == r && stable(it) }
        fun ready(r: Role) = anchors(r).isNotEmpty()
        fun hasMain(s: Site, r: Role) = role(s.mainGod(day.gan)) == r && s in roots(s.main)
        fun local(s: Site, r: Role) = s in anchors(r) || hasMain(s, r)
        fun evidence(vararg roles: Role): String = roles.joinToString("。") { r ->
            val shown = stems.filter { role(god(it.gan)) == r }.map {
                it.label + it.gan + god(it.gan) + if (stable(it)) "有根可用" else "未稳定起用"
            }
            val hidden = sites.flatMap { s -> s.hidden.filter { role(god(it)) == r }.map {
                s.label + s.zhi + "藏" + it + if (s in roots(ganElement.getValue(it))) "" else "（根有争议或受损）"
            } }
            "${r.label}：${(shown + hidden).names()}"
        }
        fun relations(s: Site) = (sites - s).mapNotNull {
            when {
                branchesClash(s.zhi, it.zhi) -> "${s.label}${s.zhi}冲${it.label}${it.zhi}"
                branchesJoin(s.zhi, it.zhi) -> "${s.label}${s.zhi}合${it.label}${it.zhi}"
                else -> null
            }
        }.joinToString("、").ifBlank { "${s.label}未见六合或六冲" }
        val money = ready(Role.MONEY)
        val output = ready(Role.OUTPUT)
        val duty = ready(Role.DUTY)
        val study = ready(Role.STUDY)
        val peer = ready(Role.SELF)
        val support = roots(day.stem)
        val list = mutableListOf<NatalItem>()
        fun add(group: String, title: String, reading: String, why: String) {
            list += NatalItem(group, title, reading, why)
        }

        val structure = "格局与气势"
        val revealed = month.hidden.filter { g -> stems.any { it.gan == g && stable(it) } &&
            month in roots(ganElement.getValue(g)) }
        val main = month.mainGod(day.gan)
        val mixed = month.zhi in listOf("辰","戌","丑","未")
        val groups = StructuredAnalysisEngine.recomputeStructures(sites - month, month)
            .filter { it.resultElement != null }.map { it.relation }
        val nonPeers = revealed.map(::god).filter { role(it) != Role.SELF }
        val form = when {
            lu(day.gan) == month.zhi -> "月支正逢日主禄位，按建禄取格，再看财官食伤的配合。"
            mixed -> "${month.zhi}月按杂气看，主气为${main}。" + when {
                groups.isNotEmpty() -> "月支参与${groups.names()}，结合透干看，暂不以会合直接定格。"
                nonPeers.isEmpty() -> "除比劫外未见藏干稳定透出，暂不定格。"
                nonPeers.size == 1 -> "先取${nonPeers.single()}为格局线索。"
                else -> "${nonPeers.names()}并透，保留两种取法。"
            }
            main == "劫财" -> "月令劫财，先看比劫如何得到疏导或约束。"
            month.hidden.first() in revealed -> "月令主气${main}透出，先按${main}格看。"
            nonPeers.size == 1 -> "月令主气为${main}，另有${nonPeers.single()}透出，先看两者配合。"
            nonPeers.size > 1 -> "月令多气并透，保留${nonPeers.names()}两种取法。"
            else -> "月令以${main}为主气，藏干未稳定透出，暂不定格。"
        }
        add(structure, "格局", form, "日主${day.gan}，禄在${lu(day.gan)}，月令${month.zhi}。藏干依次为${month.hidden.map { it + god(it) }.names()}。除日干外，透出且有根可用：${revealed.names()}。月支新凑齐的三合三会：${groups.names()}。")
        val pathways = listOfNotNull("官印相生".takeIf { duty && study }, "食伤生财".takeIf { output && money },
            "财生官杀".takeIf { money && duty }, "印制食伤".takeIf { study && output },
            "食伤制官杀".takeIf { output && duty }, "财制印".takeIf { money && study },
            "官杀制比劫".takeIf { duty && peer })
        add(structure, "全局生克", if (pathways.isEmpty()) "透干之间缺少稳定的生克组合，先看月令与日主的根。"
            else "可见${pathways.names()}。", "透干取两种藏水算法均有根且未被制住者。"+evidence(*Role.entries.toTypedArray()))
        val fortune = when {
            output && money && duty -> "成果能换取资源，资源又带来责任。能否承接新增任务是关键。"
            duty && study && output -> "既有制度和专业支持，又有表达与规范的冲突。关键在于能否把想法转成合规成果。"
            duty && study -> "较容易借助规范和专业积累取得进展。若印的支撑减弱，外部要求更容易形成压力。"
            output && money -> "较容易靠技能和产出拓展收入。若交付受阻，收入也容易受影响。"
            peer && money -> "机会与资源分配相连，合作中的分配方式尤其重要。"
            support.isEmpty() -> "日主缺少稳定根气，先看生扶能否持续，整体顺逆未定。"
            else -> "可见自身支撑，尚不足以判断整体顺逆。"
        }
        add(structure, "运势底色", fortune, "日主${day.gan}的根：${support.map { it.label + it.zhi }.names()}。透干组合：${pathways.names()}。此处只看原局。")

        val tension = when {
            duty && peer && study -> "既重视自己的判断，也在意外部标准。意见冲突时，倾向先找依据再决定是否接受。"
            duty && output -> "容易对不合理的要求提出异议，表达方式与规则之间需要协调。"
            study && output -> "会在深入理解与尽快表达之间反复权衡。"
            study && money -> "做决定时容易在继续积累知识与眼前回报之间权衡。"
            duty && study -> "倾向先弄清标准和依据，再承担责任。"
            output && money -> "比较在意想法能否落实，以及投入能否带来回报。"
            peer && money -> "既重自主，也关心合作中的资源与分工是否公平。"
            peer && support.isNotEmpty() -> "做事倾向自己掌握节奏，同辈意见未必能直接改变决定。"
            else -> "没有足够的交叉依据判断惯常的做事方式。"
        }
        add(structure, "性情与做事方式", tension, "日主根气落点：${support.map { it.label + it.zhi }.names()}。有根可用的透干：${stems.filter(::stable).map { it.name + god(it.gan) }.names()}。")

        val family = "家庭与起点"
        val assets = early.filter { local(it, Role.MONEY) }
        val mentors = early.filter { local(it, Role.STUDY) }
        val rules = early.filter { local(it, Role.DUTY) }
        val earlyInfo = early.joinToString("。") { "${it.name}，天干${god(it.gan)}，支中主气${it.mainGod(day.gan)}" }
        add(family, "家境与物质支持", when {
            assets.size == 2 -> "年、月两处都有财的支撑，倾向于早年能动用家庭资源。"
            assets.isNotEmpty() && mentors.isNotEmpty() -> "早年支持兼有物质投入与教育投入。"
            assets.isNotEmpty() -> "家庭物质支持有线索，能否长期持续未定。"
            mentors.isNotEmpty() -> "教育或长辈指导的线索更明显，家庭财富水平未定。"
            else -> "年月缺少明确的物质支持线索，家境高低未定。"
        }, earlyInfo + "。只取年月有根可用的财、印透干及有效主气。"+evidence(Role.MONEY, Role.STUDY))
        add(family, "早年起点", when {
            mentors.isNotEmpty() && rules.isNotEmpty() -> "较可能从长辈指导、正规教育和明确的培养要求中获得起步机会。"
            mentors.isNotEmpty() -> "起步较依赖长辈带领、知识或学习机会。"
            rules.isNotEmpty() -> "早年更容易先接触明确的规矩、责任与考核要求。"
            assets.isNotEmpty() -> "起步条件较偏向可实际调配的物质资源。"
            else -> "早年能借助哪种资源暂不清楚。"
        }, earlyInfo + "。年月印星落点：${mentors.map { it.name }.names()}。官杀落点：${rules.map { it.name }.names()}。")
        add(family, "家庭相处", when {
            branchesClash(year.zhi, month.zhi) -> "长辈之间的安排可能不一致，家庭事务需要反复协调。"
            branchesJoin(year.zhi, month.zhi) -> "两代人的安排容易相互牵动，个人选择可能较多考虑家庭意见。"
            local(month, Role.STUDY) && local(month, Role.SELF) -> "家里可能既提供指导，又重视个人主见，分歧容易落在谁来做决定。"
            local(month, Role.DUTY) -> "家庭互动较重规矩与分工。"
            local(month, Role.STUDY) -> "家人表达关心的方式偏向给建议、提供照顾。"
            else -> "代际关系的亲疏和主导方式未定。"
        }, earlyInfo + "。" + relations(month))

        val kin = early.filter { local(it, Role.SELF) }
        val peerClash = kin.any { branchesClash(it.zhi, day.zhi) }
        val peerJoin = kin.any { branchesJoin(it.zhi, day.zhi) }
        add(family, "手足与同辈", when {
            kin.isEmpty() -> "年月没有明确的比劫落点，同辈在早年生活中的作用未定。"
            peerClash && peerJoin -> "与同辈既有牵连又有分歧，合作与竞争可能同时出现。"
            peerClash -> "同辈的安排与个人节奏容易发生冲突。"
            peerJoin -> "个人安排与同辈联系紧密，容易共同决定一些事务。"
            assets.isNotEmpty() -> "同辈互动较容易涉及资源共享与分配。"
            else -> "同辈在早年环境中较突出，是否能借力仍要看具体关系。"
        }, "年月比劫落点：${kin.map { it.name }.names()}。"+relations(day)+"。"+evidence(Role.SELF))

        val path = "学业与事业"
        add(path, "学业", when {
            study && output -> "学习与表达相连，适合通过复述、写作或实践检验理解。"
            study && duty -> "更适合有课程、导师和阶段考核的学习方式。"
            study -> "较偏向先系统吸收知识，再独立应用。"
            output -> "更容易在动手解决问题和输出成果时掌握知识。"
            else -> "学习路径未定，无法据此判断学历。"
        }, evidence(Role.STUDY, Role.OUTPUT, Role.DUTY))
        val work = WorkPathEngine.assess(ordered, emptyList())
        add(path, "职业倾向", work.natal, work.evidence)
        add(path, "事业发展", when {
            duty && study && money -> "专业资格、组织责任与资源管理相连，发展方向偏向专业管理。"
            duty && study -> "较适合凭专业积累承担更明确的职责，资格与评价标准影响发展。"
            money && output -> "较适合以可交付的技能或产品扩大业务。"
            duty && output -> "成果要接受明确标准的检验，技术执行与质量把关较突出。"
            duty -> "较看重明确的职责边界和考核方式。"
            peer && output -> "较适合与人分工完成项目。"
            else -> "独立经营和组织内发展的倾向暂难区分。"
        }, evidence(Role.DUTY, Role.STUDY, Role.OUTPUT, Role.MONEY, Role.SELF))
        val moneyStars = anchors(Role.MONEY).map { god(it.gan) }.toSet()
        add(path, "个人经济", when {
            money && output -> "收入较容易与个人技能、交付量和兑现能力相连。"
            money && duty -> "收入与岗位职责、资源调配的联系较强。"
            moneyStars == setOf("正财") -> "财星以正财为主，收入模式偏向持续、约定明确的报酬。"
            moneyStars == setOf("偏财") -> "财星以偏财为主，收入模式偏向项目或机会带来的回报。"
            money -> "正偏财并见，可能兼有连续收入与项目收入。"
            sites.any { it.hidden.any { g -> role(god(g)) == Role.MONEY } } -> "财见于藏干，未形成稳定透干，收入来源与积累能力未定。"
            else -> "缺少明确的收入来源线索。"
        }, evidence(Role.MONEY, Role.OUTPUT, Role.DUTY))

        val ties = "感情与子女"
        val flowers = listOf(year, day).map { source ->
            val target = blossom(source.zhi)
            val hits = (sites - source).filter { it.zhi == target }
            "${source.label}${source.zhi}查$target，落点：${hits.map { it.label + it.zhi }.names()}" to hits
        }
        val hits = flowers.flatMap { it.second }.distinct()
        add(ties, "桃花", if (hits.isEmpty()) "按年支、日支简法未见咸池，不据此判断吸引力强弱。"
            else "咸池落在${hits.map { it.label }.names()}。只作人际吸引线索，不推感情次数。", flowers.joinToString("。") { it.first })
        val partner = if (gender == 0) Role.DUTY else Role.MONEY
        val palace = role(day.mainGod(day.gan))
        val linked = stems.filter { stemsJoin(it.gan, day.gan) && it in anchors(partner) }
        add(ties, "爱情与择偶", when {
            linked.isNotEmpty() -> "伴侣星透出且与日干相合，容易把重要关系纳入个人决定。"
            palace == partner && hasMain(day, partner) -> "伴侣星落在日支主气，较在意伴侣在日常生活中的实际参与。"
            ready(partner) -> "伴侣星在外柱有支撑，关系中的期待和对方承担的角色较明确。"
            else -> "伴侣星缺少稳定透出，择偶偏好未定。"
        }, "传统取${partner.label}为伴侣星。与日干相合的有效伴侣星：${linked.map { it.name }.names()}。"+evidence(partner))
        val clash = (sites-day).any { branchesClash(day.zhi,it.zhi) }
        val joined = (sites-day).any { branchesJoin(day.zhi,it.zhi) }
        add(ties, "伴侣相处", when {
            clash && joined -> "共同生活中既有牵连也有调整，需协调彼此与外部安排。"
            clash -> "日常安排容易受到其他家庭或工作事务牵动。"
            joined -> "两个人的生活安排与其他关系联系较紧。"
            palace == Role.SELF -> "重视平等与自主，容易在共同决定时坚持自己的方案。"
            palace == Role.STUDY -> "较重视理解、照顾和情绪支持。"
            palace == Role.MONEY -> "重视共同开支与日常生活的实际安排。"
            palace == Role.DUTY -> "重视承诺、责任和彼此的分工。"
            else -> "较看重表达感受与共同兴趣。"
        }, "日支${day.zhi}主气为${day.mainGod(day.gan)}。"+relations(day))
        val child = if (gender == 0) Role.OUTPUT else Role.DUTY
        add(ties, "子女与养育", when {
            local(hour, child) && branchesClash(day.zhi, hour.zhi) -> "子女宫与日支相冲，养育事务可能需要调整个人生活安排。"
            local(hour, child) -> "子女星在时柱有直接落点，倾向亲自参与养育。"
            local(hour, Role.DUTY) -> "养育取向偏向建立规则与责任感。"
            local(hour, Role.STUDY) -> "养育取向偏向指导学习和提供照顾。"
            else -> "时柱与子女星的联系较弱，养育方式未定。"
        }, "时柱${hour.gan}${hour.zhi}，主气${hour.mainGod(day.gan)}。传统取${child.label}为子女星。"+relations(hour)+"。"+evidence(child))
        return NatalProfile(ordered, list)
    }
}
