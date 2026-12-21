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

/** 일일 한도의 설정 변경 규칙. */
object LimitRules {
    /**
     * 한도감소변경은 즉시 적용하고 예약을 지운다. 한도증가변경은 다음 사용일부터로 예약한다.
     * 현재 값과 같으면 예약만 지운다. 현재 값은 적용 시각이 지난 예약을 반영한 값이다.
     */
    fun change(state: LimitState, requested: Duration, now: Instant, zone: ZoneId): LimitState {
        val current = resolve(state, now).current
        val value = requested.coerceIn(Config.MIN_LIMIT, Config.MAX_LIMIT)
        return if (value > current) {
            LimitState(current, PendingLimit(value, UsageDay.at(now, zone).end))
        } else {
            LimitState(value, null)
        }
    }

    /** 적용 시각이 된 예약을 현재 값으로 올린다. */
    fun resolve(state: LimitState, now: Instant): LimitState {
        val pending = state.pending ?: return state
        return if (now >= pending.effectiveFrom) LimitState(pending.value, null) else state
    }

    fun cancelPending(state: LimitState): LimitState = state.copy(pending = null)
}
