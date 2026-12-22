package app.phonelimit.text

import app.phonelimit.core.Config
import app.phonelimit.core.LimitRejection

/** 입력한 일일 한도를 받을 수 없을 때 칸 아래에 보여 줄 이유. */
internal fun limitRejectionText(rejection: LimitRejection): String = when (rejection) {
    LimitRejection.TOO_SHORT -> "${Config.MIN_LIMIT.toMinutes()}분 이상으로 입력해 주세요"
    LimitRejection.TOO_LONG -> "${Config.MAX_LIMIT.toHours()}시간 이하로 입력해 주세요"
    LimitRejection.MINUTES_TOO_LARGE -> "분은 59 이하로 입력해 주세요"
}
