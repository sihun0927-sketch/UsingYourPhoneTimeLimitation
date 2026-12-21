package app.phonelimit.core

import java.time.Duration
import java.time.Instant
import java.time.temporal.ChronoUnit

/** 이번 사용일을 화면에 어떻게 보일지. 담는 시간은 보이는 그대로 분 단위로 맞춰져 있다. */
sealed interface UsageDayStatus {
    /** 판단이 아직 없다. */
    data object Checking : UsageDayStatus

    /** 차단이 아니고 사용 시간을 모른다. */
    data object Unknown : UsageDayStatus

    /** 차단이 아니고 사용 시간을 안다. */
    data class Counting(val usage: Duration, val remaining: Duration) : UsageDayStatus

    /** 차단 중이다. [until]에 풀린다. 남은 시간은 항상 0이라 담지 않는다. */
    data class Blocked(val usage: Duration, val until: Instant) : UsageDayStatus

    companion object {
        /** [state]는 마지막 판단이고, 판단이 아직 없으면 `null`이다. 사용 시간은 분으로 내리고 남은 시간은 분으로 올린다. */
        fun of(state: EngineState?): UsageDayStatus = when {
            state == null -> Checking
            state.blocked -> Blocked(
                usage = checkNotNull(state.usage) { "차단 중이면 사용 시간이 있다" }.floorToMinutes(),
                until = state.day.end,
            )
            state.usage == null || state.remaining == null -> Unknown
            else -> Counting(state.usage.floorToMinutes(), state.remaining.ceilToMinutes())
        }

        private fun Duration.floorToMinutes(): Duration = truncatedTo(ChronoUnit.MINUTES)
    }
}
