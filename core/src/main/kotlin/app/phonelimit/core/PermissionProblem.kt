package app.phonelimit.core

/** 필수 권한이 꺼져 생긴 문제. 여러 개가 꺼지면 먼저 적은 것이 앞선다. */
enum class PermissionProblem {
    /** 사용 정보 접근이 꺼져 측정이 멈췄다. */
    USAGE_ACCESS,

    /** 다른 앱 위에 표시가 꺼져 차단 화면을 띄울 수 없다. */
    OVERLAY,

    /** PiP 허용이 꺼져 PiP 화면을 밀어낼 수 없다. */
    PIP,

    /** 알림이 꺼져 사전 경고를 보낼 수 없다. */
    NOTIFICATIONS,

    /** 기기 관리자가 꺼져 강제 중지를 막을 수 없다. */
    DEVICE_ADMIN,

    ;

    companion object {
        /** 켜져 있는 권한으로 문제를 고른다. 모두 켜져 있으면 `null`이다. */
        fun of(
            usageAccess: Boolean,
            overlay: Boolean,
            pip: Boolean,
            notifications: Boolean,
            deviceAdmin: Boolean,
        ): PermissionProblem? = when {
            !usageAccess -> USAGE_ACCESS
            !overlay -> OVERLAY
            !pip -> PIP
            !notifications -> NOTIFICATIONS
            !deviceAdmin -> DEVICE_ADMIN
            else -> null
        }
    }
}
