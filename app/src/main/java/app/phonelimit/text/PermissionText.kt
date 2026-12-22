package app.phonelimit.text

import app.phonelimit.core.PermissionProblem

/** 꺼진 권한 때문에 무엇이 안 되는지. 첫 화면의 띠와 권한 안내 알림이 함께 쓴다. */
internal val PermissionProblem.message: String
    get() = when (this) {
        PermissionProblem.USAGE_ACCESS -> "측정이 멈췄습니다"
        PermissionProblem.OVERLAY -> "차단 화면을 띄울 수 없습니다"
        PermissionProblem.PIP -> "PiP 화면을 밀어낼 수 없습니다"
        PermissionProblem.NOTIFICATIONS -> "사전 경고를 보낼 수 없습니다"
        PermissionProblem.DEVICE_ADMIN -> "강제 중지를 막을 수 없습니다"
    }

/** 기기 관리자를 왜 켜는지. 첫 설정과 시스템의 기기 관리자 화면이 함께 쓴다. */
internal const val DEVICE_ADMIN_REASON =
    "강제 중지로 측정과 차단이 멈추지 않게 하는 데 씁니다. 켜도 이 앱을 삭제할 수 있습니다."
