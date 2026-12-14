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
        assertTrue(reading.plain.prediction.isNotBlank())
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

    private fun tiedChart() = snapshot("丙辰", natalGanZhi = listOf("甲寅", "丙戌", "甲寅", "丙戌")).copy(daYun = null)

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

    private fun chartWithExample() = snapshot("庚申", listOf("辛酉", "辛未"))

    private fun chartWithTwoExamples() = snapshot("丙子", listOf("庚申", "乙卯", "癸酉"),
        listOf("戊辰", "戊辰", "己亥", "乙酉")).copy(daYun = null)

    @Test
    fun reviewMatchesOnlyWhatWasShownEvenWhenEventWordsOverlap() {
        val read = StructuredAnalysisEngine.analyze(chartWithExample(), whenTested, AnalysisScope.DAY, "")
        val saved = SavedForecast.capture(read, "2044-07-01", "2044-06-10").copy(plain = oldExample())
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
        val saved = SavedForecast.capture(read, "2044-07-01", "2044-06-10").copy(plain = oldExample())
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
        assertEquals(read.plain, StructuredAnalysisEngine.analyze(chartWithExample(), whenTested, AnalysisScope.DAY, memory).plain)
        add(period - 2, EventReview.MISSED)
        assertTrue(past().repeatedMiss(key))
        assertEquals(read.plain, StructuredAnalysisEngine.analyze(chartWithExample(), whenTested, AnalysisScope.DAY, memory).plain)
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
        val saved = SavedForecast.capture(read, "2044-07-01 12:00", "2044-06-10 14:36").copy(plain = oldExample())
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
    fun incompleteTimeLayersNeverSubstituteABroaderReading() {
        val onlyYear = snapshot("己未")
        val missing = StructuredAnalysisEngine.analyze(onlyYear, whenTested, AnalysisScope.MONTH, "").plain
        assertNull(missing.matter)
        assertTrue(missing.reason.contains("缺少流月"))
    }

    @Test
    fun tiedForecastSurvivesSavingAndCannotBeScoredAsAHit() {
        val target = LocalDateTime.of(2031, 10, 25, 21, 20)
        val chart = chartWithTwoExamples()
        val read = StructuredAnalysisEngine.analyze(chart, target, AnalysisScope.HOUR, "")
        val saved = SavedForecast.capture(read, "2044-07-01", "2044-06-10").copy(plain = PlainReading(listOf("工作"), null, "旧推测", alternatives = listOf("汇报", "修改")))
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
    fun reviewCanConfirmSubjectAndRejectFortuneIndependentlyOfExamples() {
        val target = LocalDateTime.of(2031, 10, 25, 21, 20)
        val chart = GanZhiEngine.snapshot(LocalDateTime.of(2000, 6, 28, 11, 30), 0, target)
        val read = StructuredAnalysisEngine.analyze(chart, target, AnalysisScope.YEAR, "")
        val saved = SavedForecast.capture(read, "2031-10-25", "2030-12-01").copy(plain =
            PlainReading(listOf("共同开支"), null, "旧判断", outlooks = listOf(TopicOutlook("共同开支", Fortune.FAVORABLE, "旧依据"))))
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

    private fun oldExample() = PlainReading(listOf("汇报"), "参加汇报", "旧判断", "natal-v1:old")

    @Test
    fun mediationRequiresTheEarlierEndpointAndAnActiveBridge() {
        val t = LocalDateTime.of(2024, 1, 23, 13, 25)
        val c = GanZhiEngine.snapshot(LocalDateTime.of(1970, 5, 11, 6, 0), 0, t)
        fun year(chart: AnalysisSnapshot) = StructuredAnalysisEngine.analyze(chart, t, AnalysisScope.YEAR, "").plain
        val result = year(c)
        assertTrue("金生水、水生木的通路本期接通" in result.reason)
        assertTrue("逐一移去大运乙亥" in result.reason)
        assertEquals(Fortune.FAVORABLE, result.outlooks.single().fortune)
        assertFalse("通路本期接通" in year(c.copy(daYun = null)).reason)
        assertFalse("通路本期接通" in year(c.copy(dynamic = listOf(pillar("流年", "丁卯", c.dayMaster)))).reason)
    }

    @Test
    fun concreteActionRequiresTwoChangesAndOnlyPastFeedbackCanSuppressIt() {
        val t = LocalDateTime.of(2024, 1, 23, 13, 25).plusDays(85).plusHours(5)
        val c = GanZhiEngine.snapshot(LocalDateTime.of(1970, 5, 11, 6, 0).plusDays(685).plusHours(5), 1, t)
        fun predict(memory: String) = StructuredAnalysisEngine.analyze(c, t, AnalysisScope.DAY, memory)
        val r = predict("")
        val s = SavedForecast.capture(r, "测试", "测试")
        assertNotNull(s.plain.matter)
        assertTrue("生扶接通" in s.plain.reason && "木根由" in s.plain.reason)
        fun miss(delta: Long, memory: String, at: LocalDateTime) =
            StructuredCalibrationEngine.calibrate(s.copy(period = s.period - delta), "", memory, EventReview.MISSED, at).memoryRaw
        val once = miss(1, "", t.minusDays(1))
        assertEquals(r.plain, predict(miss(2, once, t.plusDays(1))).plain)
        val twice = predict(miss(2, once, t.minusDays(1))).plain
        assertNull(twice.matter)
        assertEquals(r.plain.outlooks, twice.outlooks)
    }

    @Test
    fun blockedRootsDoNotCountAsNewSourcesAndPeriodsDoNotReusePriorThemes() {
        val c = snapshot("庚申", listOf("庚申"), listOf("甲寅","丙寅","戊午","辛酉")).copy(daYun = null)
        val m = read(c, AnalysisScope.MONTH).plain
        assertTrue(m.directions.isEmpty())
        assertNull(m.ruleKey)
    }
    private fun read(c: AnalysisSnapshot, scope: AnalysisScope = AnalysisScope.YEAR) =
        StructuredAnalysisEngine.analyze(c, whenTested, scope, "")

    @Test
    fun repeatedBranchDoesNotManufactureAnotherRootOrEvent() {
        val c = snapshot("庚申", listOf("庚申")).copy(daYun = null)
        val month = read(c, AnalysisScope.MONTH).plain
        assertNull(month.matter)
        assertTrue(month.directions.isEmpty())
        assertTrue("未改变" in month.reason)
    }

    @Test
    fun additionOfFinerPeriodsCannotAlterBroaderEvidence() {
        val a = snapshot("甲辰", listOf("丙寅"))
        val b = snapshot("甲辰", listOf("丙寅", "乙酉", "癸未"))
        for (scope in listOf(AnalysisScope.YEAR, AnalysisScope.MONTH)) {
            assertEquals(read(a, scope), read(b, scope))
        }
    }

    @Test
    fun firstRootAndLastRootAreDifferentFromReinforcement() {
        fun force(first: String): ForceState {
            val c = snapshot("辛酉", natalGanZhi = listOf(first, "壬申", "戊午", "丁卯"))
            return ForceState((c.natal + c.dynamic).map { Site(it.label, it.gan, it.zhi, it.hiddenGan, it.label != "流年") })
        }
        assertTrue(force("庚申").rootKeys("木").isEmpty())
        assertEquals(setOf("年柱"), force("庚辰").rootKeys("木"))
    }

    @Test
    fun identicalElementWithDifferentPolarityIsNotTheSameEmergence() {
        val natal = listOf("庚子", "辛丑", "壬寅", "癸卯")
        fun year(y: String) = read(snapshot(y, natalGanZhi = natal).copy(daYun = null)).plain
        assertTrue("月柱丑所藏的己本期首次透出" in year("己巳").reason)
        assertFalse("月柱丑所藏的戊" in year("戊午").reason)
    }

    @Test
    fun newElementWithoutDirectClashCanEnter() {
        val c = snapshot("丙午", natalGanZhi = listOf("壬子", "乙卯", "甲子", "癸亥")).copy(daYun = null)
        assertTrue("此前全局无火" in read(c).plain.reason)
    }

    @Test
    fun rootWithCombinationAndRestraintIsNotAConfirmedResult() {
        val c = snapshot("丁亥", natalGanZhi = listOf("乙丑", "戊子", "丁未", "壬子")).copy(daYun = null)
        val p = read(c).plain
        assertTrue("同时亥为时柱壬添根" in p.reason)
        assertEquals(Fortune.UNCLEAR, p.outlooks.single().fortune)
        assertNull(p.matter)
        assertEquals(p, read(c.copy(natal = c.natal.reversed())).plain)
    }

    @Test
    fun compareAlternativeEarthRootsWithoutAssumingConversion() {
        val sites = listOf(Site("年柱","丙","午",listOf("丁","己"),true),
            Site("月柱","己","丑",listOf("己","癸","辛"),true),
            Site("日柱","戊","戌",listOf("戊","辛","丁"),true),
            Site("时柱","庚","申",listOf("庚","壬","戊"),true),
            Site("流年","丁","未",listOf("己","丁","乙"),false))
        assertTrue("月柱" in ForceState(sites, true).rootKeys("水"))
        assertFalse("月柱" in ForceState(sites, false).rootKeys("水"))
    }

    @Test
    fun auditRejectsRetrospectiveAndEarlyReviewsAndDeduplicates() {
        val c = snapshot("壬申", listOf("丙午","辛巳"))
        val r = read(c, AnalysisScope.DAY)
        val saved = SavedForecast.capture(r, "2044-07-01 12:00", "2044-06-30 20:00").copy(plain =
            PlainReading(listOf("工作"), null, "测试", outlooks = listOf(TopicOutlook("工作", Fortune.FAVORABLE, "测试"))))
        val checks = listOf(TopicReview("工作", true, ObservedOutcome.UNEVENTFUL))
        val later = whenTested.plusDays(1)
        assertNull(ForecastAudit.row(saved.copy(savedAt = "2044-07-01 00:00"), later, checks, null))
        assertNull(ForecastAudit.row(saved, whenTested, checks, null))
        val row = requireNotNull(ForecastAudit.row(saved, later, checks, null))
        val report = ForecastAudit.summary(row + "\n" + row, r.signature, r.period+1, later)
        assertTrue("方向相符 1/1" in report && "顺逆相符 0/1" in report)
        assertFalse("1/1" in ForecastAudit.summary(row, r.signature, r.period+1, whenTested))
        assertFalse("1/1" in ForecastAudit.summary(row, r.signature, r.period, later))
        assertFalse("1/1" in ForecastAudit.summary(row, r.signature.replace("scope=DAY","scope=YEAR"), r.period+1, later))
    }

    @Test
    fun roundTripAndOrderInvarianceAcrossAllScopes() {
        for (i in 0..19) {
            val t = whenTested.plusDays(i * 17L)
            val c = GanZhiEngine.snapshot(LocalDateTime.of(1980, 5, 3, 8, 0).plusDays(i * 137L), i%2, t)
            for (scope in AnalysisScope.entries) {
                val r = StructuredAnalysisEngine.analyze(c, t, scope, "")
                val rev = StructuredAnalysisEngine.analyze(c.copy(natal = c.natal.reversed()), t, scope, "")
                assertEquals(r.plain, rev.plain)
                assertEquals(r.signature, rev.signature)
                assertEquals(r.plain.directions.distinct(), r.plain.directions)
                assertTrue(r.plain.outlooks.size in 1..2)
                val s = SavedForecast.capture(r, "2044", "2043")
                assertEquals(s, SavedForecast.pending(s.pendingEntry()))
            }
        }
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

    @Test
    fun combiningAndClashingWithTheSameRootDoNotCollapseToOneReading() {
        val pillars = listOf("乙丑", "戊子", "丁未", "壬子")
        fun forecast(y: String) = read(snapshot(y, natalGanZhi = pillars).copy(daYun = null)).plain
        val join = forecast("丁亥")
        val clash = forecast("丙申")
        assertTrue("时柱壬子干合" in join.reason)
        assertTrue("时柱壬子干冲" in clash.reason)
        assertNotEquals(join.directions, clash.directions)
    }

    @Test
    fun monthComparisonDoesNotStackTwoMonthsOrReadFutureLayers() {
        val at = LocalDateTime.of(2032, 5, 20, 14, 30)
        val c = GanZhiEngine.snapshot(LocalDateTime.of(1983, 5, 12, 13, 20), 1, at)
        fun calc(chart: AnalysisSnapshot) = StructuredAnalysisEngine.analyze(chart, at, AnalysisScope.MONTH, "")
        val current = calc(c)
        assertEquals(1, current.layers.count { it.label == "流月" })
        assertEquals(current, calc(c.copy(dynamic = c.dynamic.take(2))))
    }

    @Test
    fun natalWorkDoesNotDependOnLuckDatesIdentityOrFeedback() {
        val natal = listOf("庚申","壬子","甲寅","丙午")
        val c = snapshot("乙酉", natalGanZhi = natal)
        val original = read(c).work
        val different = c.copy(gender = 0, natal = c.natal.reversed(), daYun = DaYunView("丙寅", 1990, 1999, 1, 10))
        val later = StructuredAnalysisEngine.analyze(different, whenTested.plusYears(20), AnalysisScope.YEAR, "职业：教师").work
        assertEquals(original.natal, later.natal)
        assertEquals(original.evidence, later.evidence)
        assertTrue("官杀" in original.evidence && "印" in original.evidence)
        assertNotEquals(original.luck, later.luck)
        assertFalse(listOf("学生","求学","就业","转型","退休","入职").any { it in later.luck })
    }

    @Test
    fun dayStemCannotSupplyItsOwnProfession() {
        val c = snapshot("甲子", natalGanZhi = listOf("戊辰","戊午","甲寅","戊辰")).copy(daYun = null)
        val work = read(c).work
        assertTrue("职业方向未定" in work.natal)
        assertFalse("日柱甲为比劫" in work.evidence)
        assertTrue("尚未起运" in work.luck)
    }

    @Test
    fun luckCannotSetTheLifeStageAndFinerPeriodsCannotRewriteEarlierLayers() {
        val c = snapshot("丙寅", listOf("甲申","戊午","庚午"))
        val a = read(c)
        val b = read(c, AnalysisScope.MONTH)
        val h = read(c, AnalysisScope.HOUR)
        assertNull(a.work.month)
        assertNotNull(b.work.month)
        assertEquals(a.work, b.work.copy(month = null))
        assertEquals(b.work, h.work)
        val changeAge = c.copy(daYun = c.daYun!!.copy(startAge = 60, endAge = 69))
        assertEquals(a.work, read(changeAge).work)
        val saved = SavedForecast.capture(b, "2044", "2043")
        assertEquals(saved, SavedForecast.pending(saved.pendingEntry()))
        assertTrue(b.work.report() in saved.original())
    }

    @Test
    fun aLaterYearMayBringAnAlternativeWithoutBackfillingNatalWork() {
        val c = snapshot("庚申", natalGanZhi = listOf("壬子","壬子","甲寅","壬子")).copy(daYun = null)
        val work = read(c).work
        assertTrue("职业方向未定" in work.natal)
        assertTrue("重资质与规范" in work.year)
        assertFalse("重资质与规范" in work.natal)
    }

    @Test
    fun repeatedSupportIsNotAnIndependentWorkEvent() {
        val natal = listOf("庚申", "壬子", "甲寅", "甲寅")
        val c = snapshot("壬子", listOf("壬子"), natal).copy(daYun = null)
        val reading = read(c, AnalysisScope.MONTH).work
        assertTrue("重资质与规范" in reading.natal)
        assertFalse("审核" in requireNotNull(reading.month))
    }

    @Test
    fun natalHypothesesAreStableAcrossSolarYearsAndDecades() {
        for (i in 0L..9L) {
            val birth = LocalDateTime.of(1976, 4, 8, 10, 20).plusDays(311L * i)
            val paths = listOf(2000, 2013, 2034).map { year ->
                val t = LocalDateTime.of(year, 4, 12, 0, 0)
                val snapshot = GanZhiEngine.snapshot(birth, (i % 2).toInt(), t)
                StructuredAnalysisEngine.analyze(snapshot, t, AnalysisScope.MONTH, "").work
            }
            assertEquals(1, paths.map { it.natal to it.evidence }.distinct().size)
            assertTrue(paths.map { it.luck }.distinct().size > 1)
        }
    }

    @Test
    fun natalProfileKeepsBirthAndPeriodEvidenceSeparate() {
        val c = snapshot("癸未", listOf("乙丑"))
        val p = NatalInterpreter.assess(c.natal, c.gender)
        assertEquals(16, p.items.map { it.title }.distinct().size)
        assertEquals(4, p.items.groupBy { it.group }.size)
        assertTrue(p.items.all { it.reading.isNotBlank() && it.evidence.isNotBlank() })
        assertEquals(p, NatalInterpreter.assess(c.natal.reversed(), c.gender))
        assertEquals(read(c).work.natal, p.items.single { it.title == "职业倾向" }.reading)
        assertTrue(p.items.none { "流年" in it.evidence || "大运" in it.evidence })
    }

    @Test
    fun luIsNotInferredFromPeerMainQi() {
        for ((stem, branch) in "甲乙丙丁戊己庚辛壬癸".zip("寅卯巳午巳午申酉亥子")) {
            assertEquals(branch.toString(), NatalInterpreter.lu(stem.toString()))
        }
        fun form(month: String): String {
            val c = snapshot("甲申", natalGanZhi = listOf("壬子", month, "己巳", "辛未"))
            return NatalInterpreter.assess(c.natal, c.gender).items.single { it.title == "格局" }.reading
        }
        assertTrue("杂气" in form("癸丑"))
        assertFalse("建禄" in form("癸丑"))
        assertTrue("建禄" in form("丙午"))
    }

    @Test
    fun blossomReferencesRemainSeparateFromPartnerIndicators() {
        for ((branches, flower) in mapOf("申子辰" to "酉","亥卯未" to "子","寅午戌" to "卯","巳酉丑" to "午")) {
            for (branch in branches) assertEquals(flower, NatalInterpreter.blossom(branch.toString()))
        }
        val c = snapshot("甲辰", natalGanZhi = listOf("庚申","乙酉","壬辰","己酉"))
        val m = NatalInterpreter.assess(c.natal, 1).items.associateBy { it.title }
        val f = NatalInterpreter.assess(c.natal, 0).items.associateBy { it.title }
        assertEquals(m["桃花"], f["桃花"])
        assertTrue("月柱、时柱" in m.getValue("桃花").reading)
        assertNotEquals(m["爱情与择偶"], f["爱情与择偶"])
        assertNotEquals(m["子女与养育"], f["子女与养育"])
        assertEquals(m["个人经济"], f["个人经济"])
    }

    @Test
    fun laterWealthAloneCannotProveFamilyAssets() {
        val c = snapshot("甲辰", natalGanZhi = listOf("甲寅","丙午","甲子","戊辰"))
        val items = NatalInterpreter.assess(c.natal, 0).items.associateBy { it.title }
        assertTrue("家境高低未定" in items.getValue("家境与物质支持").reading)
        assertTrue("时柱戊" in items.getValue("个人经济").evidence)
    }

    @Test
    fun sameVisibleRolesWithDifferentPositionsChangeTheBridge() {
        fun get(year: String, month: String): NatalItem {
            val c = snapshot("甲子", natalGanZhi = listOf(year,month,"甲子","壬子"))
            return NatalInterpreter.assess(c.natal, 0).items.single { it.title == "全局生克" }
        }
        val middle = get("戊辰","庚申")
        val outside = get("庚辰","戊申")
        assertTrue(middle.toString(), "财生官杀再生印" in middle.reading)
        assertFalse("财生官杀再生印" in outside.reading)
        assertTrue("隔位" in outside.evidence)
    }

    @Test
    fun partnerNearAndDistantCombinationsAreSeparate() {
        fun get(year: String, month: String): NatalItem {
            val c = snapshot("甲子", natalGanZhi = listOf(year,month,"己丑","丁卯"))
            return NatalInterpreter.assess(c.natal,0).items.single { it.title == "爱情与择偶" }
        }
        val near = get("丙寅","甲寅")
        val far = get("甲寅","丙寅")
        assertTrue(near.toString(), "近合" in near.reading)
        assertTrue(far.toString(), "隔位" in far.reading)
    }

    @Test
    fun firstMonthlyWorkSignalDoesNotRewriteYearOrBirth() {
        val c = snapshot("壬子", listOf("庚申"), listOf("壬子","壬子","甲寅","壬子")).copy(daYun = null)
        val annual = read(c).work
        val monthly = read(c, AnalysisScope.MONTH).work
        assertEquals(annual, monthly.copy(month = null))
        assertTrue(monthly.toString(), "重资质与规范" in requireNotNull(monthly.month))
    }

    @Test
    fun familyAvailabilityAndDisruptionAreDistinct() {
        fun family(date: String): String {
            val b = LocalDateTime.parse(date)
            val c = GanZhiEngine.snapshot(b, 0, b)
            return NatalInterpreter.assess(c.natal,0).items.single { it.title == "家境与物质支持" }.reading
        }
        val clash = family("1987-09-18T05:00")
        val other = family("1997-02-01T04:00")
        assertTrue(clash, "逢冲" in clash)
        assertNotEquals(clash, other)
    }
}
