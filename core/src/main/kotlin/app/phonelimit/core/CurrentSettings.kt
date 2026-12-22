package app.phonelimit.core

import java.time.Duration
import java.time.Instant

/** 어느 시각의 설정. 적용 시각이 지난 예약은 지금 값에 들어 있다. */
data class CurrentSettings(
    /** 지금의 일일 한도. */
    val limit: Duration,
    /** 예약된 한도증가변경. */
    val pendingLimit: PendingLimit?,
    /** 지금의 예외 앱. */
    val exempt: Set<String>,
    /** 예약된 예외추가변경의 앱. */
    val pendingExempt: Set<String>,
    /** 다음 사용일의 시작 시각. */
    val nextDayStart: Instant,
) {
    /** 일일 한도 조절 칸의 처음 값. 예약이 있으면 예약된 값이다. */
    val initialRequest: Duration get() = pendingLimit?.value ?: limit

    /** 일일 한도로 [requested]를 요청하면 무엇이 되는가. 받을 수 없는 값이면 `null`이다. */
    fun limitChange(requested: Duration): LimitPreview? =
        if (LimitRange.rejectionOf(requested) == null) {
            LimitRules.preview(LimitState(limit, pendingLimit), requested)
        } else {
            null
        }
}
