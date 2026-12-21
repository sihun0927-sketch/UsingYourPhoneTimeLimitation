package app.phonelimit.data

import app.phonelimit.core.Config
import app.phonelimit.core.ExemptChange
import app.phonelimit.core.ExemptRules
import app.phonelimit.core.LimitRules
import app.phonelimit.core.LimitState
import app.phonelimit.core.SettingsStore
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/** 화면이 설정을 바꾸는 창구. */
class SettingsRepository(
    private val store: SettingsStore,
    private val clock: () -> Instant,
    private val zone: () -> ZoneId,
) {
    /** 첫 설정의 값은 즉시 유효하다. 이미 마쳤으면 아무것도 하지 않는다. 다시 밟아 한도를 올릴 수 없어야 한다. */
    suspend fun completeOnboarding(limit: Duration, exempt: Set<String>) = store.update {
        if (it.onboarded) {
            it
        } else {
            it.copy(
                onboarded = true,
                limit = LimitState(limit, null),
                exemptChanges = listOf(ExemptChange(Instant.EPOCH, exempt)),
            )
        }
    }

    suspend fun changeLimit(requested: Duration) =
        updateLimit { LimitRules.change(it, requested, clock(), zone()) }

    /** 적용 시각이 지난 예약은 이미 현재 값이므로 취소되지 않는다. */
    suspend fun cancelPendingLimit() =
        updateLimit { LimitRules.cancelPending(LimitRules.resolve(it, clock())) }

    suspend fun addExempt(pkg: String) =
        updateExempt { ExemptRules.add(it, pkg, clock(), zone()) }

    suspend fun removeExempt(pkg: String) =
        updateExempt { ExemptRules.remove(it, pkg, clock()) }

    suspend fun cancelPendingExempt(pkg: String) =
        updateExempt { ExemptRules.cancelPendingAdd(it, pkg, clock()) }

    private suspend fun updateLimit(change: (LimitState) -> LimitState) =
        store.update { it.copy(limit = it.limit?.let(change)) }

    private suspend fun updateExempt(change: (List<ExemptChange>) -> List<ExemptChange>) =
        store.update { it.copy(exemptChanges = change(it.exemptChanges)) }
}

/** 첫 설정에서 제안하는 일일 한도. [average]를 모르면 [Config.DEFAULT_LIMIT]이다. */
fun suggestedLimit(average: Duration?): Duration {
    if (average == null) return Config.DEFAULT_LIMIT
    val minutes = (average.toMinutes() * Config.SUGGESTION_RATIO).toLong()
    return Duration.ofMinutes(minutes - minutes % Config.LIMIT_STEP_MINUTES)
        .coerceIn(Config.MIN_LIMIT, Config.MAX_LIMIT)
}
