package app.phonelimit.core

import java.time.Duration
import java.time.Instant

/** [foreground]는 화면이 켜져 있고 잠금이 풀렸을 때의 현재 앱이고, 아니면 `null`이다. */
data class UsageSnapshot(val usage: Duration, val foreground: String?)

/** 사용 기록 이벤트를 재생해 [day]의 사용 시간을 구한다. */
internal class UsageReplayer(
    private val day: UsageDay,
    private val exempt: ExemptTimeline,
    private val classifier: AppClassifier,
) {
    private var usage = Duration.ZERO
    private var lastEventAt = Instant.MIN

    private var screenOn = false
    private var keyguardShown = false
    private var currentApp: String? = null

    private val foreground: String?
        get() = currentApp.takeIf { screenOn && !keyguardShown }

    /** [events]는 시간 오름차순이다. 이미 받은 마지막 이벤트보다 이른 것은 버린다. */
    fun feed(events: List<UsageEvent>) {
        for (event in events) {
            if (event.time < lastEventAt) continue
            usage += usageUntil(event.time)
            lastEventAt = event.time
            apply(event)
        }
    }

    /** 사용일 시작부터 [now]까지의 사용 시간. 시계가 뒤로 가 [now]가 마지막 이벤트보다 이르면 그 이벤트까지 센 값이다. */
    fun snapshot(now: Instant): UsageSnapshot = UsageSnapshot(usage + usageUntil(now), foreground)

    private fun apply(event: UsageEvent) {
        when (event) {
            is AppResumed -> currentApp = event.pkg
            // 새 앱의 AppResumed가 이전 앱의 AppPaused보다 먼저 오기도 한다.
            is AppPaused -> if (currentApp == event.pkg) currentApp = null
            is ScreenOn -> screenOn = true
            // 화면이 꺼질 때 AppPaused가 없기도 하다.
            is ScreenOff, is DeviceShutdown -> {
                screenOn = false
                currentApp = null
            }
            is KeyguardShown -> keyguardShown = true
            is KeyguardHidden -> keyguardShown = false
        }
    }

    /** 마지막 이벤트부터 [end]까지 지금 상태가 이어졌을 때 [day] 안에서 더해지는 사용 시간. */
    private fun usageUntil(end: Instant): Duration {
        val app = foreground ?: return Duration.ZERO
        val from = maxOf(lastEventAt, day.start)
        val to = minOf(end, day.end)
        if (from >= to) return Duration.ZERO
        return (listOf(from) + exempt.changeTimesIn(from, to) + to)
            .zipWithNext()
            .filter { (start, _) -> classifier.counts(app, exempt.at(start)) }
            .fold(Duration.ZERO) { sum, (start, stop) -> sum + Duration.between(start, stop) }
    }
}
