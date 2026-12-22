package app.phonelimit.core

import java.time.Instant
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 화면이 켜져 있는 동안 판단을 되풀이하고, 그 결과를 [Effects]로 옮긴다. */
class LimitLoop(
    /** 반복이 도는 범위. 효과도 여기서 부른다. */
    private val scope: CoroutineScope,
    /** 판단을 계산할 곳. */
    private val dispatcher: CoroutineDispatcher,
    private val effects: Effects,
    /** 첫 판단이 나올 때까지 [state]가 갖는 값. */
    lastState: EngineState?,
    /** 그 시각의 판단. 첫 설정 전이면 `null`이다. */
    private val judge: suspend (Instant) -> EngineState?,
) {
    private val mutableState = MutableStateFlow(lastState)

    /** 마지막 판단. */
    val state: StateFlow<EngineState?> = mutableState.asStateFlow()

    /** 권한을 한 번이라도 확인했는지. */
    private var permissionChecked = false

    /** 마지막으로 확인한 권한의 문제. 없으면 `null`이다. */
    private var permissionProblem: PermissionProblem? = null

    fun start(screenOn: Flow<Boolean>) {
        scope.launch {
            // 화면 상태가 바뀌면 앞의 반복이 끝난 뒤에 다음 것을 시작하므로 판단이 겹치지 않는다.
            screenOn.collectLatest { on -> if (on) poll() else effects.hideOverlay() }
        }
    }

    private suspend fun poll() {
        while (true) {
            // 판단은 낸 사전 경고를 저장하고 끝난다. 그 사이 화면이 꺼져도 결과를 버리지 않고 알림까지 마친다.
            withContext(NonCancellable) {
                val result = withContext(dispatcher) { judge(Instant.now()) }
                // 범위가 끝난 뒤에 차단 화면이나 알림을 다시 띄우지 않는다.
                if (scope.isActive) render(result)
            }
            delay(Config.POLL_INTERVAL_MS)
        }
    }

    private fun render(result: EngineState?) {
        mutableState.value = result
        effects.updateOngoing(result)
        if (result == null) {
            effects.hideOverlay()
            return
        }

        val canOverlay = effects.canOverlay()
        val canPip = effects.canPip()
        if (result.cover && canOverlay) effects.showOverlay(result.day.end) else effects.hideOverlay()
        if (result.pushOut && canOverlay && canPip) effects.pushOutPip()
        if (result.warningMinutes != null && result.remaining != null) effects.warn(result.remaining)
        guidePermission(
            PermissionProblem.of(
                usageAccess = result.measuring,
                overlay = canOverlay,
                pip = canPip,
                // 알림이 꺼져 있으면 권한 안내도 보낼 수 없어, 여기서는 따지지 않는다.
                notifications = true,
                deviceAdmin = effects.isDeviceAdmin(),
            ),
        )
    }

    /** 문제의 종류가 바뀐 순간 한 번만 안내하고, 문제가 없어지면 거둔다. */
    private fun guidePermission(problem: PermissionProblem?) {
        if (permissionChecked && problem == permissionProblem) return
        if (problem != null) effects.showPermissionGuide(problem) else effects.hidePermissionGuide()
        permissionChecked = true
        permissionProblem = problem
    }
}
