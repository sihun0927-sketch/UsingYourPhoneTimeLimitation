package app.phonelimit.ui

import app.phonelimit.data.AppInfo
import org.junit.Assert.assertEquals
import org.junit.Test

class AppSearchTest {
    private val apps = listOf("지도", "카카오 T", "카카오톡", "Google Play", "YouTube").map { AppInfo("pkg.$it", it) }

    private fun found(query: String) = searchApps(apps, query).map { it.label }

    @Test
    fun `검색어가 비어 있으면 전체가 순서대로 나온다`() {
        assertEquals(apps, searchApps(apps, ""))
        assertEquals(apps, searchApps(apps, "  "))
    }

    @Test
    fun `이름에 검색어가 들어 있는 앱을 순서대로 찾는다`() {
        assertEquals(listOf("카카오 T", "카카오톡"), found("카카오"))
        assertEquals(listOf("카카오톡"), found("톡"))
    }

    @Test
    fun `대소문자를 무시한다`() {
        assertEquals(listOf("YouTube"), found("youtube"))
        assertEquals(listOf("카카오 T"), found("카카오 t"))
    }

    @Test
    fun `이름과 검색어의 띄어쓰기를 무시한다`() {
        assertEquals(listOf("카카오 T"), found("카카오T"))
        assertEquals(listOf("카카오톡"), found(" 카카오 톡 "))
        assertEquals(listOf("Google Play"), found("googleplay"))
    }

    @Test
    fun `맞는 앱이 없으면 비어 있다`() {
        assertEquals(emptyList<String>(), found("은행"))
    }

    @Test
    fun `초성과 패키지 이름으로는 찾지 않는다`() {
        assertEquals(emptyList<String>(), found("ㅋㅋㅇ"))
        assertEquals(emptyList<String>(), found("pkg"))
    }
}
