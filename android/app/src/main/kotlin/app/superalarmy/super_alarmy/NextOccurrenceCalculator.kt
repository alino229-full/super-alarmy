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
        if (record.weekdays.isEmpty()) return null
        val after = Instant.ofEpochMilli(afterMs).atZone(zone)
        val base = after.truncatedTo(ChronoUnit.DAYS)
            .withHour(record.hour.toInt())
            .withMinute(record.minute.toInt())
        for (offset in 0..7) {
            val candidate: ZonedDateTime = base.plusDays(offset.toLong())
            val day = DayOfWeek.from(candidate).value.toLong()
            if (record.weekdays.contains(day) && candidate.toInstant().toEpochMilli() > afterMs) {
                return candidate.toInstant().toEpochMilli()
            }
        }
        return null
    }
}
