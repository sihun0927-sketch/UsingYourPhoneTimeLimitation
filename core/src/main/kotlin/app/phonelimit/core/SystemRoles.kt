package app.phonelimit.core

/** 기기에서 알아낸 역할별 패키지 이름. */
data class SystemRoles(
    /** 항상 예외 앱인 것: 전화, 긴급 통화, 시스템 설정. */
    val alwaysExempt: Set<String>,
    /** 홈 화면. 사용 시간에 세지만 차단하지 않는다. */
    val home: Set<String>,
    /** 이 앱 자신과 시스템 화면. 세지도 막지도 않는다. */
    val uncounted: Set<String>,
)
