package app.phonelimit.core

import java.time.Instant

/** 화면이 하나뿐인 앱의 이벤트. 화면을 구별해야 하는 테스트만 [cls]를 준다. */
internal fun resumed(at: Instant, pkg: String, cls: String = "Main") = AppResumed(at, pkg, cls)

internal fun paused(at: Instant, pkg: String, cls: String = "Main") = AppPaused(at, pkg, cls)

internal fun stopped(at: Instant, pkg: String, cls: String = "Main") = AppStopped(at, pkg, cls)
