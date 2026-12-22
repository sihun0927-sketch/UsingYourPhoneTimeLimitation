package app.phonelimit.data

import app.phonelimit.core.PermissionProblem

data class PermissionStatus(
    val usageAccess: Boolean,
    val overlay: Boolean,
    val pip: Boolean,
    val notifications: Boolean,
    val deviceAdmin: Boolean,
    val battery: Boolean,
) {
    /** 필수 권한이 꺼져 생긴 문제. 모두 켜져 있으면 `null`이다. 배터리 최적화 제외는 권할 뿐 필수가 아니다. */
    val problem: PermissionProblem?
        get() = PermissionProblem.of(usageAccess, overlay, pip, notifications, deviceAdmin)

    val requiredGranted get() = problem == null
}
