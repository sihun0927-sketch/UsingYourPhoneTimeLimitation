@file:UseContextualSerialization(Duration::class, Instant::class, LocalDate::class)

package app.phonelimit.core

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.serialization.Serializable
import kotlinx.serialization.UseContextualSerialization

/** 끝난 사용일 하나의 사용 시간. */
@Serializable
data class DayRecord(val key: LocalDate, val usage: Duration)

/** 앱이 저장하는 값 전부. */
@Serializable
data class Persisted(
    val onboarded: Boolean = false,
    val limit: LimitState? = null,
    val exemptChanges: List<ExemptChange> = emptyList(),
    /** 지난 [Config.HISTORY_DAYS] 사용일의 기록. 오래된 것부터. */
    val history: List<DayRecord> = emptyList(),
    /** [firedDay]에 이미 낸 사전 경고. */
    val firedWarnings: Set<Int> = emptySet(),
    /** 사용일의 시작 시각. 시간대가 바뀌면 다른 사용일의 날짜가 같을 수 있어 날짜로 구분하지 않는다. */
    val firedDay: Instant? = null,
    /** 마지막으로 차단된 사용일의 시작 시각. */
    val lastBlockedDay: Instant? = null,
) {
    /** 첫 설정을 마쳤는가. 마치기 전에는 측정도 차단도 하지 않는다. */
    fun onboardingCompleted(): Boolean = onboarded && limit != null
}

interface SettingsStore {
    suspend fun load(): Persisted
    suspend fun update(transform: (Persisted) -> Persisted)
}

data class EngineState(
    val day: UsageDay,
    /**
     * [measuring]이 거짓이면 이번 사용일에 마지막으로 계산한 값이다. 그 값도 없으면,
     * 차단 중에는 [limit]이고 차단 중이 아니면 모른다는 뜻의 `null`이다.
     */
    val usage: Duration?,
    val limit: Duration,
    /** [usage]를 모르면 `null`이다. 차단 중이면 항상 0이라서, [usage]와 더해도 [limit]보다 작을 수 있다. */
    val remaining: Duration?,
    val blocked: Boolean,
    /** 지금 차단 화면을 덮어야 하는가. */
    val cover: Boolean,
    /** 지금 PiP 화면을 밀어내야 하는가. 참이면 [cover]는 거짓이다. */
    val pushOut: Boolean,
    /** 지금 낼 사전 경고의 시점(분). */
    val warningMinutes: Int?,
    /** 거짓이면 사용 기록을 읽지 못해 [usage]가 지금 값이 아니다. */
    val measuring: Boolean,
)

