@file:UseContextualSerialization(Duration::class, Instant::class)

package app.phonelimit.core

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseContextualSerialization

/** 예약된 한도증가변경. */
@Serializable
data class PendingLimit(val value: Duration, val effectiveFrom: Instant)

@Serializable
data class LimitState(val current: Duration, val pending: PendingLimit?)

/** 요청한 일일 한도가 무엇이 되는가. */
enum class LimitChange {
    /** 한도증가변경. 다음 사용일부터로 예약한다. */
    FROM_NEXT_DAY,

    /** 한도감소변경. 즉시 적용하고, 예약이 있으면 지운다. */
    IMMEDIATE,

    /** 지금의 일일 한도와 같아 예약만 지운다. */
    CANCEL_PENDING_ONLY,

    /** 지금의 일일 한도와 같고 예약도 없어 달라지는 것이 없다. */
    NONE,
}

/** 일일 한도의 설정 변경 규칙. */
internal object LimitRules {
    /** [state]에 [requested]를 요청하면 무엇이 되는지 정한다. [state]는 적용 시각이 지난 예약을 반영한 값이다. */
    fun classify(state: LimitState, requested: Duration): LimitChange {
        val value = inRange(requested)
        return when {
            value > state.current -> LimitChange.FROM_NEXT_DAY
            value < state.current -> LimitChange.IMMEDIATE
            state.pending != null -> LimitChange.CANCEL_PENDING_ONLY
            else -> LimitChange.NONE
        }
    }

    /** [classify]가 정한 대로 바꾼다. 적용 시각이 지난 예약은 먼저 현재 값으로 올린다. */
    fun change(state: LimitState, requested: Duration, now: Instant, zone: ZoneId): LimitState {
        val resolved = resolve(state, now)
        val value = inRange(requested)
        return when (classify(resolved, requested)) {
            LimitChange.FROM_NEXT_DAY -> resolved.copy(pending = PendingLimit(value, UsageDay.at(now, zone).end))
            LimitChange.IMMEDIATE -> LimitState(value, null)
            LimitChange.CANCEL_PENDING_ONLY -> cancelPending(resolved)
            LimitChange.NONE -> resolved
        }
    }

    /** 적용 시각이 된 예약을 현재 값으로 올린다. */
    fun resolve(state: LimitState, now: Instant): LimitState {
        val pending = state.pending ?: return state
        return if (now >= pending.effectiveFrom) LimitState(pending.value, null) else state
    }

    fun cancelPending(state: LimitState): LimitState = state.copy(pending = null)

    private fun inRange(requested: Duration): Duration = requested.coerceIn(Config.MIN_LIMIT, Config.MAX_LIMIT)
}
