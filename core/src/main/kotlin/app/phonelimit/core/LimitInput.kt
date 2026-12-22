package app.phonelimit.core

import java.time.Duration

/** 일일 한도로 받을 수 없는 이유. */
enum class LimitRejection {
    /** [Config.MIN_LIMIT]보다 작다. */
    TOO_SHORT,

    /** [Config.MAX_LIMIT]보다 크다. */
    TOO_LONG,

    /** 분 칸이 한 시간 이상이다. */
    MINUTES_TOO_LARGE,
}

/** 일일 한도의 허용 범위. 범위를 읽어 판정하는 곳은 여기뿐이다. */
internal object LimitRange {
    /** [limit]을 일일 한도로 받을 수 없는 이유. 받을 수 있으면 `null`이다. */
    fun rejectionOf(limit: Duration): LimitRejection? = when {
        limit < Config.MIN_LIMIT -> LimitRejection.TOO_SHORT
        limit > Config.MAX_LIMIT -> LimitRejection.TOO_LONG
        else -> null
    }

    /** 앱이 계산한 값을 범위 안으로 맞춘다. 본인이 입력한 값에는 쓰지 않는다. */
    fun nearest(limit: Duration): Duration = limit.coerceIn(Config.MIN_LIMIT, Config.MAX_LIMIT)
}

/** 일일 한도의 시간 칸과 분 칸에 입력된 글자. 빈 칸은 0으로 본다. */
data class LimitInput(val hours: String, val minutes: String) {
    private val total: Duration
        get() = Duration.ofHours(numberIn(hours)).plusMinutes(numberIn(minutes))

    /** 일일 한도로 받을 수 없는 이유. 받을 수 있으면 `null`이다. */
    val rejection: LimitRejection?
        get() = if (numberIn(minutes) >= MINUTES_PER_HOUR) {
            LimitRejection.MINUTES_TOO_LARGE
        } else {
            LimitRange.rejectionOf(total)
        }

    /** 입력된 일일 한도. 받을 수 없는 값이면 `null`이다. */
    val limit: Duration? get() = total.takeIf { rejection == null }

    /** 시간 칸을 [text]로 고친다. */
    fun withHours(text: String): LimitInput = copy(hours = digitsIn(text))

    /** 분 칸을 [text]로 고친다. 두 자리를 넘으면 고치지 않는다. */
    fun withMinutes(text: String): LimitInput {
        val digits = digitsIn(text)
        return if (digits.length > MINUTES_DIGITS) this else copy(minutes = digits)
    }

    /** [Config.LIMIT_STEP_MINUTES]만큼 줄인 입력. 지금 값이나 줄인 값을 받을 수 없으면 `null`이다. */
    fun decreased(): LimitInput? = stepped(-Config.LIMIT_STEP_MINUTES)

    /** [Config.LIMIT_STEP_MINUTES]만큼 늘린 입력. 지금 값이나 늘린 값을 받을 수 없으면 `null`이다. */
    fun increased(): LimitInput? = stepped(Config.LIMIT_STEP_MINUTES)

    private fun stepped(minutes: Int): LimitInput? =
        limit?.plusMinutes(minutes.toLong())?.takeIf { LimitRange.rejectionOf(it) == null }?.let(::of)

    companion object {
        private const val MINUTES_PER_HOUR = 60
        private const val MINUTES_DIGITS = 2

        fun of(limit: Duration): LimitInput =
            LimitInput(limit.toHours().toString(), limit.toMinutesPart().toString())

        /** [text]의 숫자만 남긴다. 처음 값 0에 이어 친 숫자가 그대로 읽히도록 앞의 0은 뺀다. */
        private fun digitsIn(text: String): String {
            val digits = text.filter { it in '0'..'9' }
            return if (digits.length > 1) digits.trimStart('0').ifEmpty { "0" } else digits
        }

        /** `Int`에 담기지 않을 만큼 큰 수는 담을 수 있는 가장 큰 수로 본다. */
        private fun numberIn(text: String): Long =
            if (text.isEmpty()) 0 else (text.toIntOrNull() ?: Int.MAX_VALUE).toLong()
    }
}
