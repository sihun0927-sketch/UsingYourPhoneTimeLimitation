package app.phonelimit.core

import java.time.Instant

/** 화면에 보이는 앱. [pausedAt]은 재개된 화면 없이 일시정지된 화면으로만 보이기 시작한 때이고, 재개된 화면이 있으면 `null`이다. */
data class VisibleApp(val pkg: String, val pausedAt: Instant?)
