package app.phonelimit.text

import app.phonelimit.core.PermissionProblem

/** 꺼진 권한 때문에 무엇이 안 되는지. 첫 화면의 띠와 권한 안내 알림이 함께 쓴다. */
internal val PermissionProblem.message: String
    get() = when (this) {
        PermissionProblem.USAGE_ACCESS -> "측정이 멈췄습니다"
        PermissionProblem.OVERLAY -> "차단 화면을 띄울 수 없습니다"
        PermissionProblem.PIP -> "PiP 화면을 밀어낼 수 없습니다"
        PermissionProblem.NOTIFICATIONS -> "사전 경고를 보낼 수 없습니다"
    }
