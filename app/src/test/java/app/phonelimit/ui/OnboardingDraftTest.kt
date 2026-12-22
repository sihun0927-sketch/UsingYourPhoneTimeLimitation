package app.phonelimit.ui

import app.phonelimit.data.PermissionStatus
import app.phonelimit.ui.OnboardingStep.EXEMPT_APPS
import app.phonelimit.ui.OnboardingStep.LIMIT
import app.phonelimit.ui.OnboardingStep.PERMISSIONS
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class OnboardingDraftTest {
    private fun shown(step: OnboardingStep, requiredGranted: Boolean) =
        OnboardingDraft(step = step).shownStep(requiredGranted)

    private fun previous(step: OnboardingStep, requiredGranted: Boolean = true) =
        OnboardingDraft(step = step).previousStep(requiredGranted)

    @Test
    fun `필수 권한이 켜져 있으면 고르던 단계를 보여 준다`() {
        assertEquals(PERMISSIONS, shown(PERMISSIONS, requiredGranted = true))
        assertEquals(EXEMPT_APPS, shown(EXEMPT_APPS, requiredGranted = true))
        assertEquals(LIMIT, shown(LIMIT, requiredGranted = true))
    }

    @Test
    fun `필수 권한이 꺼지면 어느 단계에서든 권한 단계로 돌아간다`() {
        assertEquals(PERMISSIONS, shown(PERMISSIONS, requiredGranted = false))
        assertEquals(PERMISSIONS, shown(EXEMPT_APPS, requiredGranted = false))
        assertEquals(PERMISSIONS, shown(LIMIT, requiredGranted = false))
    }

    @Test
    fun `기기 관리자가 꺼지면 어느 단계에서든 권한 단계로 돌아간다`() {
        val status = PermissionStatus(
            usageAccess = true,
            overlay = true,
            pip = true,
            notifications = true,
            deviceAdmin = false,
            battery = true,
        )
        OnboardingStep.entries.forEach { assertEquals(PERMISSIONS, shown(it, status.requiredGranted)) }
        assertEquals(LIMIT, shown(LIMIT, status.copy(deviceAdmin = true).requiredGranted))
    }

    @Test
    fun `뒤로 가면 앞 단계이고 권한 단계에는 앞 단계가 없다`() {
        assertEquals(EXEMPT_APPS, previous(LIMIT))
        assertEquals(PERMISSIONS, previous(EXEMPT_APPS))
        assertNull(previous(PERMISSIONS))
    }

    @Test
    fun `필수 권한이 꺼져 권한 단계로 돌아왔으면 앞 단계가 없다`() {
        assertNull(previous(LIMIT, requiredGranted = false))
    }
}
