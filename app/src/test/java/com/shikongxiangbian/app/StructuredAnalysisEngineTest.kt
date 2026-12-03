package com.shikongxiangbian.app

import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotEquals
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
        assertFalse(output.contains("外部圈层"))
        assertFalse(output.contains("隐性错位"))
        assertFalse(output.contains("执行和处理任务"))
        assertTrue(reading.plain.headline.startsWith("方向："))
        assertTrue(reading.plain.prediction.startsWith("具体事项："))
    }

    @Test
    fun differentNatalPalacesProduceDifferentPlainReadings() {
        val monthHit = StructuredAnalysisEngine.analyze(
            snapshot(
                year = "庚申",
                natalGanZhi = listOf("甲子", "乙寅", "丙午", "丁丑")
            ).copy(daYun = null),
            LocalDateTime.of(2040, 7, 1, 12, 0),
            AnalysisScope.YEAR,
            ""
        )
        val dayHit = StructuredAnalysisEngine.analyze(
            snapshot(
                year = "庚申",
                natalGanZhi = listOf("甲子", "乙午", "丙寅", "丁丑")
            ).copy(daYun = null),
            LocalDateTime.of(2040, 7, 1, 12, 0),
            AnalysisScope.YEAR,
            ""
        )

        assertNotEquals(monthHit.plain.headline, dayHit.plain.headline)
        assertEquals("提交一笔报销申请", monthHit.plain.matter)
        assertEquals(listOf("日常开支"), dayHit.plain.directions)
        assertNull(dayHit.plain.matter)
        assertTrue(monthHit.plain.reason.contains("月柱乙寅"))
        assertTrue(dayHit.plain.reason.contains("日柱丙寅"))
    }

    @Test
    fun sameCoarseRelationKeepsExactNatalPath() {
        val first = StructuredAnalysisEngine.analyze(
            snapshot(
                year = "庚申",
                natalGanZhi = listOf("甲子", "乙寅", "丙午", "丁丑")
            ),
            LocalDateTime.of(2040, 7, 1, 12, 0),
            AnalysisScope.YEAR,
            ""
        )
        val second = StructuredAnalysisEngine.analyze(
            snapshot(
                year = "庚申",
                natalGanZhi = listOf("甲子", "丁寅", "丙午", "己丑")
            ),
            LocalDateTime.of(2040, 7, 1, 12, 0),
            AnalysisScope.YEAR,
            ""
        )

        assertNotEquals(first.plain.reason, second.plain.reason)
        assertTrue(first.plain.reason.contains("月柱乙寅"))
        assertTrue(second.plain.reason.contains("月柱丁寅"))
        assertNotEquals(first.signature, second.signature)
    }

    @Test
    fun differentYearsYieldDifferentConcreteActionsOrAbstain() {
        val chart = listOf("庚子", "辛丑", "壬寅", "癸卯")
        fun read(year: String) = StructuredAnalysisEngine.analyze(snapshot(year, natalGanZhi = chart),
            LocalDateTime.of(2044, 7, 1, 12, 0), AnalysisScope.YEAR, "").plain

        assertEquals("和别人分摊一笔费用", read("丙午").matter)
        assertEquals("提交一份材料供审核", read("丁未").matter)
        assertNull(read("甲辰").matter)
    }

    @Test
    fun calibrationMemoryDoesNotCrossNatalCharts() {
        val first = StructuredAnalysisEngine.analyze(
            snapshot("庚申", natalGanZhi = listOf("甲子", "乙寅", "丙午", "丁丑")),
            LocalDateTime.of(2040, 7, 1, 12, 0),
            AnalysisScope.YEAR,
            ""
        )
        val memory = StructuredCalibrationEngine.calibrate(SavedForecast.capture(first, "2040-07-01", "2040-07-01"), "上课后买了设备", "").memoryRaw
        val second = StructuredAnalysisEngine.analyze(
            snapshot("庚申", natalGanZhi = listOf("甲子", "乙午", "丙寅", "丁丑")),
            LocalDateTime.of(2040, 7, 1, 12, 0),
            AnalysisScope.YEAR,
            memory
        )

        assertTrue(second.memoryBefore.contains("没有同一本命的样本"))
    }

    @Test
    fun calibrationCanKeepTwoGenericDomains() {
        val domains = StructuredCalibrationEngine.classifyActual("上课后买了设备")

        assertTrue(domains.contains("学业工作"))
        assertTrue(domains.contains("财务资源"))
    }

    private val whenTested = LocalDateTime.of(2044, 7, 1, 12, 0)

    @Test
    fun tiedPillarsDoNotChooseByListOrder() {
        val chart = snapshot("丙午", natalGanZhi = listOf("庚辰", "丙子", "丙辰", "丙子"))
        val first = StructuredAnalysisEngine.analyze(chart, whenTested, AnalysisScope.YEAR, "").plain
        val reversed = StructuredAnalysisEngine.analyze(chart.copy(natal = chart.natal.reversed()), whenTested, AnalysisScope.YEAR, "").plain
        assertNull(first.matter)
        assertEquals(setOf("团队分工", "个人计划"), first.directions.toSet())
        assertEquals(first.directions.toSet(), reversed.directions.toSet())
        assertNull(reversed.matter)
    }

    @Test
    fun alreadyCompleteGroupIsNotNewAtEveryScope() {
        val completed = snapshot("乙亥", listOf("丁卯"), listOf("戊辰", "乙卯", "丁未", "丙子")).copy(daYun = null)
        val reading = StructuredAnalysisEngine.analyze(completed, whenTested, AnalysisScope.MONTH, "")
        val year = reading.layers.first()
        val month = reading.layers.last()
        assertTrue(year.structures.any { it.relation == "亥卯未三合木" })
        assertFalse(month.structures.any { it.relation == "亥卯未三合木" })
        assertTrue(month.branchRelations.any { "月柱" in it.targetLabels })
    }

    @Test
    fun backgroundRelationsFromAnotherPillarCannotSupportTheCurrentOne() {
        val natal = listOf("壬辰", "壬子", "丙辰", "壬辰")
        val unrelated = snapshot("甲戌", listOf("甲午"), natal).copy(daYun = null)
        val related = snapshot("甲午", listOf("甲午"), natal).copy(daYun = null)
        val away = StructuredAnalysisEngine.analyze(unrelated, whenTested, AnalysisScope.MONTH, "").plain
        val same = StructuredAnalysisEngine.analyze(related, whenTested, AnalysisScope.MONTH, "").plain
        assertFalse(away.reason.contains("流年甲戌也作用于月柱"))
        assertTrue(same.reason.contains("流年甲午也作用于月柱"))
    }

    @Test
    fun reviewMatchesOnlyWhatWasShownEvenWhenEventWordsOverlap() {
        val read = StructuredAnalysisEngine.analyze(snapshot("己未"), whenTested, AnalysisScope.YEAR, "")
        val saved = SavedForecast.capture(read, "2044-07-01", "2044-06-10")
        assertNotNull(saved.plain.matter)
        val note = "原定的工作汇报取消了"
        assertEquals("未核对", StructuredCalibrationEngine.calibrate(saved, note, "").result)
        assertEquals("没发生", StructuredCalibrationEngine.calibrate(saved, note, "", EventReview.MISSED).result)
        val abstained = saved.copy(plain = PlainReading(emptyList(), null, "没有直接关系"))
        assertEquals("未作具体预测", StructuredCalibrationEngine.calibrate(abstained, note, "", EventReview.HAPPENED).result)
    }

    @Test
    fun historyUsesDistinctEarlierPeriodsOfTheSameChartAndScope() {
        val read = StructuredAnalysisEngine.analyze(snapshot("己未"), whenTested, AnalysisScope.YEAR, "")
        val saved = SavedForecast.capture(read, "2044-07-01", "2044-06-10")
        val key = requireNotNull(saved.plain.ruleKey)
        val period = read.period
        var memory = ""
        fun add(t: Long, review: EventReview, forecast: SavedForecast = saved) {
            memory = StructuredCalibrationEngine.calibrate(forecast.copy(period = t), "", memory, review, whenTested.minusDays(1)).memoryRaw
        }
        fun past() = StructuredCalibrationEngine.history(memory, read.signature, period, whenTested)
        add(period - 1, EventReview.MISSED)
        add(period - 1, EventReview.MISSED)
        add(period, EventReview.MISSED)
        add(period + 1, EventReview.MISSED)
        add(period - 2, EventReview.MISSED, saved.copy(scope = AnalysisScope.MONTH))
        add(period - 2, EventReview.MISSED, saved.copy(signature = "chart=other,scope=YEAR"))
        assertFalse(past().repeatedMiss(key))
        assertEquals(saved.plain, StructuredAnalysisEngine.analyze(snapshot("己未"), whenTested, AnalysisScope.YEAR, memory).plain)
        add(period - 2, EventReview.MISSED)
        assertTrue(past().repeatedMiss(key))
        assertNull(StructuredAnalysisEngine.analyze(snapshot("己未"), whenTested, AnalysisScope.YEAR, memory).plain.matter)
        add(period - 1, EventReview.HAPPENED)
        assertFalse(past().repeatedMiss(key))
        add(period - 2, EventReview.HAPPENED)
        assertTrue(past().repeatedHit(key))
        memory = StructuredCalibrationEngine.calibrate(saved.copy(period = period - 2), "补充备注", memory, reviewedAt = whenTested.minusDays(1)).memoryRaw
        assertTrue(past().repeatedHit(key))
        add(period - 2, EventReview.UNKNOWN)
        assertFalse(past().repeatedHit(key))
    }

    @Test
    fun pinnedForecastRoundTripsAndKeepsItsOriginalWhenReviewed() {
        val read = StructuredAnalysisEngine.analyze(snapshot("己未"), whenTested, AnalysisScope.YEAR, "")
        val saved = SavedForecast.capture(read, "2044-07-01 12:00", "2044-06-10 14:36")
        val legacy = "旧日期\n【人话结论】旧原文"
        val first = ReadingRecords.pin(listOf(legacy), saved)
        val entries = ReadingRecords.entries(first)
        val restored = requireNotNull(SavedForecast.pending(entries.first()))
        assertEquals(saved, restored)
        val newGuess = saved.copy(plain = saved.plain.copy(matter = "另一条推测"))
        assertEquals(first, ReadingRecords.pin(entries, newGuess))
        val review = StructuredCalibrationEngine.calibrate(restored, "情况另有变化", "", EventReview.MISSED)
        val done = ReadingRecords.entries(ReadingRecords.complete(entries, restored, "情况另有变化", review))
        assertEquals(2, done.size)
        assertEquals(legacy, done.last())
        assertTrue(done.first().contains(saved.original()))
        assertTrue(done.first().contains("核对结果　没发生"))
        assertFalse(done.first().contains("另一条推测"))
    }

    @Test
    fun onlyVerifiedEarlierOutcomesCanResolveATie() {
        val chart = snapshot("丙午", natalGanZhi = listOf("庚辰", "丙子", "丙辰", "丙子"))
        val tied = StructuredAnalysisEngine.analyze(chart, whenTested, AnalysisScope.YEAR, "")
        val isolated = snapshot("丙午", natalGanZhi = listOf("庚辰", "丙子", "丙辰", "乙酉"))
        val rule = StructuredAnalysisEngine.analyze(isolated, whenTested, AnalysisScope.YEAR, "").plain
        assertEquals("团队重新分配工作", rule.matter)
        val example = SavedForecast.capture(tied, "2040-07-01", "2040-06-01").copy(plain = rule)
        val legacy = "V7|${tied.signature}|学业工作|学业工作|命中|一条旧记录"
        val first = StructuredCalibrationEngine.calibrate(example.copy(period = tied.period - 1), "", legacy, EventReview.HAPPENED, whenTested.minusDays(1)).memoryRaw
        assertNull(StructuredAnalysisEngine.analyze(chart, whenTested, AnalysisScope.YEAR, first).plain.matter)
        val second = StructuredCalibrationEngine.calibrate(example.copy(period = tied.period - 2), "", first, EventReview.HAPPENED, whenTested.minusDays(1)).memoryRaw
        assertEquals(rule.matter, StructuredAnalysisEngine.analyze(chart, whenTested, AnalysisScope.YEAR, second).plain.matter)
    }

    @Test
    fun incompleteTimeLayersNeverSubstituteABroaderReading() {
        val onlyYear = snapshot("己未")
        val missing = StructuredAnalysisEngine.analyze(onlyYear, whenTested, AnalysisScope.MONTH, "").plain
        assertNull(missing.matter)
        assertTrue(missing.reason.contains("缺少流月"))
    }

    @Test
    fun feedbackEnteredLaterCannotChangeAnEarlierReading() {
        val chart = snapshot("己未")
        val read = StructuredAnalysisEngine.analyze(chart, whenTested, AnalysisScope.YEAR, "")
        val saved = SavedForecast.capture(read, "2040-07-01", "2040-06-10")
        val past = StructuredCalibrationEngine.calibrate(saved.copy(period = read.period - 2), "",
            "", EventReview.MISSED, whenTested.minusDays(1)).memoryRaw
        val updated = StructuredCalibrationEngine.calibrate(saved.copy(period = read.period - 1), "",
            past, EventReview.MISSED, whenTested.plusDays(1)).memoryRaw
        assertEquals(read.plain, StructuredAnalysisEngine.analyze(chart, whenTested, AnalysisScope.YEAR, updated).plain)
        assertNull(StructuredAnalysisEngine.analyze(chart, whenTested.plusDays(2), AnalysisScope.YEAR, updated).plain.matter)
    }

    private fun snapshot(
        year: String,
        finer: List<String> = emptyList(),
        natalGanZhi: List<String> = listOf("甲子", "乙丑", "丙寅", "丁卯")
    ): AnalysisSnapshot {
        val dayMaster = natalGanZhi[2].substring(0, 1)
        val dynamic = buildList {
            add(pillar("流年", year, dayMaster))
            finer.getOrNull(0)?.let { add(pillar("流月", it, dayMaster)) }
            finer.getOrNull(1)?.let { add(pillar("流日", it, dayMaster)) }
            finer.getOrNull(2)?.let { add(pillar("流时", it, dayMaster)) }
        }
        return AnalysisSnapshot(
            natal = listOf("年柱", "月柱", "日柱", "时柱").zip(natalGanZhi).map { (label, ganZhi) ->
                pillar(label, ganZhi, dayMaster)
            },
            dynamic = dynamic,
            dayMaster = dayMaster,
            gender = 1,
            daYun = DaYunView("戊辰", 2041, 2050, 20, 29),
            relations = emptyList()
        )
    }

    private fun pillar(label: String, ganZhi: String, dayMaster: String): PillarView {
        val gan = ganZhi.substring(0, 1)
        val zhi = ganZhi.substring(1, 2)
        val hidden = hiddenGan[zhi].orEmpty()
        return PillarView(
            label = label,
            ganZhi = ganZhi,
            gan = gan,
            zhi = zhi,
            hiddenGan = hidden,
            tenGod = GanZhiEngine.tenGod(dayMaster, gan),
            hiddenTenGod = hidden.map { GanZhiEngine.tenGod(dayMaster, it) },
            changSheng = GanZhiEngine.changSheng(dayMaster, zhi)
        )
    }

    private val hiddenGan = mapOf(
        "子" to listOf("癸"), "丑" to listOf("己", "癸", "辛"), "寅" to listOf("甲", "丙", "戊"),
        "卯" to listOf("乙"), "辰" to listOf("戊", "乙", "癸"), "巳" to listOf("丙", "戊", "庚"),
        "午" to listOf("丁", "己"), "未" to listOf("己", "丁", "乙"), "申" to listOf("庚", "壬", "戊"),
        "酉" to listOf("辛"), "戌" to listOf("戊", "辛", "丁"), "亥" to listOf("壬", "甲")
    )
}
