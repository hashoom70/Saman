package ir.hashoom.saman

import ir.hashoom.saman.core.Jalali
import ir.hashoom.saman.core.JalaliDate
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class JalaliTest {
    private fun check(g: String, y: Int, m: Int, d: Int) {
        val epoch = LocalDate.parse(g).toEpochDay()
        assertEquals(JalaliDate(y, m, d), Jalali.fromEpochDay(epoch))
        assertEquals(epoch, Jalali.toEpochDay(y, m, d))
    }

    @Test fun knownDates() {
        check("2024-03-20", 1403, 1, 1)
        check("2025-03-20", 1403, 12, 30)
        check("2025-03-21", 1404, 1, 1)
        check("2026-03-21", 1405, 1, 1)
        check("2026-12-21", 1405, 9, 30)
        check("2026-12-22", 1405, 10, 1)
        check("2026-12-25", 1405, 10, 4)
    }

    @Test fun leapYears() {
        assertTrue(Jalali.isLeap(1399))
        assertTrue(Jalali.isLeap(1403))
        assertFalse(Jalali.isLeap(1404))
        assertTrue(Jalali.isLeap(1408))
    }

    @Test fun everyDayRoundTripsAndIsContiguous() {
        var previous = Jalali.fromEpochDay(LocalDate.of(1990, 1, 1).toEpochDay() - 1)
        for (day in LocalDate.of(1990, 1, 1).toEpochDay()..LocalDate.of(2080, 1, 1).toEpochDay()) {
            val date = Jalali.fromEpochDay(day)
            assertEquals(day, date.toEpochDay())
            val expected = when {
                previous.day < Jalali.monthLength(previous.year, previous.month) -> previous.copy(day = previous.day + 1)
                previous.month < 12 -> JalaliDate(previous.year, previous.month + 1, 1)
                else -> JalaliDate(previous.year + 1, 1, 1)
            }
            assertEquals(expected, date)
            previous = date
        }
    }

    @Test fun saturdayIsFirstColumn() {
        assertEquals(0, Jalali.weekColumn(LocalDate.of(2026, 12, 26).toEpochDay()))
        assertEquals(6, Jalali.weekColumn(LocalDate.of(2026, 12, 25).toEpochDay()))
    }
}
