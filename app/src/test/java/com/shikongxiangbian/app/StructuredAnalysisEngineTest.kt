package com.shikongxiangbian.app

import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StructuredAnalysisEngineTest {
    private val target = LocalDateTime.of(2027, 6, 1, 12, 0)

    @Test
    fun dingWeiKeepsEveryNatalPalaceRelation() {
        val reading = analyze("丁未")
        val year = reading.layers.single { it.label == "流年" }

        assertFalse(year.stemRelations.any { it.directConflict })
        assertTrue(year.synthesis.contains("天干主线没有直接冲突"))
        assertTrue(year.branchRelations.any { it.targetLabels == listOf("月柱") && it.relation.contains("冲") && it.relation.contains("刑") })
        assertTrue(year.branchRelations.any { it.targetLabels == listOf("日柱") && it.relation.contains("冲") && it.relation.contains("刑") })
        assertTrue(year.branchRelations.any { it.targetLabels == listOf("时柱") && it.relation.contains("刑") && it.relation.contains("破") })
        assertTrue(year.branchRelations.any { it.targetLabels == listOf("年柱") && it.relation.contains("半合木") })
        assertTrue(year.structures.any { it.relation == "丑未戌三刑齐" })
        assertTrue(year.structures.any { it.relation == "辰戌丑未四墓库齐" })
        assertTrue(year.structures.any { it.relation == "一支多冲" && it.targetLabels.containsAll(listOf("月柱", "日柱")) })
    }

    @Test
    fun jiaChenSeparatesVisibleConflictFromBranchActivation() {
        val year = analyze("甲辰").layers.single { it.label == "流年" }

        assertTrue(year.stemRelations.any { it.targetLabels == listOf("大运") && it.directConflict })
        assertTrue(year.branchRelations.any { it.targetLabels == listOf("大运") && it.relation.contains("自刑") })
        assertTrue(year.branchRelations.any { it.targetLabels == listOf("时柱") && it.relation.contains("冲") })
    }

    @Test
    fun sameWeiBranchDoesNotEraseDifferentVisibleTheme() {
        val ding = analyze("丁未").layers.single { it.label == "流年" }
        val gui = analyze("癸未").layers.single { it.label == "流年" }

        assertTrue(ding.visibleTheme.contains("偏印"))
        assertTrue(gui.visibleTheme.contains("偏财"))
        assertEquals(
            ding.branchRelations.map { it.targetLabels to it.relation },
            gui.branchRelations.map { it.targetLabels to it.relation }
        )
    }

    @Test
    fun yearScopeCannotBeOverwrittenByFinerLayers() {
        val snapshot = snapshot("丁未", listOf("癸未", "甲子", "乙丑"))
        val reading = StructuredAnalysisEngine.analyze(snapshot, target, AnalysisScope.YEAR, "")

        assertTrue(reading.layers.any { it.label == "流年" })
        assertFalse(reading.layers.any { it.label == "流月" || it.label == "流日" || it.label == "流时" })
    }

    @Test
    fun actualEventCanKeepSeveralDomainsWithoutPostHocStudyLabel() {
        val domains = StructuredCalibrationEngine.classifyActual("毕业后暑假出去旅行，吃饭玩得很开心")

        assertTrue(domains.contains("出行变动"))
        assertTrue(domains.contains("休闲享受"))
        assertFalse(domains.contains("学业工作"))
    }

    @Test
    fun calibrationRecognizesStageTransitionAndRelationshipTogether() {
        val domains = StructuredCalibrationEngine.classifyActual("高考结束去上大学，同年开始恋情")

        assertTrue(domains.contains("学业工作"))
        assertTrue(domains.contains("感情关系"))
    }

    @Test
    fun calibrationKeepsPeerConversationAlongsideAcademicTopic() {
        val domains = StructuredCalibrationEngine.classifyActual("跟师妹聊课题和唠嗑")

        assertTrue(domains.contains("学业工作"))
        assertTrue(domains.contains("人际关系"))
    }

    @Test
    fun dingYouFindsOneStageTransitionBehindSeveralPalaces() {
        val reading = StructuredAnalysisEngine.analyze(
            snapshot("丁酉", daYun = "己卯"),
            LocalDateTime.of(2017, 6, 1, 12, 0),
            AnalysisScope.YEAR,
            ""
        )

        assertEquals("外部环境与圈层重组", reading.events.first().title)
        assertTrue(reading.events.any { it.title == "教育、职业或正式身份转换" })
        assertTrue(reading.events.any { it.title == "外部关系与日常安排并行调整" })
    }

    @Test
    fun renYinTranslatesWoodCombinationToStatusAndRelationship() {
        val reading = StructuredAnalysisEngine.analyze(
            snapshot("壬寅", daYun = "庚辰"),
            LocalDateTime.of(2022, 6, 1, 12, 0),
            AnalysisScope.YEAR,
            ""
        )
        val year = reading.layers.single { it.label == "流年" }

        assertTrue(year.structures.any { it.relation == "寅卯辰三会木" && it.resultElement == "木" })
        assertEquals(listOf("学业事业与制度", "感情与亲密关系"), reading.domains.take(2).map { it.domain })
        assertEquals(
            listOf("教育、职业或正式身份转换", "感情关系建立或重组"),
            reading.events.take(2).map { it.title }
        )
    }

    @Test
    fun hourScopeAddsPeerInformationConversationAsConditionalCandidate() {
        val reading = StructuredAnalysisEngine.analyze(
            snapshot("丙午", finer = listOf("己亥", "辛丑", "丙申"), daYun = "庚辰"),
            LocalDateTime.of(2026, 11, 23, 16, 0),
            AnalysisScope.HOUR,
            ""
        )
        val conversation = reading.events.single { it.title == "同辈交流与信息讨论" }

        assertEquals("条件性", conversation.level)
        assertTrue(conversation.description.contains("学习、工作或专业事项"))
        assertTrue(conversation.description.contains("日常闲谈"))
        assertFalse(reading.events.first().title == conversation.title)
    }

    @Test
    fun hourScopeDoesNotForcePeerConversationWithoutVisiblePeerTheme() {
        val reading = StructuredAnalysisEngine.analyze(
            snapshot("丙午", finer = listOf("癸亥", "辛丑", "丙申"), daYun = "庚辰"),
            LocalDateTime.of(2026, 11, 23, 16, 0),
            AnalysisScope.HOUR,
            ""
        )

        assertFalse(reading.events.any { it.title == "同辈交流与信息讨论" })
    }

    @Test
    fun yiWeiAllowsInstitutionalMoveCandidateFromMonthAndDayHardHits() {
        val reading = StructuredAnalysisEngine.analyze(
            snapshot("丙午", finer = listOf("乙未"), daYun = "庚辰"),
            LocalDateTime.of(2026, 7, 20, 12, 0),
            AnalysisScope.MONTH,
            ""
        )
        val scene = reading.scenes.first { it.title == "制度环境与团队安排" }

        assertEquals("强", scene.level)
        assertEquals("制度或生活结构触发", scene.phase)
        assertTrue(scene.candidates.any { it.contains("强候选") && it.contains("轮转") && it.contains("地点变化") })
        assertTrue(scene.boundary.contains("不能仅凭年柱受冲"))
    }

    @Test
    fun bingShenCarriesExistingMatterWithoutInventingAStartOrMove() {
        val reading = StructuredAnalysisEngine.analyze(
            snapshot("丙午", finer = listOf("丙申"), daYun = "庚辰"),
            LocalDateTime.of(2026, 8, 20, 12, 0),
            AnalysisScope.MONTH,
            ""
        )

        assertEquals("本层以承接为主", reading.scenes.single().title)
        assertTrue(reading.scenes.single().boundary.contains("本层单独不足以确定换环境"))
        assertFalse(reading.events.any { it.title == "教育、职业或正式身份转换" })
    }

    @Test
    fun dingYouKeepsYearPillarChangeSeparateFromLocationJudgment() {
        val reading = StructuredAnalysisEngine.analyze(
            snapshot("丙午", finer = listOf("丁酉"), daYun = "庚辰"),
            LocalDateTime.of(2026, 9, 20, 12, 0),
            AnalysisScope.MONTH,
            ""
        )
        val institution = reading.scenes.first { it.title == "制度环境与团队安排" }
        val external = reading.scenes.first { it.title == "外部环境与圈层关系" }

        assertEquals("既有安排内的协调", institution.phase)
        assertTrue(institution.candidates.any { it.contains("低位候选") && it.contains("轮转") })
        assertTrue(institution.boundary.contains("不能单独据此判断"))
        assertTrue(external.boundary.contains("不用于判断是否搬家"))
    }

    @Test
    fun monthPlainOutputSeparatesSwitchCarryoverAndInternalAdjustment() {
        val yiWei = StructuredAnalysisEngine.analyze(
            snapshot("丙午", finer = listOf("乙未"), daYun = "庚辰"),
            LocalDateTime.of(2026, 7, 20, 12, 0),
            AnalysisScope.MONTH,
            ""
        )
        val bingShen = StructuredAnalysisEngine.analyze(
            snapshot("丙午", finer = listOf("丙申"), daYun = "庚辰"),
            LocalDateTime.of(2026, 8, 20, 12, 0),
            AnalysisScope.MONTH,
            ""
        )
        val dingYou = StructuredAnalysisEngine.analyze(
            snapshot("丙午", finer = listOf("丁酉"), daYun = "庚辰"),
            LocalDateTime.of(2026, 9, 20, 12, 0),
            AnalysisScope.MONTH,
            ""
        )

        assertEquals("这个月会切换工作或学习环境", yiWei.plain.headline)
        assertTrue(yiWei.plain.prediction.contains("上一套") && yiWei.plain.prediction.contains("下一处"))
        assertEquals("这个月没有新的转折，主要延续上月已经开始的事", bingShen.plain.headline)
        assertTrue(bingShen.plain.prediction.contains("不会另起一个新阶段"))
        assertEquals("这个月不会再换地方，主事是原环境内部调整", dingYou.plain.headline)
        assertTrue(dingYou.plain.prediction.contains("内部配合、分工和流程"))
    }

    @Test
    fun wuXuPlainOutputMarksAnotherEnvironmentSwitch() {
        val reading = StructuredAnalysisEngine.analyze(
            snapshot("丙午", finer = listOf("戊戌"), daYun = "庚辰"),
            LocalDateTime.of(2026, 10, 20, 12, 0),
            AnalysisScope.MONTH,
            ""
        )

        assertEquals("这个月会切换工作或学习环境", reading.plain.headline)
        assertTrue(reading.plain.reason.contains("工作学习位和日常位"))
    }

    @Test
    fun plainOutputUsesDirectLanguageInsteadOfCandidateLanguage() {
        val readings = listOf(
            StructuredAnalysisEngine.analyze(
                snapshot("壬寅", daYun = "庚辰"),
                LocalDateTime.of(2022, 6, 1, 12, 0),
                AnalysisScope.YEAR,
                ""
            ),
            StructuredAnalysisEngine.analyze(
                snapshot("丙午", finer = listOf("己亥", "辛丑", "丙申"), daYun = "庚辰"),
                LocalDateTime.of(2026, 11, 23, 16, 0),
                AnalysisScope.HOUR,
                ""
            )
        )

        assertEquals("这一年会同时定下正式身份和关系状态", readings[0].plain.headline)
        assertEquals("这个时段主事是和同辈聊学习或工作", readings[1].plain.headline)
        readings.forEach { reading ->
            val output = "${reading.plain.headline}${reading.plain.prediction}${reading.plain.reason}"
            assertFalse(output.contains("候选"))
            assertFalse(output.contains("边界"))
            assertFalse(output.contains("可能"))
            assertFalse(output.contains("优先核对"))
        }
    }

    private fun analyze(year: String): StructuredReading = StructuredAnalysisEngine.analyze(
        snapshot(year), target, AnalysisScope.YEAR, ""
    )

    private fun snapshot(
        year: String,
        finer: List<String> = emptyList(),
        daYun: String = "庚辰"
    ): AnalysisSnapshot {
        val dynamic = buildList {
            add(pillar("流年", year))
            finer.getOrNull(0)?.let { add(pillar("流月", it)) }
            finer.getOrNull(1)?.let { add(pillar("流日", it)) }
            finer.getOrNull(2)?.let { add(pillar("流时", it)) }
        }
        return AnalysisSnapshot(
            natal = listOf(
                pillar("年柱", "己卯"),
                pillar("月柱", "丁丑"),
                pillar("日柱", "己丑"),
                pillar("时柱", "甲戌")
            ),
            dynamic = dynamic,
            dayMaster = "己",
            gender = 0,
            daYun = DaYunView(daYun, 2011, 2030, 12, 31),
            relations = emptyList()
        )
    }

    private fun pillar(label: String, ganZhi: String): PillarView {
        val gan = ganZhi.substring(0, 1)
        val zhi = ganZhi.substring(1, 2)
        val hidden = hiddenGan[zhi].orEmpty()
        return PillarView(
            label = label,
            ganZhi = ganZhi,
            gan = gan,
            zhi = zhi,
            hiddenGan = hidden,
            tenGod = GanZhiEngine.tenGod("己", gan),
            hiddenTenGod = hidden.map { GanZhiEngine.tenGod("己", it) },
            changSheng = GanZhiEngine.changSheng("己", zhi)
        )
    }

    private val hiddenGan = mapOf(
        "子" to listOf("癸"), "丑" to listOf("己", "癸", "辛"), "寅" to listOf("甲", "丙", "戊"),
        "卯" to listOf("乙"), "辰" to listOf("戊", "乙", "癸"), "巳" to listOf("丙", "戊", "庚"),
        "午" to listOf("丁", "己"), "未" to listOf("己", "丁", "乙"), "申" to listOf("庚", "壬", "戊"),
        "酉" to listOf("辛"), "戌" to listOf("戊", "辛", "丁"), "亥" to listOf("壬", "甲")
    )
}
