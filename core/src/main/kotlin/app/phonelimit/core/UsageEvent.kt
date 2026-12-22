package app.phonelimit.core

import java.time.Instant

/** 시스템 사용 기록의 이벤트 가운데 사용 시간 계산에 쓰는 것. */
sealed interface UsageEvent {
    val time: Instant
}

/** 앱의 화면 하나가 재개됐다. [cls]는 그 화면의 클래스 이름이다. */
data class AppResumed(override val time: Instant, val pkg: String, val cls: String) : UsageEvent

/** 화면이 일시정지됐다. PiP 화면처럼 계속 보일 수 있다. */
data class AppPaused(override val time: Instant, val pkg: String, val cls: String) : UsageEvent

/** 화면이 멈춰 더는 보이지 않는다. */
data class AppStopped(override val time: Instant, val pkg: String, val cls: String) : UsageEvent

data class ScreenOn(override val time: Instant) : UsageEvent
data class ScreenOff(override val time: Instant) : UsageEvent
data class KeyguardShown(override val time: Instant) : UsageEvent
data class KeyguardHidden(override val time: Instant) : UsageEvent
data class DeviceShutdown(override val time: Instant) : UsageEvent

interface EventSource {
    /** 구간의 이벤트를 시스템이 준 순서대로 돌려준다. `null`은 권한이 없어 읽지 못했다는 뜻이고, 이벤트가 없는 것과 다르다. */
    fun events(from: Instant, to: Instant): List<UsageEvent>?
}
