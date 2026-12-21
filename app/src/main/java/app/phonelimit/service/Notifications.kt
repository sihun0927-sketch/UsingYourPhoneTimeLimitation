package app.phonelimit.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import app.phonelimit.core.PermissionProblem
import app.phonelimit.core.UsageDayStatus
import app.phonelimit.core.ceilToMinutes
import app.phonelimit.text.CHECKING_TEXT
import app.phonelimit.text.UNKNOWN_TEXT
import app.phonelimit.text.blockedText
import app.phonelimit.text.formatDuration
import app.phonelimit.text.message
import app.phonelimit.ui.MainActivity
import java.time.Duration
import java.time.ZoneId

object Notifications {
    const val ONGOING_ID = 1
    private const val WARNING_ID = 2
    private const val PERMISSION_ID = 3

    private const val ONGOING_CHANNEL = "ongoing"
    private const val WARNING_CHANNEL = "warning"
    private const val PERMISSION_CHANNEL = "permission"

    fun ensureChannels(c: Context) {
        manager(c).createNotificationChannels(
            listOf(
                NotificationChannel(ONGOING_CHANNEL, "남은 사용 시간", NotificationManager.IMPORTANCE_LOW),
                NotificationChannel(WARNING_CHANNEL, "사전 경고", NotificationManager.IMPORTANCE_HIGH),
                NotificationChannel(PERMISSION_CHANNEL, "권한 안내", NotificationManager.IMPORTANCE_HIGH),
            ),
        )
    }

    fun ongoing(c: Context, s: UsageDayStatus): Notification =
        builder(c, ONGOING_CHANNEL, ongoingText(s, ZoneId.systemDefault()))
            .setOngoing(true)
            .setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE)
            .build()

    /** 상시 알림의 문구. 이것이 달라질 때만 알림을 갱신한다. 차단이 풀리는 시각은 [zone]의 현지 시각으로 적는다. */
    internal fun ongoingText(s: UsageDayStatus, zone: ZoneId): String = when (s) {
        UsageDayStatus.Checking -> CHECKING_TEXT
        UsageDayStatus.Unknown -> UNKNOWN_TEXT
        is UsageDayStatus.Counting -> "남은 사용 시간 ${formatDuration(s.remaining)}"
        is UsageDayStatus.Blocked -> blockedText(s.until, zone)
    }

    fun updateOngoing(c: Context, s: UsageDayStatus) = manager(c).notify(ONGOING_ID, ongoing(c, s))

    fun warn(c: Context, remaining: Duration) {
        manager(c).notify(WARNING_ID, builder(c, WARNING_CHANNEL, warningText(remaining)).setAutoCancel(true).build())
    }

    /** 사전 경고의 문구. */
    internal fun warningText(remaining: Duration): String =
        "사용 시간이 ${remaining.ceilToMinutes().toMinutes()}분 남았습니다"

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

    private fun builder(c: Context, channel: String, text: String) =
        Notification.Builder(c, channel)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle(text)

    private fun manager(c: Context) = c.getSystemService(NotificationManager::class.java)
}
