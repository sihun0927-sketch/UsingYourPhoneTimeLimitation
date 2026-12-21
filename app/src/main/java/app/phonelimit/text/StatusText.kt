package app.phonelimit.text

import java.time.Instant
import java.time.ZoneId

// 상시 알림과 첫 화면이 함께 쓰는 문장.

internal const val CHECKING_TEXT = "사용 시간을 확인하고 있습니다"

internal const val UNKNOWN_TEXT = "사용 시간을 알 수 없습니다"

/** [until]은 차단이 풀리는 시각이고, [zone]의 현지 시각으로 적는다. */
internal fun blockedText(until: Instant, zone: ZoneId): String = "차단 중 · ${formatTime(until, zone)}에 풀립니다"
