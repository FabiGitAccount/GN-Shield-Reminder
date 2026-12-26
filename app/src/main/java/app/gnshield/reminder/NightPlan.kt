package app.gnshield.reminder

import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

/**
 * Reine Zeitlogik, ohne Android-Abhängigkeiten.
 *
 * Eine "Nacht" beginnt mit der ersten Erinnerung ([remindAt]) und dauert bis zur ersten
 * Erinnerung am Folgetag. Sie wird nach dem Datum ihres Beginns benannt, eine Bestätigung
 * um 00:30 zählt also für den Vorabend. Liegt [callAt] vor [remindAt], ist der Folgetag gemeint.
 */
data class NightPlan(
    val remindAt: LocalTime = LocalTime.of(22, 0),
    val callAt: LocalTime = LocalTime.of(23, 0),
    /** Abstand der Zwischenerinnerungen bis zum ersten Anruf, 0 = keine. */
    val remindEveryMinutes: Int = 30,
) {
    enum class Stage { DONE, REMIND, CALL }

    /** Zeit zwischen erster Erinnerung und erstem Anruf, auch über Mitternacht. */
    val lead: Duration
        get() = Duration.ofMinutes(
            Math.floorMod(Duration.between(remindAt, callAt).toMinutes(), 24 * 60L),
        )

    /** Fängt Vertipper ab: Ein Anruf "vor" der Erinnerung käme sonst erst fast einen Tag später. */
    val isValid: Boolean
        get() = lead >= Duration.ofMinutes(1) && lead <= MAX_LEAD

    fun night(now: ZonedDateTime): LocalDate {
        val today = now.toLocalDate()
        return if (now.toLocalTime() < remindAt) today.minusDays(1) else today
    }

    fun stage(now: ZonedDateTime, confirmed: LocalDate?): Stage {
        val night = night(now)
        return when {
            isConfirmed(night, confirmed) -> Stage.DONE
            now < firstCall(night, now) -> Stage.REMIND
            else -> Stage.CALL
        }
    }

    /** Nächster Zeitpunkt nach [now], an dem die App aktiv werden muss. */
    fun next(now: ZonedDateTime, confirmed: LocalDate?): ZonedDateTime {
        val night = night(now)
        val nextNight = night.plusDays(1).atTime(remindAt).atZone(now.zone)
        if (isConfirmed(night, confirmed)) return nextNight

        val firstCall = firstCall(night, now)
        if (now >= firstCall) return minOf(slotAfter(now, firstCall, CALL_EVERY_MINUTES), nextNight)
        if (remindEveryMinutes <= 0) return firstCall
        val firstReminder = night.atTime(remindAt).atZone(now.zone)
        return minOf(slotAfter(now, firstReminder, remindEveryMinutes.toLong()), firstCall)
    }

    private fun firstCall(night: LocalDate, now: ZonedDateTime): ZonedDateTime {
        val day = if (callAt <= remindAt) night.plusDays(1) else night
        return day.atTime(callAt).atZone(now.zone)
    }

    private fun slotAfter(now: ZonedDateTime, start: ZonedDateTime, every: Long): ZonedDateTime {
        val passed = Duration.between(start, now).toMinutes() / every
        return start.plusMinutes((passed + 1) * every)
    }

    // Die Folgenacht zählt mit, falls die Uhr nach dem Bestätigen zurückgestellt wird (Reise
    // nach Westen). Kein ">=": sonst bliebe die App nach einem falschen Datum lange stumm.
    private fun isConfirmed(night: LocalDate, confirmed: LocalDate?) =
        confirmed == night || confirmed == night.plusDays(1)

    companion object {
        /** Bewusst fest: Der Anruf soll sich nicht wegkonfigurieren lassen. */
        const val CALL_EVERY_MINUTES = 15L
        private val MAX_LEAD: Duration = Duration.ofHours(12)
    }
}
