package app.phonelimit.core

import java.time.Duration
import java.time.Instant

/** 지금 낼 사전 경고와, 그것을 낸 뒤의 발송 기록. */
data class WarningDue(val thresholdMinutes: Int, val fired: Set<Int>)

/** [at]에 [apps]를 밀어내라고 판단했다. */
data class PushOut(val at: Instant, val apps: Set<VisibleApp>)

/** 차단, 밀어내기, 사전 경고의 규칙. */
object BlockRules {
    fun isBlocked(usage: Duration, limit: Duration): Boolean = usage >= limit

    /** 차단 화면을 덮을지. 예외 앱이나 홈 화면이 함께 보여도, 막는 앱이 재개되어 있으면 덮는다. */
    fun shouldCover(
        blocked: Boolean,
        visible: Set<VisibleApp>,
        exempt: Set<String>,
        classifier: AppClassifier,
    ): Boolean = blocked && visible.any { it.pausedAt == null && classifier.blocks(it.pkg, exempt) }

    /**
     * PiP 화면으로 떠 있어 밀어낼 앱. 덮어야 할 때는 없다.
     * 사용 기록으로는 PiP 화면과 방금 떠난 앱을 바로 가를 수 없어, 일시정지된 채 [Config.PUSH_OUT_DELAY] 동안 남은 것만 고른다.
     */
    fun appsToPushOut(
        blocked: Boolean,
        visible: Set<VisibleApp>,
        exempt: Set<String>,
        classifier: AppClassifier,
        now: Instant,
    ): Set<VisibleApp> {
        if (!blocked || shouldCover(blocked, visible, exempt, classifier)) return emptySet()
        return visible.filterTo(mutableSetOf()) { app ->
            app.pausedAt != null && app.pausedAt + Config.PUSH_OUT_DELAY <= now && classifier.blocks(app.pkg, exempt)
        }
    }

    /** [apps]를 지금 밀어낼지. [last]에서 이미 밀어낸 것뿐이면 [Config.PUSH_OUT_RETRY_INTERVAL]마다 한 번이다. */
    fun isPushOutDue(apps: Set<VisibleApp>, last: PushOut?, now: Instant): Boolean = when {
        apps.isEmpty() -> false
        last == null || !last.apps.containsAll(apps) -> true
        // 시계가 뒤로 갔으면 간격을 잴 수 없다.
        else -> now < last.at || now >= last.at + Config.PUSH_OUT_RETRY_INTERVAL
    }

    /** 이미 지나친 시점 가운데 가장 가까운 것 하나만 내고, 나머지는 낸 것으로 친다. */
    fun dueWarning(remaining: Duration, fired: Set<Int>): WarningDue? {
        if (remaining <= Duration.ZERO) return null
        val reached = Config.WARNING_MINUTES.filter { remaining <= Duration.ofMinutes(it.toLong()) }
        val nearest = reached.minOrNull() ?: return null
        return if (nearest in fired) null else WarningDue(nearest, fired + reached)
    }
}
