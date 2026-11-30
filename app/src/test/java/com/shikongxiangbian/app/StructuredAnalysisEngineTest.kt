package com.shikongxiangbian.app

import java.time.LocalDateTime
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class StructuredAnalysisEngineTest {
    @Test
    fun syntheticChartKeepsIndependentBranchRelations() {
        val reading = StructuredAnalysisEngine.analyze(
            snapshot("己未"),
            LocalDateTime.of(2047, 6, 1, 12, 0),
            AnalysisScope.YEAR,
            ""
        )
        val year = reading.layers.single { it.label == "流年" }

        assertTrue(year.branchRelations.any {
            it.targetLabels == listOf("月柱") && it.relation.contains("冲") && it.relation.contains("刑")
        })
        assertTrue(year.branchRelations.any {
            it.targetLabels == listOf("年柱") && it.relation.contains("害")
        })
        assertTrue(year.branchRelations.any {
            it.targetLabels == listOf("时柱") && it.relation.contains("半合木")
        })
    }

    @Test
    fun selectedScopeCannotBeOverwrittenByFinerLayers() {
        val reading = StructuredAnalysisEngine.analyze(
            snapshot("己未", listOf("庚申", "辛酉", "壬戌")),
            LocalDateTime.of(2047, 8, 9, 16, 0),
            AnalysisScope.YEAR,
            ""
        )

        assertTrue(reading.layers.any { it.label == "流年" })
        assertFalse(reading.layers.any { it.label == "流月" || it.label == "流日" || it.label == "流时" })
    }

    @Test
    fun plainOutputDoesNotExposeCandidateOrBoundaryLanguage() {
        val reading = StructuredAnalysisEngine.analyze(
            snapshot("己未"),
            LocalDateTime.of(2047, 6, 1, 12, 0),
            AnalysisScope.YEAR,
            ""
        )
        val output = "${reading.plain.headline}${reading.plain.prediction}${reading.plain.reason}"

        assertFalse(output.contains("候选"))
        assertFalse(output.contains("边界"))
        assertFalse(output.contains("优先核对"))
    }

    @Test
    fun calibrationCanKeepTwoGenericDomains() {
        val domains = StructuredCalibrationEngine.classifyActual("上课后买了设备")

        assertTrue(domains.contains("学业工作"))
        assertTrue(domains.contains("财务资源"))
    }

    private fun snapshot(
        year: String,
        finer: List<String> = emptyList()
    ): AnalysisSnapshot {
        val dynamic = buildList {
            add(pillar("流年", year))
            finer.getOrNull(0)?.let { add(pillar("流月", it)) }
            finer.getOrNull(1)?.let { add(pillar("流日", it)) }
            finer.getOrNull(2)?.let { add(pillar("流时", it)) }
        }
        return AnalysisSnapshot(
            natal = listOf(
                pillar("年柱", "甲子"),
                pillar("月柱", "乙丑"),
                pillar("日柱", "丙寅"),
                pillar("时柱", "丁卯")
            ),
            dynamic = dynamic,
            dayMaster = "丙",
            gender = 1,
            daYun = DaYunView("戊辰", 2041, 2050, 20, 29),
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
            tenGod = GanZhiEngine.tenGod("丙", gan),
            hiddenTenGod = hidden.map { GanZhiEngine.tenGod("丙", it) },
            changSheng = GanZhiEngine.changSheng("丙", zhi)
        )
    }

    private val hiddenGan = mapOf(
        "子" to listOf("癸"), "丑" to listOf("己", "癸", "辛"), "寅" to listOf("甲", "丙", "戊"),
        "卯" to listOf("乙"), "辰" to listOf("戊", "乙", "癸"), "巳" to listOf("丙", "戊", "庚"),
        "午" to listOf("丁", "己"), "未" to listOf("己", "丁", "乙"), "申" to listOf("庚", "壬", "戊"),
        "酉" to listOf("辛"), "戌" to listOf("戊", "辛", "丁"), "亥" to listOf("壬", "甲")
    )
}
