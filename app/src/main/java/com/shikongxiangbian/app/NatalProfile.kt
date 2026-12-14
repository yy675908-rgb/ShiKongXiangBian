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
        val routes = NatalRoutes(sites)
        val elements = Role.entries.zip(generateSequence(day.stem) {
            StructuredAnalysisEngine.generates.getValue(it)
        }.take(5).toList()).toMap()
        fun route(a: Role, b: Role) = routes.between(elements.getValue(a), elements.getValue(b))
        val choices = Role.entries.flatMap { a ->
            Role.entries.filter { it.ordinal > a.ordinal }.mapNotNull { b -> route(a,b) }
        }
        fun label(r: NatalRoutes.Route): String {
            fun name(s: Site) = role(god(s.gan)).label
            val middle = r.via
            if (middle != null) return name(r.from) + "生" + name(middle) + "再生" + name(r.to)
            val action = if (StructuredAnalysisEngine.generates[r.from.stem] == r.to.stem) "生" else "制"
            return name(r.from) + action + name(r.to)
        }
        val leaders = routes.leaders(choices) { it }
        val lead = leaders.singleOrNull()
        val pathways = leaders.map(::label)
        val reasoning = choices.joinToString("。") {
            (if (it in leaders) "优先看" else "次看") + label(it) + "，" + it.detail
        }
        val outline = when {
            leaders.isEmpty() -> "稳定透干不足以组成主线，保留月令与藏干线索。"
            lead == null -> "${pathways.names()}并列，暂不区分主次。"
            lead.via != null -> "先看${label(lead)}，中间一环能否承接是关键。"
            lead.contested -> "先看${label(lead)}，所坐地支逢冲，作用是否持续待核对。"
            !lead.adjacent -> "${label(lead)}隔位，直接作用较难确定。"
            else -> "先看${label(lead)}，两干相邻。"
        }
        val basis = reasoning + "。"+evidence(*Role.entries.toTypedArray())
        add(structure, "全局生克", outline, basis)
        val mainPair = lead?.let { setOf(role(god(it.from.gan)), role(god(it.to.gan))) }
        fun primary(a: Role, b: Role) = mainPair == setOf(a,b) && lead?.via == null
        val wealthBridge = route(Role.MONEY, Role.STUDY)?.via != null
        val fortune = when {
            wealthBridge -> "资源更可能先用于取得资格或承担职责，再换来专业支持。"
            lead?.via != null -> "主要条件要经过${role(god(lead.via.gan)).label}衔接，单看两端容易误判。"
            lead != null && (lead.contested || !lead.adjacent) -> "主要组合有牵制，不能直接按顺畅或受阻定性。"
            primary(Role.DUTY, Role.STUDY) -> "较容易借助规范和专业积累取得进展。"
            primary(Role.OUTPUT, Role.MONEY) -> "收入机会较依赖能否把技能转化为可交付的成果。"
            primary(Role.SELF, Role.MONEY) -> "合作中的资源分配较突出。"
            primary(Role.MONEY, Role.STUDY) -> "眼前回报与长期学习投入之间容易出现取舍。"
            support.isEmpty() -> "日主缺少稳定根气，先看生扶能否持续，整体顺逆未定。"
            else -> "单凭当前组合，整体顺逆未定。"
        }
        add(structure, "运势底色", fortune, "日主${day.gan}的根：${support.map { it.label + it.zhi }.names()}。"+basis)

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
        fun accessible(s: Site, r: Role): Boolean {
            val element = elements.getValue(r)
            return day in roots(element) || (s in anchors(r) && stemsJoin(s.gan, day.gan)) ||
                branchesJoin(s.zhi, day.zhi)
        }
        val resourceSites = (assets + mentors).distinct()
        val disrupted = resourceSites.filter { s -> sites.any { branchesClash(it.zhi,s.zhi) } }
        val cash = assets.any { accessible(it, Role.MONEY) }
        val education = mentors.any { accessible(it, Role.STUDY) }
        val familyBasis = earlyInfo + "。" + resourceSites.joinToString("。") { relations(it) } +
            "。财、印分别查看日支有根、透干合日或地支合日。财与日柱联系${if (cash) "可见" else "未明"}，印与日柱联系${if (education) "可见" else "未明"}。" +
            evidence(Role.MONEY, Role.STUDY)
        val resource = when {
            assets.size == 2 -> "年月均有财的线索。"
            assets.isNotEmpty() -> "物质资源线索集中在${assets.single().label}。"
            else -> "年月缺少明确的物质资源线索，家境高低未定。"
        }
        val access = when {
            disrupted.isNotEmpty() -> "支持来源逢冲，优先核对家庭投入是否曾中断或改变。"
            cash && education -> "本人较可能同时得到生活费用和学习支持。"
            cash -> "较可能直接得到生活费用支持。"
            education -> "较可能得到长辈指导或学习机会，现金支持未明。"
            assets.isNotEmpty() -> "家庭资源能否由本人支配未定。"
            else -> ""
        }
        add(family, "家境与物质支持", resource + access,
            familyBasis + "。父母的投入意愿和家庭资产规模无法从这些条件单独确定。")
        add(family, "早年起点", when {
            disrupted.isNotEmpty() -> "早期支持有变动线索，能否持续依靠家庭起步未定。"
            education && rules.isNotEmpty() -> "起步机会偏向长辈引导下的正规培养和考核。"
            education -> "起步更可能借助长辈指导和学习机会。"
            cash -> "早期更可能借助家庭提供的启动资金。"
            rules.isNotEmpty() -> "早年规矩和责任较突出，能否带来起步机会未定。"
            else -> "早年可借用的资源未定。"
        }, familyBasis + "。年月官杀落点：${rules.map { it.name }.names()}。")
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
        // Competing readings must be compared within their domain as well.
        fun select(vararg pairs: Pair<Role, Role>): List<NatalRoutes.Route> =
            routes.leaders(pairs.mapNotNull { route(it.first, it.second) }) { it }
        val school = select(Role.STUDY to Role.DUTY, Role.STUDY to Role.OUTPUT, Role.STUDY to Role.MONEY)
        val learning = school.singleOrNull()
        add(path, "学业", when {
            wealthBridge -> "学习投入较可能围绕岗位要求或资格取得展开。"
            school.size > 1 -> "几种学习动因并存，暂不定主导方式。"
            learning?.contested == true -> "学习支持所依托的宫位逢冲，先核对学习安排是否反复调整。"
            learning != null && !learning.adjacent && learning.via == null -> "印与相关透干隔位，暂不推断学习方式。"
            learning != null && learning == route(Role.STUDY, Role.MONEY) -> "学习时间或费用与眼前收入可能有取舍。"
            learning != null && learning == route(Role.STUDY, Role.OUTPUT) -> "偏向先系统吸收，再通过写作、讲解或实践检验理解。"
            learning != null -> "较偏向有课程、导师和阶段考核的学习方式。"
            study -> "较偏向先系统吸收知识，再独立应用。"
            output -> "更容易在动手解决问题和输出成果时掌握知识。"
            else -> "学习路径未定，无法据此判断学历。"
        }, basis)
        val work = WorkPathEngine.assess(ordered, emptyList())
        add(path, "职业倾向", work.natal, work.evidence)
        add(path, "事业发展", when {
            wealthBridge -> "发展机会较可能来自承担资源管理职责后获得的专业资质或组织支持。"
            leaders.size > 1 -> "发展条件并列，暂不判断主要晋升途径。"
            lead?.contested == true -> "主要条件逢冲，先核对职责或合作安排能否持续。"
            lead != null && !lead.adjacent && lead.via == null -> "主要条件隔位，职业倾向能否转化为发展机会未定。"
            primary(Role.DUTY, Role.STUDY) -> "较适合凭专业积累承担更明确的职责，资格与评价标准影响发展。"
            primary(Role.MONEY, Role.OUTPUT) -> "较适合以可交付的技能或产品扩大业务。"
            primary(Role.DUTY, Role.OUTPUT) -> "成果需要经过明确标准的检验，技术执行与质量把关较突出。"
            primary(Role.MONEY, Role.DUTY) -> "发展机会较依赖预算和项目责任的扩大。"
            primary(Role.SELF, Role.OUTPUT) -> "较适合与人分工完成项目。"
            else -> "独立经营和组织内发展的倾向暂难区分。"
        }, basis)
        val earnings = select(Role.MONEY to Role.OUTPUT, Role.MONEY to Role.DUTY, Role.MONEY to Role.SELF)
        val income = earnings.singleOrNull()
        val moneyStars = anchors(Role.MONEY).map { god(it.gan) }.toSet()
        add(path, "个人经济", when {
            earnings.size > 1 -> "收入线索并列，主次来源未定。"
            income?.contested == true -> "收入相关宫位逢冲，先核对报酬结算或分配是否有变动。"
            income != null && income.via != null -> "同辈协作需经过成果交付才能转成收入。"
            income != null && !income.adjacent -> "财与收入相关透干隔位，主要收入来源未定。"
            income != null && income == route(Role.MONEY, Role.SELF) -> "个人可留存的收入较受共同开支和分配方式影响。"
            income != null && income == route(Role.MONEY, Role.OUTPUT) -> "收入较容易与个人技能、交付量和兑现能力相连。"
            income != null -> "收入与岗位职责、资源调配的联系较强。"
            moneyStars == setOf("正财") -> "财星以正财为主，收入模式偏向持续、约定明确的报酬。"
            moneyStars == setOf("偏财") -> "财星以偏财为主，收入模式偏向项目或机会带来的回报。"
            money -> "正偏财并见，可能兼有连续收入与项目收入。"
            sites.any { it.hidden.any { g -> role(god(g)) == Role.MONEY } } -> "财见于藏干，未形成稳定透干，收入来源与积累能力未定。"
            else -> "缺少明确的收入来源线索。"
        }, basis)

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
        val clash = (sites-day).any { branchesClash(day.zhi,it.zhi) }
        val joined = (sites-day).any { branchesJoin(day.zhi,it.zhi) }
        val near = linked.filter { it != year }
        val seated = palace == partner && hasMain(day, partner)
        val concealed = day.hidden.filter { role(god(it)) == partner && day in roots(ganElement.getValue(it)) }
        val partnerSites = sites.filter { local(it, partner) }
        val linkedPalace = partnerSites.filter { it != day && branchesJoin(it.zhi, day.zhi) }
        val opposed = partnerSites.filter { it != day && branchesClash(it.zhi, day.zhi) }
        add(ties, "爱情与择偶", when {
            near.size > 1 || (opposed.isNotEmpty() && linkedPalace.isNotEmpty()) ->
                "伴侣线索指向不同位置，暂不认定单一择偶偏好。"
            opposed.isNotEmpty() && (near.isNotEmpty() || seated) ->
                "吸引与生活安排之间有冲突线索，优先核对确定关系后是否需要调整住处或分工。"
            near.isNotEmpty() && seated -> "伴侣星既合日干又落日支主气，偏重共同生活和共同决策。"
            near.isNotEmpty() -> "伴侣星近合日干，较可能在个人重大决定中考虑对方意见。"
            linkedPalace.isNotEmpty() -> "伴侣星所在宫与日支相合，偏重能融入日常生活的对象。"
            seated -> "伴侣星落在日支主气，较在意伴侣在日常生活中的实际参与。"
            concealed.isNotEmpty() -> "伴侣星藏在日支次气，择偶偏好缺少进一步印证。"
            linked.isNotEmpty() -> "年干与日干隔位相合，暂不推断相处亲密程度。"
            else -> "伴侣星与日柱缺少直接印证，择偶偏好未定。"
        }, "传统取${partner.label}为伴侣星。近合：${near.map { it.name }.names()}。隔位合：${(linked-near.toSet()).map { it.name }.names()}。"+relations(day)+"。"+evidence(partner))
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
            sites.any { it != hour && local(it, child) && branchesJoin(it.zhi, hour.zhi) } -> "子女星所在宫与时支相合，可核对养育中是否有其他家庭成员参与。"
            else -> "时柱与子女星的联系较弱，养育方式未定。"
        }, "时柱${hour.gan}${hour.zhi}，主气${hour.mainGod(day.gan)}。传统取${child.label}为子女星。"+relations(hour)+"。"+evidence(child))
        return NatalProfile(ordered, list)
    }
}
