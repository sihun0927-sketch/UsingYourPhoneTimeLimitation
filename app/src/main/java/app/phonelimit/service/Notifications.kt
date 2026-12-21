package app.phonelimit.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import app.phonelimit.core.EngineState
import app.phonelimit.core.PermissionProblem
import app.phonelimit.ui.MainActivity
import app.phonelimit.ui.message
import java.time.Duration
import java.time.ZoneId
import java.time.format.DateTimeFormatter

object Notifications {
    const val ONGOING_ID = 1
    private const val WARNING_ID = 2
    private const val PERMISSION_ID = 3

    private const val ONGOING_CHANNEL = "ongoing"
    private const val WARNING_CHANNEL = "warning"
    private const val PERMISSION_CHANNEL = "permission"

    private val TIME_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    fun ensureChannels(c: Context) {
        manager(c).createNotificationChannels(
            listOf(
                NotificationChannel(ONGOING_CHANNEL, "남은 사용 시간", NotificationManager.IMPORTANCE_LOW),
                NotificationChannel(WARNING_CHANNEL, "사전 경고", NotificationManager.IMPORTANCE_HIGH),
                NotificationChannel(PERMISSION_CHANNEL, "권한 안내", NotificationManager.IMPORTANCE_HIGH),
            ),
        )
    }

    /** 상시 알림. 아직 판단한 적이 없으면 [s]는 `null`이다. */
    fun ongoing(c: Context, s: EngineState?): Notification =
        builder(c, ONGOING_CHANNEL, ongoingText(s))
            .setOngoing(true)
            .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
            .build()

    /** 상시 알림의 문구. 이것이 달라질 때만 알림을 갱신한다. */
    internal fun ongoingText(s: EngineState?): String = when {
        s == null -> "사용 시간을 확인하고 있습니다"
        s.blocked -> "차단 중 · ${TIME_FORMAT.format(s.day.end.atZone(ZoneId.systemDefault()))}에 풀립니다"
        else -> Duration.ofMinutes(minutesLeft(s.remaining)).let {
            "남은 사용 시간 ${it.toHours()}시간 ${it.toMinutesPart()}분"
        }
    }

    fun updateOngoing(c: Context, s: EngineState?) = manager(c).notify(ONGOING_ID, ongoing(c, s))

    fun warn(c: Context, remaining: Duration) {
        val text = "사용 시간이 ${minutesLeft(remaining)}분 남았습니다"
        manager(c).notify(WARNING_ID, builder(c, WARNING_CHANNEL, text).setAutoCancel(true).build())
    }

    fun permissionNeeded(c: Context, problem: PermissionProblem) {
        val openApp = PendingIntent.getActivity(
            c,
            0,
            Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = builder(c, PERMISSION_CHANNEL, permissionText(problem))
            .setContentIntent(openApp)
            .build()
        manager(c).notify(PERMISSION_ID, notification)
    }

    /** 권한 안내 알림의 문구. */
    internal fun permissionText(problem: PermissionProblem): String =
        "${problem.message}. 눌러서 권한을 다시 켜 주세요"

    fun cancelPermissionNeeded(c: Context) = manager(c).cancel(PERMISSION_ID)

    /** 남은 시간을 분으로 올림한다. 마지막 1분 동안 0분으로 보이지 않게 한다. */
    private fun minutesLeft(remaining: Duration): Long {
        val minutes = remaining.toMinutes()
        return if (remaining > Duration.ofMinutes(minutes)) minutes + 1 else minutes
    }

    private fun builder(c: Context, channel: String, text: String) =
        Notification.Builder(c, channel)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(text)

    private fun manager(c: Context) = c.getSystemService(NotificationManager::class.java)
}
