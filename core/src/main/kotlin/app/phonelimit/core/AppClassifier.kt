package app.phonelimit.core

/** 화면에 떠 있는 앱을 사용 시간에 세는지, 차단 중에 막는지 정한다. */
class AppClassifier(private val roles: SystemRoles) {
    fun counts(pkg: String, exempt: Set<String>): Boolean =
        pkg !in exempt && pkg !in roles.alwaysExempt && pkg !in roles.uncounted

    fun blocks(pkg: String, exempt: Set<String>): Boolean =
        counts(pkg, exempt) && pkg !in roles.home
}
