package app.phonelimit.core

import java.time.Duration
import java.time.Instant

/** 판단 결과를 폰에 드러내는 일. */
interface Effects {
    /** 상시 알림을 [state]에 맞춘다. 판단할 때마다 부른다. 첫 설정 전이면 [state]는 `null`이다. */
    fun updateOngoing(state: EngineState?)

    /** 사전 경고를 낸다. */
    fun warn(remaining: Duration)

    /** 차단 화면을 올린다. 이미 올라가 있어도 부른다. [resetAt]은 차단이 풀리는 시각이다. */
    fun showOverlay(resetAt: Instant)

    /** 차단 화면을 내린다. 올라가 있지 않아도 부른다. */
    fun hideOverlay()

    /** 다른 앱의 PiP 화면을 밀어낸다. 성공했는지는 알려 주지 않는다. */
    fun pushOutPip()

    /** [problem]의 권한 안내를 띄운다. 다른 안내가 떠 있으면 바꾼다. */
    fun showPermissionGuide(problem: PermissionProblem)

    /** 권한 안내를 거둔다. */
    fun hidePermissionGuide()

    /** 다른 앱 위에 표시가 켜져 있는지. 꺼져 있으면 덮을 수도 밀어낼 수도 없다. */
    fun canOverlay(): Boolean

    /** 이 앱의 PiP 허용이 켜져 있는지. 꺼져 있으면 밀어낼 수 없다. */
    fun canPip(): Boolean

    /** 이 앱의 기기 관리자가 켜져 있는지. 꺼져 있어도 측정과 차단은 그대로 한다. */
    fun isDeviceAdmin(): Boolean
}
