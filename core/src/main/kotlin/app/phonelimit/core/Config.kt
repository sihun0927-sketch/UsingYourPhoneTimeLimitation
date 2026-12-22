package app.phonelimit.core

import java.time.Duration

/** 앱의 동작을 정하는 숫자. */
object Config {
    /** 초기화 시각(현지 시). */
    const val RESET_HOUR = 4

    /** 사전 경고를 내는 남은 사용 시간(분). */
    val WARNING_MINUTES = listOf(30, 5)

    /** 첫 설정에서 지난 평균에 곱해 일일 한도로 제안하는 비율. */
    const val SUGGESTION_RATIO = 0.8

    /** 기록을 보여주는 사용일 수. */
    const val HISTORY_DAYS = 7

    /** 사용 기록을 확인하는 주기. */
    const val POLL_INTERVAL_MS = 1000L

    /** 15분 단추가 한 번에 바꾸는 폭이자 첫 설정의 제안값을 내려 맞추는 단위(분). */
    const val LIMIT_STEP_MINUTES = 15

    /** 일일 한도의 허용 범위. */
    val MIN_LIMIT: Duration = Duration.ofMinutes(15)
    val MAX_LIMIT: Duration = Duration.ofHours(24)

    /** 지난 평균을 모를 때 첫 설정에서 제안하는 일일 한도. */
    val DEFAULT_LIMIT: Duration = Duration.ofHours(3)

    /** 사용일 시작 때의 화면과 앱 상태를 알아내려고 그 전으로 거슬러 읽는 시간. */
    val STATE_LOOKBACK: Duration = Duration.ofHours(12)

    /** 재개된 화면 없이 일시정지된 화면으로만 보인 지 이만큼 지나면 PiP 화면으로 본다. 그냥 떠난 앱도 멈춤이 1~3초 늦게 기록된다. */
    val PUSH_OUT_DELAY: Duration = Duration.ofSeconds(3)

    /** 밀어낸 뒤에도 같은 화면이 남아 있을 때 다시 밀어내는 간격. */
    val PUSH_OUT_RETRY_INTERVAL: Duration = Duration.ofSeconds(10)

    /** 밀어내기용 화면을 PiP 화면으로 띄워 두는 시간. */
    const val PUSH_OUT_SHOW_MS = 800L
}
