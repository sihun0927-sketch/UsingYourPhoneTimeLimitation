package app.phonelimit.text

import app.phonelimit.core.LimitRejection
import org.junit.Assert.assertEquals
import org.junit.Test

class LimitTextTest {
    @Test
    fun `받을 수 없는 이유마다 고칠 방법을 알려 준다`() {
        assertEquals("15분 이상으로 입력해 주세요", limitRejectionText(LimitRejection.TOO_SHORT))
        assertEquals("24시간 이하로 입력해 주세요", limitRejectionText(LimitRejection.TOO_LONG))
        assertEquals("분은 59 이하로 입력해 주세요", limitRejectionText(LimitRejection.MINUTES_TOO_LARGE))
    }
}
