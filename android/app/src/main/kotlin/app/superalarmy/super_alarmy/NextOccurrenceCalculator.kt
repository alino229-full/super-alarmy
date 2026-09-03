package app.superalarmy.super_alarmy

import app.superalarmy.super_alarmy.bridge.NativeAlarmRecord
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

object NextOccurrenceCalculator {
    fun compute(
        record: NativeAlarmRecord,
        afterMs: Long,
        zone: ZoneId = ZoneId.systemDefault(),
    ): Long? {
        val hour = record.hour.toInt()
        val minute = record.minute.toInt()
        // Aucune confiance aveugle dans la donnée stockée : `withHour` et `withMinute` lèvent
        // `DateTimeException` hors bornes, et cette fonction est appelée aux deux moments où une
        // exception coûte le plus cher — au démarrage du téléphone et à l'instant de sonner.
        // Un réveil indéchiffrable est un réveil sans prochaine occurrence, pas un plantage.
        if (hour !in 0..23 || minute !in 0..59) return null
        val days = record.weekdays.filter { it in 1L..7L }.toSet()
        if (days.isEmpty()) return null
        val after = Instant.ofEpochMilli(afterMs).atZone(zone)
        val base = after.truncatedTo(ChronoUnit.DAYS)
            .withHour(hour)
            .withMinute(minute)
        for (offset in 0..7) {
            val candidate: ZonedDateTime = base.plusDays(offset.toLong())
            val day = DayOfWeek.from(candidate).value.toLong()
            if (days.contains(day) && candidate.toInstant().toEpochMilli() > afterMs) {
                return candidate.toInstant().toEpochMilli()
            }
        }
        return null
    }
}