/** 지금 차단인지를 사용 기록과 저장된 설정으로 판단한다. */
class LimitEngine(
    private val store: SettingsStore,
    private val source: EventSource,
    private val roles: () -> SystemRoles,
    private val zone: () -> ZoneId,
) {
    private var currentDay: UsageDay? = null
    private var replay: Replay? = null

    /** [currentDay]에서 마지막으로 계산한 사용 시간. */
    private var lastUsage: Duration? = null

    /** 밀어내라고 마지막으로 판단한 때와 그 앱. 권한이 없어 실제로는 밀어내지 못했을 수 있다. */
    private var lastPushOut: PushOut? = null

    /** 첫 설정 전이면 `null`이다. */
    suspend fun tick(now: Instant): EngineState? {
        var saved = store.load()
        if (!saved.onboardingCompleted()) return null

        val zone = zone()
        val roles = roles()
        val day = UsageDay.at(now, zone)
        if (day != currentDay) {
            startDay(day, zone, saved, roles)
            saved = store.load()
        }
        // 시간대가 바뀌면 예약의 적용 시각이 사용일 도중에 올 수 있어 매번 확인한다.
        if (saved.limit?.let { LimitRules.resolve(it, now) } != saved.limit) {
            store.update {
                // 차단 전이면 남은 시간이 다시 늘었으므로 새 한도에 맞춰 사전 경고를 다시 낸다.
                it.copy(limit = it.limit?.let { limit -> LimitRules.resolve(limit, now) }, firedWarnings = emptySet())
            }
            saved = store.load()
        }
        val settings = SettingsRepository.current(saved, now, zone) ?: return null
        val limit = settings.limit

        val snapshot = read(day, saved.exemptChanges, roles, now)
        if (snapshot != null) lastUsage = snapshot.usage
        // 차단은 사용일이 끝날 때까지 풀리지 않으므로, 다시 계산한 값이 한도보다 작아져도 유지한다.
        val wasBlocked = saved.lastBlockedDay == day.start
        val blocked = wasBlocked || (snapshot != null && BlockRules.isBlocked(snapshot.usage, limit))
        if (blocked && !wasBlocked) store.update { it.copy(lastBlockedDay = day.start) }

        val usage = lastUsage ?: if (blocked) limit else null
        val remaining = if (blocked) Duration.ZERO else usage?.let { maxOf(limit - it, Duration.ZERO) }
        val warning = if (blocked) null else remaining?.let { BlockRules.dueWarning(it, saved.firedWarnings) }
        if (warning != null) store.update { it.copy(firedWarnings = warning.fired, firedDay = day.start) }

        val visible = snapshot?.visible.orEmpty()
        val classifier = AppClassifier(roles)
        val inPip = BlockRules.appsToPushOut(blocked, visible, settings.exempt, classifier, now)
        val pushOut = BlockRules.isPushOutDue(inPip, lastPushOut, now)
        if (pushOut) lastPushOut = PushOut(now, inPip)

        return EngineState(
            day = day,
            usage = usage,
            limit = limit,
            remaining = remaining,
            blocked = blocked,
            cover = BlockRules.shouldCover(blocked, visible, settings.exempt, classifier),
            pushOut = pushOut,
            warningMinutes = warning?.thresholdMinutes,
            measuring = snapshot != null,
        )
    }

    /**
     * 사용일 전환. 사전 경고 발송 기록을 비우고, 지난 사용일들의 기록을 채운다.
     * 그 밖의 날짜의 기록은 지운다. 시계나 시간대가 바뀌면 끝나지 않은 사용일의 기록이 있을 수 있어서다.
     * 예외 변경은 기록을 채울 수 있는 가장 오래된 사용일에 필요한 것까지 남긴다. 읽지 못해 건너뛴 날을 나중에 채울 수 있어서다.
     */
    private suspend fun startDay(day: UsageDay, zone: ZoneId, saved: Persisted, roles: SystemRoles) {
        val pastDays = generateSequence(day.previous(zone)) { it.previous(zone) }.take(Config.HISTORY_DAYS).toList()
        val pastKeys = pastDays.map { it.key }.toSet()
        val recorded = saved.history.map { it.key }.toSet()
        val missing = pastDays.filter { it.key !in recorded }.mapNotNull { past ->
            Replay(past, saved.exemptChanges, roles).snapshot(past.end)?.let { DayRecord(past.key, it.usage) }
        }
        store.update {
            it.copy(
                exemptChanges = ExemptRules.prune(it.exemptChanges, pastDays.last().start - Config.STATE_LOOKBACK),
                history = (it.history.filter { record -> record.key in pastKeys } + missing).sortedBy(DayRecord::key),
                firedWarnings = if (it.firedDay == day.start) it.firedWarnings else emptySet(),
                firedDay = day.start,
            )
        }
        currentDay = day
        lastUsage = null
    }

    /** 사용 기록을 읽지 못하면 `null`이다. 그래도 재생기는 남아, 다시 읽을 수 있게 되면 읽지 못한 동안을 이어서 채운다. */
    private fun read(day: UsageDay, changes: List<ExemptChange>, roles: SystemRoles, now: Instant): UsageSnapshot? {
        // 시계가 뒤로 갔으면 이어서 읽을 구간이 없으므로 처음부터 다시 읽는다.
        val current = replay
            ?.takeIf { it.day == day && it.changes == changes && it.roles == roles && it.readUntil < now }
            ?: Replay(day, changes, roles).also { replay = it }
        return current.snapshot(now)
    }

    /** 재생기 하나와, 그것을 만든 조건과, 어디까지 읽었는지. */
    private inner class Replay(val day: UsageDay, val changes: List<ExemptChange>, val roles: SystemRoles) {
        private val replayer = UsageReplayer(day, ExemptTimeline(changes), AppClassifier(roles))
        var readUntil: Instant = day.start - Config.STATE_LOOKBACK
            private set

        fun snapshot(now: Instant): UsageSnapshot? {
            val events = source.events(readUntil, now) ?: return null
            replayer.feed(events)
            readUntil = now
            return replayer.snapshot(now)
        }
    }
}
