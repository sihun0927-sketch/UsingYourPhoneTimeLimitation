package app.phonelimit.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import app.phonelimit.core.AppClassifier
import app.phonelimit.core.Config
import app.phonelimit.core.CurrentSettings
import app.phonelimit.core.ExemptListing
import app.phonelimit.core.LimitInput
import app.phonelimit.core.Persisted
import app.phonelimit.core.SettingsRepository
import app.phonelimit.core.UsageDay
import app.phonelimit.core.suggestedLimit
import app.phonelimit.data.AppInfo
import app.phonelimit.data.DataStoreSettings
import app.phonelimit.data.InstalledApps
import app.phonelimit.data.Permissions
import app.phonelimit.data.SystemRolesResolver
import app.phonelimit.data.UsageEventSource
import app.phonelimit.service.LimitService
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
    /** 일일 한도로 입력한 글자. 제안값을 아직 구하지 않았으면 `null`이다. */
    val limitInput: LimitInput? = null,
) {
    /** 지금 보여 줄 단계. 도중에 필수 권한이 꺼지면 다시 켤 때까지 권한 단계로 돌아간다. */
    fun shownStep(requiredGranted: Boolean): OnboardingStep =
        if (requiredGranted) step else OnboardingStep.PERMISSIONS

    /** 뒤로 가면 보여 줄 앞 단계. 권한 단계이면 `null`이다. */
    fun previousStep(requiredGranted: Boolean): OnboardingStep? =
        OnboardingStep.entries.getOrNull(shownStep(requiredGranted).ordinal - 1)
}

/** 화면이 그리는 상태. */
sealed interface AppState {
    data object Loading : AppState

    data object Onboarding : AppState

    data class Settings(
        val current: CurrentSettings,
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

    var permissions by mutableStateOf(Permissions.status(application))
        private set

    /** 아직 읽지 않았으면 `null`이다. */
    var apps by mutableStateOf<AppChoices?>(null)
        private set

    var draft by mutableStateOf(OnboardingDraft())
        private set

    /** 설정에서 돌아왔을 때 권한과 앱 목록이 달라졌을 수 있다. */
    fun refresh() {
        resumedAt.value = Instant.now()
        permissions = Permissions.status(getApplication())
        // 강제 종료된 뒤 앱을 열면 여기서 서비스가 돌아온다.
        viewModelScope.launch { if (store.load().onboardingCompleted()) LimitService.start(getApplication()) }
        viewModelScope.launch { apps = withContext(Dispatchers.Default) { readApps() } }
    }

    fun goTo(step: OnboardingStep) {
        draft = draft.copy(step = step)
        if (step == OnboardingStep.LIMIT && draft.limitInput == null) suggestLimit()
    }

    fun toggleDraftExempt(pkg: String) {
        draft = draft.copy(exempt = if (pkg in draft.exempt) draft.exempt - pkg else draft.exempt + pkg)
    }

    fun setDraftLimit(input: LimitInput) {
        draft = draft.copy(limitInput = input)
    }

    fun completeOnboarding() {
        val limit = draft.limitInput?.limit ?: return
        viewModelScope.launch {
            val rejection = repository.completeOnboarding(limit, draft.exempt)
            if (rejection == null) LimitService.start(getApplication())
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
            if (draft.limitInput == null) {
                draft = draft.copy(average = average, suggested = suggested, limitInput = LimitInput.of(suggested))
            }
        }
    }

    private fun describe(saved: Persisted, now: Instant): AppState {
        val zone = ZoneId.systemDefault()
        val current = SettingsRepository.current(saved, now, zone) ?: return AppState.Onboarding
        return AppState.Settings(
            current = current,
            today = now.atZone(zone).toLocalDate(),
            pastDays = pastDays(UsageDay.at(now, zone).key, saved.history),
        )
    }

    private fun readApps(): AppChoices {
        val classifier = AppClassifier(SystemRolesResolver(getApplication()).resolve())
        val listed = InstalledApps(getApplication()).launchable().groupBy { classifier.exemptListing(it.pkg) }
        return AppChoices(
            alwaysExempt = listed[ExemptListing.ALWAYS_EXEMPT].orEmpty(),
            selectable = listed[ExemptListing.SELECTABLE].orEmpty(),
        )
    }
}
