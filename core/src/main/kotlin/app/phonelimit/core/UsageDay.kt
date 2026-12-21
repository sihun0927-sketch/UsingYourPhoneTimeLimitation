package app.phonelimit.core

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** 사용일. [start]는 [key] 날짜의 현지 초기화 시각이고, [end]는 다음 날짜의 현지 초기화 시각이라 이 사용일에 들지 않는다. */
data class UsageDay(val start: Instant, val end: Instant, val key: LocalDate) {
    fun next(zone: ZoneId): UsageDay = of(key.plusDays(1), zone)

    fun previous(zone: ZoneId): UsageDay = of(key.minusDays(1), zone)

    companion object {
        fun at(now: Instant, zone: ZoneId): UsageDay {
            val date = now.atZone(zone).toLocalDate()
            return of(if (now < resetAt(date, zone)) date.minusDays(1) else date, zone)
        }

        private fun of(key: LocalDate, zone: ZoneId) =
            UsageDay(resetAt(key, zone), resetAt(key.plusDays(1), zone), key)

        private fun resetAt(date: LocalDate, zone: ZoneId): Instant =
            date.atTime(Config.RESET_HOUR, 0).atZone(zone).toInstant()
    }
}
