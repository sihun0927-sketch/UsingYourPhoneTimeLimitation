package app.phonelimit.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.phonelimit.core.Config
import app.phonelimit.core.ExemptRules
import app.phonelimit.core.ExemptTimeline
import app.phonelimit.core.LimitRules
import app.phonelimit.core.PendingLimit
import app.phonelimit.core.Persisted
import app.phonelimit.core.UsageDay
import app.phonelimit.data.AppInfo
import app.phonelimit.data.DataStoreSettings
import app.phonelimit.data.InstalledApps
import app.phonelimit.data.SettingsRepository
import app.phonelimit.data.SystemRolesResolver
import app.phonelimit.data.UsageEventSource
import app.phonelimit.data.suggestedLimit
import app.phonelimit.service.LimitService
import app.phonelimit.service.Permissions
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

data class PermissionStatus(
    val usageAccess: Boolean,
    val overlay: Boolean,
    val notifications: Boolean,
    val battery: Boolean,
) {
    /** 배터리 최적화 제외는 권할 뿐 필수가 아니다. */
    val requiredGranted get() = usageAccess && overlay && notifications
}

/** 예외 앱을 고를 목록. [alwaysExempt]는 보여 주기만 한다. */
data class AppChoices(val alwaysExempt: List<AppInfo>, val selectable: List<AppInfo>)

enum class OnboardingStep { PERMISSIONS, EXEMPT_APPS, LIMIT }

/** 첫 설정에서 고르고 있는 값. 마치기 전에는 저장하지 않는다. */
data class OnboardingDraft(
    val step: OnboardingStep = OnboardingStep.PERMISSIONS,
    val exempt: Set<String> = emptySet(),
    /** 지난 평균. 알 수 없으면 `null`이다. */
    val average: Duration? = null,
    val suggested: Duration? = null,
    /** 일일 한도. 제안값을 아직 구하지 않았으면 `null`이다. */
    val limit: Duration? = null,
)

/** 화면이 그리는 상태. */
sealed interface AppState {
    data object Loading : AppState

    data object Onboarding : AppState

    data class Settings(
        val limit: Duration,
        val pendingLimit: PendingLimit?,
        val exempt: Set<String>,
        val pendingExempt: Set<String>,
        /** 다음 사용일의 시작 시각. */
        val nextDayStart: Instant,
        /** 오늘 날짜. 예약이 적용되는 날이 오늘인지 내일인지 보여 주는 데 쓴다. */
        val today: LocalDate,
        val pastDays: List<PastDay>,
    ) : AppState
}

class AppViewModel(application: Application) : AndroidViewModel(application) {
    private val store = DataStoreSettings(application)
    private val repository = SettingsRepository(store, Instant::now, ZoneId::systemDefault)

    /** 앱으로 돌아온 시각. 저장값이 그대로여도 지금 시각에 맞춰 다시 그리게 한다. */
    private val resumedAt = MutableStateFlow(Instant.now())

    val state: StateFlow<AppState> = combine(store.flow, resumedAt) { saved, _ -> describe(saved, Instant.now()) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppState.Loading)

    var permissions by mutableStateOf(readPermissions())
        private set

    /** 아직 읽지 않았으면 `null`이다. */
    var apps by mutableStateOf<AppChoices?>(null)
        private set

    var draft by mutableStateOf(OnboardingDraft())
        private set

    /** 설정에서 돌아왔을 때 권한과 앱 목록이 달라졌을 수 있다. */
    fun refresh() {
        resumedAt.value = Instant.now()
        permissions = readPermissions()
        // 강제 종료된 뒤 앱을 열면 여기서 서비스가 돌아온다.
        viewModelScope.launch { if (store.load().onboarded) LimitService.start(getApplication()) }
        viewModelScope.launch { apps = withContext(Dispatchers.Default) { readApps() } }
    }

    fun goTo(step: OnboardingStep) {
        draft = draft.copy(step = step)
        if (step == OnboardingStep.LIMIT && draft.limit == null) suggestLimit()
    }

    fun toggleDraftExempt(pkg: String) {
        draft = draft.copy(exempt = if (pkg in draft.exempt) draft.exempt - pkg else draft.exempt + pkg)
    }

    fun setDraftLimit(limit: Duration) {
        draft = draft.copy(limit = limit)
    }

    fun completeOnboarding() {
        val limit = draft.limit ?: return
        viewModelScope.launch {
            repository.completeOnboarding(limit, draft.exempt)
            LimitService.start(getApplication())
        }
    }

    fun changeLimit(requested: Duration) = change { changeLimit(requested) }

    fun cancelPendingLimit() = change { cancelPendingLimit() }

    fun addExempt(pkg: String) = change { addExempt(pkg) }

    fun removeExempt(pkg: String) = change { removeExempt(pkg) }

    fun cancelPendingExempt(pkg: String) = change { cancelPendingExempt(pkg) }

    private fun change(block: suspend SettingsRepository.() -> Unit) {
        viewModelScope.launch { repository.block() }
    }

    private fun suggestLimit() {
        viewModelScope.launch {
            val average = withContext(Dispatchers.Default) {
                UsageEventSource(getApplication()).approxDailyAverage(Config.HISTORY_DAYS)
            }
            val suggested = suggestedLimit(average)
            // 뒤로 갔다 다시 들어오면 계산이 겹칠 수 있다. 그사이 조절한 값을 덮지 않는다.
            if (draft.limit == null) draft = draft.copy(average = average, suggested = suggested, limit = suggested)
        }
    }

    private fun describe(saved: Persisted, now: Instant): AppState {
        val zone = ZoneId.systemDefault()
        val limit = saved.limit?.let { LimitRules.resolve(it, now) }
        if (!saved.onboarded || limit == null) return AppState.Onboarding
        val day = UsageDay.at(now, zone)
        return AppState.Settings(
            limit = limit.current,
            pendingLimit = limit.pending,
            exempt = ExemptTimeline(saved.exemptChanges).at(now),
            pendingExempt = ExemptRules.pendingAdds(saved.exemptChanges, now),
            nextDayStart = day.end,
            today = now.atZone(zone).toLocalDate(),
            pastDays = pastDays(day.key, saved.history),
        )
    }

    private fun readPermissions(): PermissionStatus {
        val app = getApplication<Application>()
        return PermissionStatus(
            usageAccess = Permissions.hasUsageAccess(app),
            overlay = Permissions.canOverlay(app),
            notifications = Permissions.canNotify(app),
            battery = Permissions.ignoresBatteryOptimizations(app),
        )
    }

    /** 홈 화면은 예외 앱으로 고를 수 없다. 차단 중에도 열리지만 사용 시간에는 센다. */
    private fun readApps(): AppChoices {
        val roles = SystemRolesResolver(getApplication()).resolve()
        val (always, selectable) = InstalledApps(getApplication())
            .launchable(excluding = roles.home + roles.uncounted)
            .partition { it.pkg in roles.alwaysExempt }
        return AppChoices(always, selectable)
    }
}
