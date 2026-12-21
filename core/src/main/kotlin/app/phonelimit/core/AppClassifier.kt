package app.phonelimit.core

/** 예외 앱 목록에서 앱 하나를 어떻게 보여 주는가. */
enum class ExemptListing {
    /** 홈 화면, 이 앱 자신, 시스템 화면. 목록에 없다. */
    HIDDEN,

    /** 항상 예외 앱이라 보여 주기만 한다. */
    ALWAYS_EXEMPT,

    /** 예외 앱으로 고를 수 있다. */
    SELECTABLE,
}

/** 화면에 떠 있는 앱을 사용 시간에 세는지, 차단 중에 막는지, 예외 앱으로 고를 수 있는지 정한다. */
class AppClassifier(private val roles: SystemRoles) {
    fun counts(pkg: String, exempt: Set<String>): Boolean =
        pkg !in exempt && pkg !in roles.alwaysExempt && pkg !in roles.uncounted

    fun blocks(pkg: String, exempt: Set<String>): Boolean =
        counts(pkg, exempt) && pkg !in roles.home

    /** 홈 화면은 예외 앱으로 고를 수 없다. 차단 중에도 열리지만 사용 시간에는 센다. */
    fun exemptListing(pkg: String): ExemptListing = when (pkg) {
        in roles.home, in roles.uncounted -> ExemptListing.HIDDEN
        in roles.alwaysExempt -> ExemptListing.ALWAYS_EXEMPT
        else -> ExemptListing.SELECTABLE
    }
}
