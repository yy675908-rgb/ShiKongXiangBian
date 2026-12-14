package com.shikongxiangbian.app

import com.nlf.calendar.Solar
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CalendarBoundaryTest {
    private val birth = LocalDateTime.of(1987, 8, 20, 6, 40)
    private fun chart(at: LocalDateTime, sect: Int = 2) = GanZhiEngine.snapshot(birth, 1, at, sect)

    @Test
    fun switchesLuckAtTheCalculatedStartTimeAndTenthAnniversary() {
        val yun = Solar.fromYmdHms(1987, 8, 20, 6, 40, 0).lunar.eightChar.getYun(1, 2)
        val start = yun.startSolar
        val first = LocalDateTime.of(start.year, start.month, start.day, start.hour, start.minute, start.second)
        val periods = yun.getDaYun(3)
        assertNull(chart(first.minusMinutes(1)).daYun)
        assertEquals(periods[1].ganZhi, chart(first).daYun?.ganZhi)
        val second = first.plusYears(10)
        assertEquals(periods[1].ganZhi, chart(second.minusMinutes(1)).daYun?.ganZhi)
        assertEquals(periods[2].ganZhi, chart(second).daYun?.ganZhi)
    }

    @Test
    fun aSolarYearAndMonthKeepOneObservationAcrossNewYear() {
        val dec = LocalDateTime.of(2031, 12, 31, 12, 0)
        val jan = dec.plusDays(1)
        val feb = LocalDateTime.of(2032, 2, 8, 12, 0)
        fun index(at: LocalDateTime, scope: AnalysisScope) = GanZhiEngine.periodIndex(chart(at), at, scope)
        for (scope in listOf(AnalysisScope.YEAR, AnalysisScope.MONTH)) {
            assertEquals(index(dec, scope), index(jan, scope))
            assertNotEquals(index(jan, scope), index(feb, scope))
        }
    }

    @Test
    fun dayUsesTheSelectedLateZiRuleAndHourSpansMidnight() {
        val late = LocalDateTime.of(2032, 4, 2, 23, 10)
        val midnight = late.plusHours(1)
        fun index(at: LocalDateTime, scope: AnalysisScope, sect: Int) = GanZhiEngine.periodIndex(chart(at, sect), at, scope)
        assertEquals(index(late, AnalysisScope.DAY, 1), index(midnight, AnalysisScope.DAY, 1))
        assertNotEquals(index(late, AnalysisScope.DAY, 2), index(midnight, AnalysisScope.DAY, 2))
        assertEquals(index(late, AnalysisScope.HOUR, 2), index(midnight, AnalysisScope.HOUR, 2))
        assertNotEquals(index(late.minusHours(1), AnalysisScope.HOUR, 2), index(late, AnalysisScope.HOUR, 2))
    }

    @Test
    fun priorMonthIsMeasuredAtSolarBoundaryNotGregorianDate() {
        val jie = Solar.fromYmdHms(2031, 2, 16, 12, 0, 0).lunar.getPrevJie(false).solar
        val start = LocalDateTime.of(jie.year, jie.month, jie.day, jie.hour, jie.minute, jie.second)
        val prior = chart(start.minusSeconds(1))
        for (target in listOf(start, start.plusDays(20))) {
            val c = chart(target)
            val old = requireNotNull(GanZhiEngine.previousMonth(c, target))
            assertEquals(prior.dynamic.take(2), old.dynamic.take(2))
            assertNotEquals(c.dynamic.first().ganZhi, old.dynamic.first().ganZhi)
        }
        assertNull(GanZhiEngine.previousMonth(chart(birth), birth))
    }
}
