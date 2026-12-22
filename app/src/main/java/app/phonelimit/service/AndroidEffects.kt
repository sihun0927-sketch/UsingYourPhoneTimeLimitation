package app.phonelimit.service

import android.content.Context
import app.phonelimit.core.Effects
import app.phonelimit.core.EngineState
import app.phonelimit.core.PermissionProblem
import app.phonelimit.core.UsageDayStatus
import app.phonelimit.data.Permissions
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/** 판단 결과를 알림, 차단 화면, 밀어내기로 드러낸다. 메인 스레드에서만 부른다. */
class AndroidEffects(private val context: Context) : Effects {
    private val overlay by lazy { BlockOverlay(context) }

    /** 마지막으로 갱신한 상시 알림의 문구. */
    private var ongoingText: String? = null

    override fun updateOngoing(state: EngineState?) {
        val status = UsageDayStatus.of(state)
        val text = Notifications.ongoingText(status, ZoneId.systemDefault())
        if (text == ongoingText) return
        Notifications.updateOngoing(context, status)
        ongoingText = text
    }

    override fun warn(remaining: Duration) = Notifications.warn(context, remaining)

    override fun showOverlay(resetAt: Instant) = overlay.show(resetAt)

    override fun hideOverlay() = overlay.hide()

    override fun pushOutPip() = PushOutActivity.start(context)

    override fun showPermissionGuide(problem: PermissionProblem) = Notifications.permissionNeeded(context, problem)

    override fun hidePermissionGuide() = Notifications.cancelPermissionNeeded(context)

    override fun canOverlay(): Boolean = Permissions.canOverlay(context)

    override fun canPip(): Boolean = Permissions.canPip(context)

    override fun isDeviceAdmin(): Boolean = Permissions.isDeviceAdmin(context)
}
