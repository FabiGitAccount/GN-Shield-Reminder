package app.gnshield.reminder

import app.gnshield.reminder.NightPlan.Stage
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class NightPlanTest {
    private val plan = NightPlan()
    private val evening = LocalDate.of(2026, 1, 10)
    private val before = evening.minusDays(1)

    private fun at(text: String): ZonedDateTime =
        LocalDateTime.parse(text).atZone(ZoneId.of("Europe/Berlin"))

    /** Alle Termine ab [start], bis [count] erreicht ist, als Uhrzeiten. */
    private fun times(plan: NightPlan, start: String, count: Int): List<String> =
        generateSequence(at(start)) { plan.next(it, before) }
            .take(count).map { it.toLocalTime().toString() }.toList()

    @Test
    fun `reminder comes at 22`() {
        assertEquals(Stage.DONE, plan.stage(at("2026-01-10T21:59:59"), before))
        assertEquals(at("2026-01-10T22:00"), plan.next(at("2026-01-10T21:59:59"), before))
        assertEquals(Stage.REMIND, plan.stage(at("2026-01-10T22:00"), before))
    }

    @Test
    fun `default evening reminds again at 2230 and calls from 23`() {
        assertEquals(
            listOf("22:00", "22:30", "23:00", "23:15", "23:30", "23:45", "00:00", "00:15"),
            times(plan, "2026-01-10T22:00", 8),
        )
        assertEquals(Stage.REMIND, plan.stage(at("2026-01-10T22:30"), before))
        assertEquals(Stage.CALL, plan.stage(at("2026-01-10T23:00"), before))
        assertEquals(at("2026-01-10T23:15"), plan.next(at("2026-01-10T23:14:59"), before))
    }

    @Test
    fun `interval of reminders is configurable but calls stay at 15 minutes`() {
        assertEquals(
            listOf("22:00", "22:20", "22:40", "23:00", "23:15"),
            times(plan.copy(remindEveryMinutes = 20), "2026-01-10T22:00", 5),
        )
        assertEquals(
            listOf("22:00", "22:45", "23:00", "23:15"),
            times(plan.copy(remindEveryMinutes = 45), "2026-01-10T22:00", 4),
        )
    }

    @Test
    fun `reminders in between can be switched off`() {
        assertEquals(
            listOf("22:00", "23:00", "23:15"),
            times(plan.copy(remindEveryMinutes = 0), "2026-01-10T22:00", 3),
        )
    }

    @Test
    fun `first call may be after midnight`() {
        val late = NightPlan(LocalTime.of(23, 30), LocalTime.of(0, 30), 30)
        assertEquals(
            listOf("23:30", "00:00", "00:30", "00:45"),
            times(late, "2026-01-10T23:30", 4),
        )
        assertEquals(Stage.REMIND, late.stage(at("2026-01-11T00:29"), before))
        assertEquals(Stage.CALL, late.stage(at("2026-01-11T00:30"), before))
        assertEquals(evening, late.night(at("2026-01-11T00:30")))
    }

    @Test
    fun `call must follow the reminder within 12 hours`() {
        assertTrue(plan.isValid)
        assertTrue(NightPlan(LocalTime.of(23, 30), LocalTime.of(0, 30)).isValid)
        assertFalse(NightPlan(LocalTime.of(22, 0), LocalTime.of(22, 0)).isValid)
        assertFalse(NightPlan(LocalTime.of(22, 0), LocalTime.of(21, 0)).isValid)
    }

    @Test
    fun `moving the reminder later after confirming stays quiet that evening`() {
        val later = NightPlan(LocalTime.of(22, 30), LocalTime.of(23, 30))
        assertEquals(Stage.DONE, later.stage(at("2026-01-10T22:10"), evening))
        assertEquals(Stage.DONE, later.stage(at("2026-01-10T22:30"), evening))
        assertEquals(at("2026-01-11T22:30"), later.next(at("2026-01-10T22:30"), evening))
    }

    @Test
    fun `calls continue after midnight`() {
        assertEquals(Stage.CALL, plan.stage(at("2026-01-11T00:20"), before))
        assertEquals(at("2026-01-11T00:00"), plan.next(at("2026-01-10T23:45"), before))
        assertEquals(at("2026-01-11T00:30"), plan.next(at("2026-01-11T00:20"), before))
    }

    @Test
    fun `confirming ends the night until next evening`() {
        assertEquals(Stage.DONE, plan.stage(at("2026-01-10T22:05"), evening))
        assertEquals(at("2026-01-11T22:00"), plan.next(at("2026-01-10T22:05"), evening))
        assertEquals(evening, plan.night(at("2026-01-11T00:30")))
        assertEquals(at("2026-01-11T22:00"), plan.next(at("2026-01-11T00:30"), evening))
    }

    @Test
    fun `unconfirmed night rolls into the next reminder`() {
        assertEquals(at("2026-01-11T22:00"), plan.next(at("2026-01-11T21:50"), before))
        assertEquals(Stage.REMIND, plan.stage(at("2026-01-11T22:00"), before))
    }

    @Test
    fun `clock moved back after confirming stays quiet`() {
        assertEquals(Stage.DONE, plan.stage(at("2026-01-10T21:10"), evening))
    }

    @Test
    fun `confirmation from a wrong future date does not mute the app`() {
        assertEquals(Stage.CALL, plan.stage(at("2026-01-10T23:00"), evening.plusYears(4)))
    }

    @Test
    fun `interval stays 15 minutes across daylight saving changes`() {
        for (start in listOf("2026-03-28T23:00", "2026-10-24T23:00")) {
            var now = at(start)
            repeat(24) {
                val next = plan.next(now, null)
                assertEquals(Duration.ofMinutes(15), Duration.between(now, next))
                now = next
            }
        }
    }
}
