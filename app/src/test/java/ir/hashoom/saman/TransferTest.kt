package ir.hashoom.saman

import ir.hashoom.saman.core.Edit
import ir.hashoom.saman.core.Jalali
import ir.hashoom.saman.core.Period
import ir.hashoom.saman.core.Priority
import ir.hashoom.saman.core.Repeat
import ir.hashoom.saman.core.ReportTask
import ir.hashoom.saman.core.Transfer
import ir.hashoom.saman.core.report
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class TransferTest {
    private val zone = ZoneOffset.UTC

    @Test fun threeHundredTasksKeepTheirListsAndState() {
        val csv = "Title,List,Status,Due Date,Notes\n" + (1..300).joinToString("\n") {
            "کار $it,فهرست ${it % 7},${if (it % 3 == 0) "Completed" else "NotStarted"},2026-12-01,\"خط ۱\nخط ۲, \"\"نقل\"\"\""
        }
        val parsed = Transfer.parse(csv, "x.csv", zone)
        assertEquals(emptyList<String>(), parsed.errors)
        assertEquals(300, parsed.tasks.size)
        assertEquals(7, parsed.tasks.map { it.sourceList }.distinct().size)
        assertEquals(100, parsed.tasks.count { it.completedAt != null })
        assertEquals("خط ۱\nخط ۲, \"نقل\"", parsed.tasks[0].note)
        assertEquals(300, parsed.tasks.map { it.fingerprint }.distinct().size)
    }

    @Test fun badRowsAreReportedNotDropped() {
        val parsed = Transfer.parse("Title,Due Date\n,2026-01-01\nx,nonsense\ny,1405/10/04", "a.csv", zone)
        assertEquals(2, parsed.errors.size)
        assertEquals(Jalali.toEpochDay(1405, 10, 4), parsed.tasks.single().dueDay)
    }

    @Test fun graphShapedJson() {
        val json = """{"lists":[{"displayName":"Home","tasks":[{"id":"A1","title":"t","importance":"high",
            "status":"completed","completedDateTime":{"dateTime":"2026-12-01T10:00:00.0000000","timeZone":"UTC"},
            "dueDateTime":{"dateTime":"2026-12-02T00:00:00.0000000","timeZone":"UTC"},
            "body":{"content":"n"},"checklistItems":[{"displayName":"s","isChecked":true}]}]}]}"""
        val task = Transfer.parse(json, "a.json", zone).tasks.single()
        assertEquals("Home", task.sourceList)
        assertEquals("A1", task.sourceId)
        assertEquals(LocalDate.parse("2026-12-02").toEpochDay(), task.dueDay)
        assertNotNull(task.completedAt)
        assertEquals(true, task.important)
        assertEquals(Priority.UNPRIORITIZED, task.priority)
        assertEquals(listOf("s" to true), task.steps)
    }

    @Test fun csvCellsRoundTripAndAreNotFormulas() {
        val cell = Transfer.csvCell("=1+1")
        assertEquals("\"'=1+1\"", cell)
        assertEquals("=1+1", Transfer.parse("Title\n$cell", "a.csv", zone).tasks.single().title)
    }

    @Test fun suggestsOnlyWhenClear() {
        val lists = listOf("خریدها", "پروژه‌ها")
        assertEquals("خریدها", Transfer.suggestList("خرید نان", "", "Tasks", lists))
        assertNull(Transfer.suggestList("خرید برای پروژه", "", "Tasks", lists))
    }

    @Test fun monthlyRepeatFollowsJalaliMonths() {
        val start = Jalali.toEpochDay(1405, 6, 31)
        val mehr = Repeat.MONTHLY.next(start, 31)
        assertEquals(Jalali.toEpochDay(1405, 7, 30), mehr)
        assertEquals(Jalali.toEpochDay(1405, 8, 30), Repeat.MONTHLY.next(mehr, 31))
        assertEquals(Jalali.toEpochDay(1406, 1, 1), Repeat.DAILY.next(Jalali.toEpochDay(1405, 12, 29)))
    }

    @Test fun reportUsesPriorityAtCompletionAndMonthBoundaries() {
        val month = Period.of(Period.Kind.MONTH, Jalali.toEpochDay(1405, 9, 10))
        assertEquals(Jalali.toEpochDay(1405, 9, 30), month.end)
        val task = ReportTask(
            priority = Priority.NOT_IMPORTANT_URGENT, listId = 2,
            dueDay = month.end, completedAt = 100, completedDay = month.end,
            edits = listOf(Edit(200, "priority", "IMPORTANT_URGENT"), Edit(200, "list", "1")),
        )
        val late = task.copy(dueDay = month.end + 1, completedAt = null, completedDay = null)
        val result = report(listOf(task, late), month, today = month.end + 5, periodEndMillis = 150)
        val row = result.rows.first { it.priority == Priority.IMPORTANT_URGENT }
        assertEquals(1, row.total.planned)
        assertEquals(100, row.total.percent)
        assertEquals(setOf<Long?>(1L), row.byList.keys)
        assertEquals(1, result.rows.sumOf { it.total.planned })
    }
}
