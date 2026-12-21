package app.phonelimit.text

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

internal fun formatDuration(d: Duration): String = "${d.toHours()}시간 ${d.toMinutesPart()}분"

internal fun formatTime(t: Instant, zone: ZoneId): String = TIME_FORMAT.format(t.atZone(zone))

/** 예약은 다음 사용일의 시작에 적용되므로 오늘 아니면 내일이다. [today]는 [zone]의 날짜다. */
internal fun formatDayAndTime(t: Instant, today: LocalDate, zone: ZoneId): String {
    val day = if (t.atZone(zone).toLocalDate() == today) "오늘" else "내일"
    return "$day ${formatTime(t, zone)}"
}

private val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
