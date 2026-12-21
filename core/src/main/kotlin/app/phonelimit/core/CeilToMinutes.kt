package app.phonelimit.core

import java.time.Duration
import java.time.temporal.ChronoUnit

/**
 * 분으로 올림한다. 남은 시간을 보여 줄 때 쓴다.
 * 사용 시간은 분으로 내려 보여 주므로 남은 시간은 올려야 둘의 합이 일일 한도와 맞고, 마지막 1분 동안 0분으로 보이지 않는다.
 */
fun Duration.ceilToMinutes(): Duration {
    val minutes = truncatedTo(ChronoUnit.MINUTES)
    return if (this > minutes) minutes.plusMinutes(1) else minutes
}
