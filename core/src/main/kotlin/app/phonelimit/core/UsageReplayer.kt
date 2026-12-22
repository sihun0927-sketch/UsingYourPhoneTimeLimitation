package app.phonelimit.core

import java.time.Duration
import java.time.Instant

/** [visible]은 화면이 켜져 있고 잠금이 풀렸을 때 보이는 앱이고, 아니면 비어 있다. */
data class UsageSnapshot(val usage: Duration, val visible: Set<VisibleApp>)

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
    private val shown = mutableMapOf<String, ShownScreens>()

    private val visible: Set<VisibleApp>
        get() {
            if (!screenOn || keyguardShown) return emptySet()
            return shown.mapTo(mutableSetOf()) { (pkg, screens) -> screens.toVisibleApp(pkg) }
        }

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
    fun snapshot(now: Instant): UsageSnapshot = UsageSnapshot(usage + usageUntil(now), visible)

    private fun apply(event: UsageEvent) {
        when (event) {
            is AppResumed -> shown.getOrPut(event.pkg, ::ShownScreens).resume(event.cls)
            is AppPaused -> shown[event.pkg]?.pause(event.cls, event.time)
            is AppStopped -> shown[event.pkg]?.let {
                it.stop(event.cls)
                if (it.isEmpty) shown -= event.pkg
            }
            is ScreenOn -> screenOn = true
            // 화면이 꺼질 때 AppPaused나 AppStopped가 없기도 하다.
            is ScreenOff, is DeviceShutdown -> {
                screenOn = false
                shown.clear()
            }
            is KeyguardShown -> keyguardShown = true
            is KeyguardHidden -> keyguardShown = false
        }
    }

    /** 마지막 이벤트부터 [end]까지 지금 상태가 이어졌을 때 [day] 안에서 더해지는 사용 시간. */
    private fun usageUntil(end: Instant): Duration {
        val apps = visible.map(VisibleApp::pkg)
        val from = maxOf(lastEventAt, day.start)
        val to = minOf(end, day.end)
        if (from >= to) return Duration.ZERO
        return (listOf(from) + exempt.changeTimesIn(from, to) + to)
            .zipWithNext()
            .filter { (start, _) -> apps.any { classifier.counts(it, exempt.at(start)) } }
            .fold(Duration.ZERO) { sum, (start, stop) -> sum + Duration.between(start, stop) }
    }
}

/** 한 앱의 화면 가운데 재개된 뒤 아직 멈추지 않은 것. */
private class ShownScreens {
    /**
     * 재개된 화면의 클래스와, 앞으로 올 앞 화면의 멈춤 수.
     * 같은 클래스의 화면을 위에 하나 더 열면 앞 화면의 멈춤이 뒤 화면의 재개보다 늦게 오는데, 기록만으로는 둘을 구별할 수 없다.
     */
    private val resumed = mutableMapOf<String, Int>()
    private val paused = mutableMapOf<String, Int>()
    private var lastPausedAt: Instant? = null

    val isEmpty get() = resumed.isEmpty() && paused.isEmpty()

    fun resume(cls: String) {
        // 멈춤 없이 다시 재개됐으면 앞 화면의 멈춤이 아직 오지 않은 것일 수 있다.
        val pendingStops = paused.remove(cls)?.plus(1) ?: resumed[cls] ?: 0
        resumed[cls] = pendingStops
    }

    fun pause(cls: String, at: Instant) {
        paused[cls] = resumed.remove(cls) ?: return
        lastPausedAt = at
    }

    fun stop(cls: String) {
        val pendingStops = resumed[cls] ?: 0
        if (pendingStops > 0) {
            resumed[cls] = pendingStops - 1
            return
        }
        resumed -= cls
        paused -= cls
    }

    fun toVisibleApp(pkg: String) = VisibleApp(pkg, lastPausedAt.takeIf { resumed.isEmpty() })
}
