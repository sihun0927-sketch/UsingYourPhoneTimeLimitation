package app.phonelimit.data

import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import app.phonelimit.core.AppPaused
import app.phonelimit.core.AppResumed
import app.phonelimit.core.AppStopped
import app.phonelimit.core.DeviceShutdown
import app.phonelimit.core.EventSource
import app.phonelimit.core.KeyguardHidden
import app.phonelimit.core.KeyguardShown
import app.phonelimit.core.ScreenOff
import app.phonelimit.core.ScreenOn
import app.phonelimit.core.UsageEvent
import java.time.Duration
import java.time.Instant

object UsageEventMapping {
    /** 쓰지 않는 종류이거나, 앱 이벤트인데 패키지 이름이 없으면 `null`이다. 클래스 이름이 없으면 빈 이름으로 둔다. */
    fun map(type: Int, timeMs: Long, pkg: String?, cls: String?): UsageEvent? {
        val time = Instant.ofEpochMilli(timeMs)
        return when (type) {
            UsageEvents.Event.ACTIVITY_RESUMED -> pkg?.let { AppResumed(time, it, cls.orEmpty()) }
            UsageEvents.Event.ACTIVITY_PAUSED -> pkg?.let { AppPaused(time, it, cls.orEmpty()) }
            UsageEvents.Event.ACTIVITY_STOPPED -> pkg?.let { AppStopped(time, it, cls.orEmpty()) }
            UsageEvents.Event.SCREEN_INTERACTIVE -> ScreenOn(time)
            UsageEvents.Event.SCREEN_NON_INTERACTIVE -> ScreenOff(time)
            UsageEvents.Event.KEYGUARD_SHOWN -> KeyguardShown(time)
            UsageEvents.Event.KEYGUARD_HIDDEN -> KeyguardHidden(time)
            UsageEvents.Event.DEVICE_SHUTDOWN -> DeviceShutdown(time)
            else -> null
        }
    }
}

class UsageEventSource(context: Context) : EventSource {
    private val context = context.applicationContext
    private val usageStats = this.context.getSystemService(UsageStatsManager::class.java)

    override fun events(from: Instant, to: Instant): List<UsageEvent>? {
        if (!Permissions.hasUsageAccess(context)) return null
        // 부팅 뒤 첫 잠금 해제 전에는 권한이 있어도 null이 온다. 이때도 읽지 못한 것이다.
        val raw = usageStats.queryEvents(from.toEpochMilli(), to.toEpochMilli()) ?: return null
        val event = UsageEvents.Event()
        return buildList {
            while (raw.getNextEvent(event)) {
                UsageEventMapping.map(event.eventType, event.timeStamp, event.packageName, event.className)?.let(::add)
            }
        }
    }

    /** 지난 [days]일의 하루 평균 사용 시간의 근사값. 예외 앱을 빼지 않은 값이다. 권한이 없으면 `null`이다. */
    fun approxDailyAverage(days: Int): Duration? {
        if (!Permissions.hasUsageAccess(context)) return null
        val now = Instant.now()
        val from = now.minus(Duration.ofDays(days.toLong()))
        val stats = usageStats.queryUsageStats(
            UsageStatsManager.INTERVAL_DAILY,
            from.toEpochMilli(),
            now.toEpochMilli(),
        ) ?: return null
        return Duration.ofMillis(stats.sumOf { it.totalTimeInForeground } / days)
    }
}
