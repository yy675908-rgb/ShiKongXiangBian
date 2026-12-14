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
        assertTrue(reading.plain.outlooks.isNotEmpty())
        assertEquals(reading.plain.outlooks.joinToString("；") { it.line }, reading.plain.prediction)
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
        assertEquals(listOf("费用核对"), monthHit.plain.directions)
        assertEquals(listOf("学习或办手续"), dayHit.plain.directions)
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
    fun differentYearsIdentifyTheSubjectOnTheRelevantPillar() {
        val chart = listOf("庚子", "辛丑", "壬寅", "癸卯")
        fun read(year: String) = StructuredAnalysisEngine.analyze(snapshot(year, natalGanZhi = chart),
            LocalDateTime.of(2044, 7, 1, 12, 0), AnalysisScope.YEAR, "").plain

        val home = read("己巳")
        assertEquals(listOf("学业或工作要求"), home.directions)
        assertTrue("月令丑藏己，到流年己巳才透出正官" in home.reason)
        val claims = read("庚辰")
        assertTrue(claims.directions.isEmpty())
        assertTrue("只重复已有作用" in claims.reason)
        assertNull(claims.matter)
        assertTrue("月柱天干辛为正印" in claims.reason && "丑中主气为正官" in claims.reason)
        val third = read("甲辰")
        assertEquals(listOf("表达或创作"), third.directions)
        assertTrue(third.reason.contains("时柱癸卯的地支关系为害"))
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
    fun aSubjectWithNoCannedExampleCanShareFirstPlace() {
        val chart = snapshot("丙午", natalGanZhi = listOf("庚辰", "丙子", "丙辰", "丙子"))
        val first = StructuredAnalysisEngine.analyze(chart, whenTested, AnalysisScope.YEAR, "").plain
        val reversed = StructuredAnalysisEngine.analyze(chart.copy(natal = chart.natal.reversed()), whenTested, AnalysisScope.YEAR, "").plain
        assertEquals(setOf("团队分工", "个人计划"), first.directions.toSet())
        assertEquals(first.outlooks, reversed.outlooks)
        assertEquals(first.matter, reversed.matter)
        assertEquals(first.ruleKey, reversed.ruleKey)
    }

    private fun tiedChart() = snapshot("丙辰", natalGanZhi = listOf("甲寅", "丙戌", "甲寅", "丙戌")).copy(daYun = null)

    @Test
    fun equallySupportedSubjectsKeepTheirOwnOutlooksInEitherPillarOrder() {
        val chart = tiedChart()
        val a = StructuredAnalysisEngine.analyze(chart, whenTested, AnalysisScope.YEAR, "").plain
        val b = StructuredAnalysisEngine.analyze(chart.copy(natal = chart.natal.reversed()), whenTested, AnalysisScope.YEAR, "").plain
        assertEquals(setOf("个人计划的开支", "工作上的收支"), a.outlooks.map { it.topic }.toSet())
        assertEquals(a.outlooks, b.outlooks)
        assertEquals(a.alternatives, b.alternatives)
        assertNull(a.matter)
        assertNull(a.ruleKey)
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
        val related = snapshot("壬午", listOf("甲午"), natal).copy(daYun = null)
        val away = StructuredAnalysisEngine.analyze(unrelated, whenTested, AnalysisScope.MONTH, "").plain
        val same = StructuredAnalysisEngine.analyze(related, whenTested, AnalysisScope.MONTH, "").plain
        assertFalse(away.reason.contains("流年甲戌也作用于月柱"))
        assertTrue(same.reason.contains("流年壬午也作用于月柱"))
    }

    private fun chartWithExample() = snapshot("庚申", listOf("辛酉", "辛未"))

    private fun chartWithTwoExamples() = snapshot("丙子", listOf("庚申", "乙卯", "癸酉"),
        listOf("戊辰", "戊辰", "己亥", "乙酉")).copy(daYun = null)

    @Test
    fun reviewMatchesOnlyWhatWasShownEvenWhenEventWordsOverlap() {
        val read = StructuredAnalysisEngine.analyze(chartWithExample(), whenTested, AnalysisScope.DAY, "")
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
        val read = StructuredAnalysisEngine.analyze(chartWithExample(), whenTested, AnalysisScope.DAY, "")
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
        assertEquals(saved.plain, StructuredAnalysisEngine.analyze(chartWithExample(), whenTested, AnalysisScope.DAY, memory).plain)
        add(period - 2, EventReview.MISSED)
        assertTrue(past().repeatedMiss(key))
        assertNull(StructuredAnalysisEngine.analyze(chartWithExample(), whenTested, AnalysisScope.DAY, memory).plain.matter)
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
        val read = StructuredAnalysisEngine.analyze(chartWithExample(), whenTested, AnalysisScope.DAY, "")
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
        val target = LocalDateTime.of(2031, 10, 25, 21, 20)
        val chart = chartWithTwoExamples()
        fun read(memory: String) = StructuredAnalysisEngine.analyze(chart, target, AnalysisScope.HOUR, memory)
        val tied = read("")
        val guess = "和亲友商定一笔费用怎么分"
        assertTrue(guess in tied.plain.alternatives)
        val earlier = SavedForecast.capture(tied, "2031-10-25", "2031-10-20").copy(
            plain = tied.plain.copy(matter = guess, alternatives = emptyList(), ruleKey = "natal-v1:年柱:财:六合/天干合＋水受土制:$guess"))
        fun prior(period: Long, memory: String) = StructuredCalibrationEngine.calibrate(
            earlier.copy(period = period), "", memory, EventReview.HAPPENED, target.minusDays(1)).memoryRaw
        val first = prior(tied.period - 1, "")
        assertNull(read(first).plain.matter)
        val second = read(prior(tied.period - 2, first)).plain
        assertEquals(guess, second.matter)
        assertEquals(tied.plain.directions, second.directions)
        assertEquals(tied.plain.outlooks, second.outlooks)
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
        val chart = chartWithExample()
        val read = StructuredAnalysisEngine.analyze(chart, whenTested, AnalysisScope.DAY, "")
        val saved = SavedForecast.capture(read, "2040-07-01", "2040-06-10")
        val past = StructuredCalibrationEngine.calibrate(saved.copy(period = read.period - 2), "",
            "", EventReview.MISSED, whenTested.minusDays(1)).memoryRaw
        val updated = StructuredCalibrationEngine.calibrate(saved.copy(period = read.period - 1), "",
            past, EventReview.MISSED, whenTested.plusDays(1)).memoryRaw
        assertEquals(read.plain, StructuredAnalysisEngine.analyze(chart, whenTested, AnalysisScope.DAY, updated).plain)
        assertNull(StructuredAnalysisEngine.analyze(chart, whenTested.plusDays(2), AnalysisScope.DAY, updated).plain.matter)
    }

    @Test
    fun weakRepetitionWithoutAnotherContactGivesNoAction() {
        val chart = snapshot("甲寅", natalGanZhi = List(4) { "甲寅" }).copy(daYun = null)
        val plain = StructuredAnalysisEngine.analyze(chart, whenTested, AnalysisScope.YEAR, "").plain
        assertNull(plain.matter)
        assertTrue(plain.alternatives.isEmpty())
        assertTrue(plain.outlooks.all { it.fortune == Fortune.UNCLEAR })
        assertTrue(plain.reason.contains("同支"))
    }

    @Test
    fun currentLayerWithNoContactNeverBorrowsAnEventFromAHigherLayer() {
        val chart = snapshot("庚申", listOf("乙卯"), List(4) { "甲寅" }).copy(daYun = null)
        val read = StructuredAnalysisEngine.analyze(chart, whenTested, AnalysisScope.MONTH, "")
        assertTrue(read.layers.first().branchRelations.any { it.directConflict })
        assertNull(read.plain.matter)
        assertTrue(read.plain.alternatives.isEmpty())
        assertTrue(read.plain.reason.contains("流月乙卯"))
    }

    @Test
    fun aReceiptExampleCannotOutrankMoreDirectEvidenceOfFamilyFinances() {
        val testChart = snapshot("庚申", natalGanZhi = listOf("甲子", "乙寅", "丙午", "丁丑")).copy(daYun = null)
        val receipts = StructuredAnalysisEngine.analyze(testChart, whenTested, AnalysisScope.YEAR, "").plain
        assertEquals(listOf("费用核对"), receipts.directions)
        val target = LocalDateTime.of(2024, 4, 18, 14, 30)
        val chart = GanZhiEngine.snapshot(LocalDateTime.of(1995, 1, 10, 23, 43), 0, target)
        val claim = StructuredAnalysisEngine.analyze(chart, target, AnalysisScope.YEAR, "").plain
        assertEquals(listOf("家庭收支"), claim.directions)
        assertNull(claim.matter)
        assertTrue(claim.reason.contains("流年甲辰与年柱甲戌的地支关系为冲"))
        assertFalse(claim.reason.contains("报销"))
    }

    @Test
    fun tiedForecastSurvivesSavingAndCannotBeScoredAsAHit() {
        val target = LocalDateTime.of(2031, 10, 25, 21, 20)
        val chart = chartWithTwoExamples()
        val read = StructuredAnalysisEngine.analyze(chart, target, AnalysisScope.HOUR, "")
        val saved = SavedForecast.capture(read, "2044-07-01", "2044-06-10")
        val archived = requireNotNull(SavedForecast.pending(saved.pendingEntry()))
        assertEquals(saved, archived)
        val outcome = StructuredCalibrationEngine.calibrate(archived, "只发生了其中一件", "", EventReview.HAPPENED, whenTested)
        assertEquals("两项并列，未判定", outcome.result)
        assertTrue(StructuredCalibrationEngine.history(outcome.memoryRaw, read.signature, read.period + 1, whenTested).reviews.isEmpty())
        val complete = ReadingRecords.complete(listOf(archived.pendingEntry()), archived, "原文", outcome)
        assertTrue("【并列推测】" in complete)
        assertTrue(archived.plain.alternatives.all { it in complete })
    }

    @Test
    fun oldPinnedPredictionsCanStillBeReviewedAndReplacedInPlace() {
        val read = StructuredAnalysisEngine.analyze(tiedChart(), whenTested, AnalysisScope.YEAR, "")
        val legacy = SavedForecast.capture(read, "2044-07-01", "2044-06-10").copy(
            plain = PlainReading(listOf("工作收支"), "提交一笔报销申请", "旧版依据", "old-rule"))
        val oldEntry = legacy.pendingEntry()
        assertTrue(oldEntry.startsWith("PRED1|"))
        val restored = requireNotNull(SavedForecast.pending(oldEntry))
        assertEquals(legacy, restored)
        val outcome = StructuredCalibrationEngine.calibrate(restored, "", "", EventReview.MISSED, whenTested)
        val entries = ReadingRecords.entries(ReadingRecords.complete(listOf(oldEntry), restored, "", outcome))
        assertEquals(1, entries.size)
        assertTrue("旧版依据" in entries.single())
        assertTrue("核对结果　没发生" in entries.single())
    }

    @Test
    fun nearestEarlierContactCanBeTheYearForAnHourlyReading() {
        val target = LocalDateTime.of(2029, 6, 9, 3, 10)
        val chart = GanZhiEngine.snapshot(LocalDateTime.of(1996, 5, 16, 1, 27), 1, target)
        val reading = StructuredAnalysisEngine.analyze(chart, target, AnalysisScope.HOUR, "").plain
        assertTrue("日常生活" in reading.directions)
        assertTrue("流时戊寅与日柱癸丑" in reading.reason)
        assertTrue("流年己酉也作用于日柱" in reading.reason)
    }

    @Test
    fun sameYearClashAndDayMasterCanHaveOppositeOutcomesOnTheSameSubject() {
        val target = LocalDateTime.of(2029, 6, 9, 3, 10)
        fun read(birth: String, gender: Int) = StructuredAnalysisEngine.analyze(
            GanZhiEngine.snapshot(LocalDateTime.parse(birth), gender, target), target, AnalysisScope.YEAR, "").plain
        val strong = read("1995-02-05T09:14", 0)
        val weak = read("1968-10-24T22:37", 0)
        for (reading in listOf(strong, weak)) {
            assertEquals(listOf("日常生活"), reading.directions)
            assertTrue(reading.reason.contains("流年己酉与日柱丁卯的地支关系为冲"))
            assertNull(reading.matter)
        }
        assertTrue(strong.reason.contains("日主偏强"))
        assertTrue(weak.reason.contains("日主偏弱"))
        assertEquals(Fortune.FAVORABLE, strong.outlooks.single().fortune)
        assertEquals(Fortune.ADVERSE, weak.outlooks.single().fortune)
    }

    @Test
    fun sameCurrentSymbolAndNatalChartCanPointToDifferentMattersThroughTheYear() {
        val natal = listOf("庚子", "辛丑", "壬寅", "癸卯")
        fun read(year: String) = StructuredAnalysisEngine.analyze(
            snapshot(year, listOf("辛未"), natal).copy(daYun = null), whenTested, AnalysisScope.MONTH, "").plain
        val study = read("庚子")
        val work = read("戊子")
        for (reading in listOf(study, work)) assertTrue("流月辛未与月柱辛丑的地支关系为冲＋刑" in reading.reason)
        assertEquals(listOf("考试或资格审核"), study.directions)
        assertEquals(listOf("工作审批"), work.directions)
        assertTrue("流年庚子也作用于月柱" in study.reason)
        assertTrue("流年戊子也作用于月柱" in work.reason)
    }

    @Test
    fun oneSidedChartKeepsTheSubjectWithoutInventingGoodOrBadFortune() {
        val natal = List(4) { "乙卯" }
        val read = StructuredAnalysisEngine.analyze(snapshot("辛酉", natalGanZhi = natal).copy(daYun = null),
            whenTested, AnalysisScope.YEAR, "").plain
        assertTrue(read.outlooks.all { it.fortune == Fortune.UNCLEAR })
        assertNull(NatalSupport.assess(snapshot("辛酉", natalGanZhi = natal)).strong)
    }

    @Test
    fun mixedOutlookShowsBothEffectsAndDoesNotMeanUnknown() {
        val target = LocalDateTime.of(2031, 10, 25, 21, 20)
        val chart = GanZhiEngine.snapshot(LocalDateTime.of(1981, 11, 10, 4, 14), 0, target)
        val forecast = StructuredAnalysisEngine.analyze(chart, target, AnalysisScope.YEAR, "").plain.outlooks.single()
        assertEquals(Fortune.MIXED, forecast.fortune)
        assertTrue(forecast.summary.contains("表达和作品方面较顺"))
        assertTrue(forecast.summary.contains("与人分工方面有阻碍"))
        assertTrue(forecast.note.contains("流年辛亥") && forecast.note.contains("原局木的根") && forecast.note.contains("原局水的根"))
    }

    @Test
    fun reviewCanConfirmSubjectAndRejectFortuneIndependentlyOfExamples() {
        val target = LocalDateTime.of(2031, 10, 25, 21, 20)
        val chart = GanZhiEngine.snapshot(LocalDateTime.of(2000, 6, 28, 11, 30), 0, target)
        val read = StructuredAnalysisEngine.analyze(chart, target, AnalysisScope.YEAR, "")
        val saved = SavedForecast.capture(read, "2031-10-25", "2030-12-01")
        val entry = saved.pendingEntry()
        assertTrue(entry.startsWith("PRED3|"))
        assertEquals(saved, SavedForecast.pending(entry))
        val review = StructuredCalibrationEngine.calibrate(saved, "", "", EventReview.HAPPENED, target,
            listOf(TopicReview("共同开支", true, ObservedOutcome.ADVERSE)))
        val text = ReadingRecords.complete(listOf(entry), saved, "", review)
        assertTrue(text.contains("【吉凶】偏吉"))
        assertTrue(text.contains("方向相符，吉凶不符（实际偏凶）"))
        assertEquals("未作具体预测", review.result)
        val wrongArea = StructuredCalibrationEngine.calibrate(saved, "", "", topics =
            listOf(TopicReview("共同开支", false, ObservedOutcome.FAVORABLE)))
        assertEquals(listOf("共同开支：方向不符"), wrongArea.topicResults)
    }

    @Test
    fun olderTwoExampleRecordRemainsReadableWithoutAddingAnOutlookInHindsight() {
        val read = StructuredAnalysisEngine.analyze(tiedChart(), whenTested, AnalysisScope.YEAR, "")
        val old = SavedForecast.capture(read, "2044-07-01", "2044-06-10").copy(
            plain = PlainReading(listOf("个人计划"), null, "旧依据", alternatives = listOf("准备材料", "整理账目"), limit = "两项并列"))
        val encoded = old.pendingEntry()
        assertTrue(encoded.startsWith("PRED2|"))
        val restored = requireNotNull(SavedForecast.pending(encoded))
        assertEquals(old, restored)
        assertEquals(encoded, restored.pendingEntry())
        assertFalse(restored.original().contains("【吉凶】"))
    }

    @Test
    fun identicalClashCanRemoveTheLastRootOrLeaveASecondRoot() {
        fun read(yearPillar: String): Pair<PathChange, PlainReading> {
            val chart = snapshot("辛酉", natalGanZhi = listOf(yearPillar, "壬申", "戊午", "丁卯")).copy(daYun = null)
            val read = StructuredAnalysisEngine.analyze(chart, whenTested, AnalysisScope.YEAR, "")
            val change = ChartDynamics.compare(chart, read.layers)
                .assess(chart.natal.last(), setOf("木"), "金", repeat = false, direct = true)
            return change to read.plain
        }
        val (only, first) = read("庚申")
        val (spare, second) = read("庚辰")
        assertEquals(ChangeSize.DEPENDENCY, only.size)
        assertEquals(ChangeSize.SUPPORT, spare.size)
        assertFalse(only.changes.single().grows)
        assertFalse(spare.changes.single().grows)
        assertTrue("唯一的根受损" in first.reason)
        assertTrue("能用的根在年柱辰" in second.reason)
    }

    @Test
    fun repeatingTheYearInTheMonthKeepsItsOutlookWithoutASecondLoss() {
        val chart = snapshot("辛酉", listOf("辛酉"), listOf("庚申", "壬申", "戊午", "乙卯")).copy(daYun = null)
        val year = StructuredAnalysisEngine.analyze(chart, whenTested, AnalysisScope.YEAR, "")
        val month = StructuredAnalysisEngine.analyze(chart, whenTested, AnalysisScope.MONTH, "")
        val change = ChartDynamics.compare(chart, month.layers)
            .assess(chart.natal.last(), setOf("木"), "金", repeat = true, direct = true)
        assertTrue(year.plain.reason.contains("唯一的根受损"))
        assertEquals(ChangeSize.CONTINUING, change.size)
        assertTrue(change.changes.isEmpty())
        assertEquals(year.plain.directions, month.plain.directions)
        assertEquals(year.plain.outlooks.map { it.fortune }, month.plain.outlooks.map { it.fortune })
        assertTrue(month.plain.reason.contains("原有判断延续"))
        assertNull(month.plain.matter)
    }

    @Test
    fun indirectChangeNeedsTheEarlierPeriodThatCarriesIt() {
        val target = LocalDateTime.of(2031, 10, 25, 21, 20)
        val chart = GanZhiEngine.snapshot(LocalDateTime.of(2007, 5, 20, 4, 6), 1, target)
        fun month(c: AnalysisSnapshot) = StructuredAnalysisEngine.analyze(c, target, AnalysisScope.MONTH, "")
        val read = month(chart)
        val current = read.layers.last()
        assertFalse(current.branchRelations.any { "年柱" in it.targetLabels })
        assertFalse(current.stemRelations.any { "年柱" in it.targetLabels && (it.directConflict || "天干合" in it.relation) })
        assertTrue("大运原先通过天干冲＋水克火作用于年柱" in read.plain.reason)
        assertTrue("制住原先能起作用的水" in read.plain.reason)
        val removed = month(chart.copy(daYun = null))
        assertFalse("原先通过天干冲＋水克火作用于年柱" in removed.plain.reason)
    }

    @Test
    fun oneAffectedFinancialRoleDoesNotIdentifyWhoPays() {
        val chart = snapshot("壬辰", listOf("癸亥"), listOf("丁亥", "己未", "壬辰", "丁卯")).copy(daYun = null)
        val read = StructuredAnalysisEngine.analyze(chart, whenTested, AnalysisScope.MONTH, "").plain
        assertEquals(listOf("钱款收支"), read.directions)
        assertEquals(Fortune.FAVORABLE, read.outlooks.single().fortune)
        assertTrue("年柱天干丁为正财" in read.reason)
        assertNull(read.matter)
        assertTrue(read.alternatives.isEmpty())
    }

    @Test
    fun anEarthClashShowsWhichSubjectsDependOnLosingTheHiddenWater() {
        fun read(dayPillar: String): PlainReading {
            val chart = snapshot("丙戌", natalGanZhi = listOf("庚午", "丙辰", dayPillar, "丁酉")).copy(daYun = null)
            return StructuredAnalysisEngine.analyze(chart, whenTested, AnalysisScope.YEAR, "").plain
        }
        val money = read("戊辰")
        val study = read("甲辰")
        val people = read("壬辰")
        assertTrue("推到钱款收支" in money.reason && "推到学习与培训" in money.reason)
        assertTrue("推到学习或办手续" in study.reason && "推到汇报与展示" in study.reason)
        assertTrue("推到人际往来" in people.reason && "推到工作上的收支" in people.reason)
        for (result in listOf(money, study, people)) {
            assertTrue(result.directions.isEmpty())
            assertEquals(Fortune.UNCLEAR, result.outlooks.single().fortune)
            assertEquals(result.reason, result.outlooks.single().summary)
            assertNull(result.matter)
            assertNull(result.ruleKey)
        }
    }

    @Test
    fun matchingSubjectsKeepOnlyTheOutlooksBothCalculationsSupport() {
        val shared = TopicOutlook("写作", Fortune.FAVORABLE, "依据相同")
        val first = PlainReading(listOf("写作", "费用"), null, "共同依据\n第一种理由", outlooks =
            listOf(shared, TopicOutlook("费用", Fortune.FAVORABLE, "一种取法")))
        val second = first.copy(reason = "共同依据\n第二种理由", outlooks =
            listOf(TopicOutlook("费用", Fortune.ADVERSE, "另一种取法"), shared))
        val reading = StructuredAnalysisEngine.compareEarthClashReadings(first, second, "丑未冲")
        assertEquals(first.directions, reading.directions)
        assertEquals(shared, reading.outlooks.first())
        assertEquals(Fortune.UNCLEAR, reading.outlooks.last().fortune)
        assertTrue("偏吉" in reading.outlooks.last().summary && "偏凶" in reading.outlooks.last().summary)
        assertTrue("共同依据" in reading.reason && "第一种理由" !in reading.reason)
    }

    @Test
    fun matchingOutlooksCannotConfirmAnExampleBasedOnDifferentRules() {
        val outlook = TopicOutlook("费用", Fortune.FAVORABLE, "相同依据")
        val first = PlainReading(listOf("费用"), "核对收据", "依据", "rule-a", outlooks = listOf(outlook))
        val other = first.copy(ruleKey = "rule-b")
        val reading = StructuredAnalysisEngine.compareEarthClashReadings(first, other, "丑未冲")
        assertEquals(first.outlooks, reading.outlooks)
        assertNull(reading.matter)
        assertNull(reading.ruleKey)
        assertEquals(first, StructuredAnalysisEngine.compareEarthClashReadings(first, first, "丑未冲"))
    }

    @Test
    fun aQuietOutcomeIsRecordedAndNeverScoresAsAFavorableOrMixedPrediction() {
        val read = StructuredAnalysisEngine.analyze(tiedChart(), whenTested, AnalysisScope.YEAR, "")
        val base = SavedForecast.capture(read, "2044", "2043")
        for (fortune in Fortune.entries) {
            val outlook = TopicOutlook("费用", fortune, "测试依据")
            val saved = base.copy(plain = PlainReading(listOf("费用"), null, "测试依据", outlooks = listOf(outlook)))
            val review = StructuredCalibrationEngine.calibrate(saved, "", "",
                topics = listOf(TopicReview("费用", true, ObservedOutcome.UNEVENTFUL)))
            val result = review.topicResults.single()
            assertTrue("实际平稳" in result)
            assertEquals(fortune != Fortune.UNCLEAR, "吉凶不符" in result)
            assertTrue("吉凶相符" !in result)
        }
    }

    @Test
    fun anIndependentEarlierRoleCanStillSupportAPaperworkExample() {
        val chart = snapshot("庚申", listOf("己未")).copy(daYun = null)
        val read = StructuredAnalysisEngine.analyze(chart, whenTested, AnalysisScope.MONTH, "").plain
        assertEquals(listOf("费用核对"), read.directions)
        assertEquals("核对一笔费用的凭据", read.matter)
        assertTrue("月柱天干乙为正印" in read.reason && "流年庚申也作用于月柱" in read.reason)
    }

    @Test
    fun theEarlierYearCanBlockTheSameIncomingStemWithoutCausingANewLoss() {
        fun change(year: String): PathChange {
            val chart = snapshot(year, listOf("甲子")).copy(daYun = null)
            val read = StructuredAnalysisEngine.analyze(chart, whenTested, AnalysisScope.MONTH, "")
            return ChartDynamics.compare(chart, read.layers).assess(chart.natal.last(), setOf("木"), "木", false, true)
        }
        val blocked = change("庚申")
        assertFalse(blocked.sourceActive)
        assertTrue("受流年庚制约" in blocked.basis)
        assertTrue(blocked.changes.isEmpty())
        assertTrue(change("戊辰").sourceActive)
    }

    @Test
    fun finerPeriodsAndPriorRuleKeysDoNotChangeTheNewForecast() {
        val chart = chartWithExample()
        val day = StructuredAnalysisEngine.analyze(chart, whenTested, AnalysisScope.DAY, "")
        val withHour = chart.copy(dynamic = chart.dynamic + pillar("流时", "壬子", chart.dayMaster))
        assertEquals(day.plain, StructuredAnalysisEngine.analyze(withHour, whenTested, AnalysisScope.DAY, "").plain)
        val key = requireNotNull(day.plain.ruleKey)
        assertTrue(key.startsWith("natal-v1:"))
        val old = SavedForecast.capture(day, "2044", "2043").copy(
            plain = day.plain.copy(ruleKey = key.replace("natal-v1:", "subject-v1:")))
        var memory = ""
        for (i in 1..2) memory = StructuredCalibrationEngine.calibrate(old.copy(period = day.period - i),
            "", memory, EventReview.MISSED, whenTested.minusDays(1)).memoryRaw
        assertEquals(day.plain, StructuredAnalysisEngine.analyze(chart, whenTested, AnalysisScope.DAY, memory).plain)
    }

    @Test
    fun aLostFunctionOutranksTwoOrdinaryRootGains() {
        val target = LocalDateTime.of(2031, 10, 25, 21, 20)
        val chart = GanZhiEngine.snapshot(LocalDateTime.of(1981, 9, 11, 4, 14), 0, target)
        val read = StructuredAnalysisEngine.analyze(chart, target, AnalysisScope.YEAR, "").plain
        assertEquals(listOf("钱款收支"), read.directions)
        assertTrue("制住原先能起作用的火" in read.reason)
        assertEquals(Fortune.ADVERSE, read.outlooks.single().fortune)
    }

    private fun shifts(chart: AnalysisSnapshot, scope: AnalysisScope): List<Transition> {
        val layers = StructuredAnalysisEngine.analyze(chart, whenTested, scope, "").layers
        return ChartDynamics.compare(chart, layers).transitions(chart, layers.last())
    }

    @Test
    fun aNewElementNeedsItsOwnBackingAndCannotReappearEachMonth() {
        val natal = listOf("壬子", "乙卯", "甲子", "癸亥")
        val c = snapshot("丙午", listOf("丙午"), natal).copy(daYun = null)
        assertTrue(shifts(c, AnalysisScope.YEAR).any { it.kind == Shift.NEW && it.gan == "丙" })
        assertFalse(shifts(c, AnalysisScope.MONTH).any { it.kind == Shift.NEW })
        val noRoot = snapshot("丙子", natalGanZhi = natal).copy(daYun = null)
        assertFalse(shifts(noRoot, AnalysisScope.YEAR).any { it.kind == Shift.NEW })
    }

    @Test
    fun emergenceChecksExactStemAndPreviousExposure() {
        val natal = listOf("庚子", "辛丑", "壬寅", "癸卯")
        val chart = snapshot("己巳", listOf("己酉"), natal).copy(daYun = null)
        assertTrue(shifts(chart, AnalysisScope.YEAR).any { it.kind == Shift.EMERGES && it.gan == "己" })
        assertFalse(shifts(chart, AnalysisScope.MONTH).any { it.kind == Shift.EMERGES })
        val other = snapshot("戊午", natalGanZhi = natal).copy(daYun = null)
        assertFalse(shifts(other, AnalysisScope.YEAR).any { it.kind == Shift.EMERGES })
    }

    @Test
    fun stemCombinationWithNewRootDiffersFromCombinationAlone() {
        val natal = listOf("丙午", "戊辰", "戊子", "乙卯")
        val both = snapshot("辛巳", natalGanZhi = natal).copy(daYun = null)
        val only = snapshot("辛酉", natalGanZhi = natal).copy(daYun = null)
        assertTrue(shifts(both, AnalysisScope.YEAR).any { it.kind == Shift.ROOT_CONTACT && it.bound && it.gan == "丙" })
        assertFalse(shifts(only, AnalysisScope.YEAR).any { it.kind == Shift.ROOT_CONTACT })
    }

    @Test
    fun activeOfficerAndOutputWithASealDoNotImplyAResult() {
        val chart = snapshot("丁亥", natalGanZhi = listOf("乙丑", "戊子", "丁未", "壬子")).copy(daYun = null)
        fun read(c: AnalysisSnapshot) = StructuredAnalysisEngine.analyze(c, whenTested, AnalysisScope.YEAR, "").plain
        val result = read(chart)
        assertEquals(listOf("工作或学业考核"), result.directions)
        assertTrue("亥藏壬" in result.reason && "年柱乙为偏印" in result.reason)
        assertEquals(Fortune.UNCLEAR, result.outlooks.single().fortune)
        assertNull(result.matter)
        assertEquals(result, read(chart.copy(natal = chart.natal.reversed())))
        val noOutput = chart.copy(natal = chart.natal.map {
            if (it.label == "月柱") pillar("月柱", "庚子", chart.dayMaster) else it
        })
        assertFalse("伤官与正官同时" in read(noOutput).reason)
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
