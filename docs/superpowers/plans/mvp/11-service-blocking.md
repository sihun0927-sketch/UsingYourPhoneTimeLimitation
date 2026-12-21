# 이슈 #11: 차단 서비스와 차단 화면

먼저 공통 파일 [`common.md`](common.md)를 읽는다.

## Task 6B: 저장소 어댑터 (PR 5 시작)

**Files:**
- Create: `data/DataStoreSettings.kt`, `data/PersistedJson.kt`
- Modify: `Persisted`와 그 안의 타입(`LimitState`, `PendingLimit`, `ExemptChange`, `DayRecord`)이 있는 `core` 파일(직렬화 표시 추가)
- Test: `app/src/test/java/app/phonelimit/data/PersistedJsonTest.kt`

**Interfaces:**
- Consumes: [`10-limit-engine.md`](10-limit-engine.md)의 `SettingsStore`, `Persisted`, `DayRecord`. [`9-usage-rules.md`](9-usage-rules.md)의 `LimitState`, `PendingLimit`, `ExemptChange`.
- Produces:

```kotlin
class DataStoreSettings(context: Context) : SettingsStore { val flow: Flow<Persisted> }
object PersistedJson { fun encode(p: Persisted): String; fun decode(s: String?): Persisted }
```

정해 둔 것:
- `Persisted`는 JSON 문자열 하나로 DataStore의 키 하나에 저장한다. `decode(null)`과 해석할 수 없는 문자열은 `Persisted()`를 돌려준다.
- 직렬화 표시는 `core`의 타입에 직접 붙인다(Global Constraints). 필드와 시그니처는 바꾸지 않는다. `java.time` 타입을 JSON으로 옮기는 방법은 구현자가 정하되 `core`가 안드로이드에 의존하지 않게 한다.

- [ ] **Step 1: 실패하는 테스트를 쓴다.**

```kotlin
// PersistedJsonTest
// 왕복: 모든 필드를 채운 Persisted(예약된 한도, 변경 2개, 기록 2개, fired {30}, firedDay와 lastBlockedDay(둘 다 날짜가 아니라 사용일의 시작 시각, Instant)) → decode(encode(p)) == p
// decode(null) == Persisted(); decode("깨진 문자열") == Persisted()
```

- [ ] **Step 2:** 테스트 실행. Expected: 컴파일 실패.
- [ ] **Step 3:** 두 파일을 구현한다.
- [ ] **Step 4:** `./gradlew :core:test :app:testDebugUnitTest :app:assembleDebug`. Expected: PASS, `BUILD SUCCESSFUL`.
- [ ] **Step 5:** 커밋 `feat: 설정 저장소 어댑터 추가`.

---

## Task 7: 서비스, 알림, 차단 화면 (PR 5 끝)

**Files:**
- Create: `service/LimitService.kt`, `service/BlockOverlay.kt`, `service/Notifications.kt`, `service/BootReceiver.kt`
- Modify: `docs/device-checklist.md`, `app/src/main/AndroidManifest.xml`, `core/LimitEngine.kt`(`EngineState`에 현재 앱을 더한다. 값은 `UsageSnapshot.foreground`다), `ui/MainActivity.kt`(Task 6A의 임시 디버그 화면에서 `오버레이 시험`을 빼고 "한도 1분으로 시작" 버튼과 현재 `EngineState` 표시를 더한다. 처음부터 다시 재생한 사용 시간과 현재 앱을 `EngineState`의 값 옆에 보여 준다)

**Interfaces:**
- Consumes: [`10-limit-engine.md`](10-limit-engine.md)의 `LimitEngine`, `EngineState`, `Persisted`. [`9-usage-rules.md`](9-usage-rules.md)의 `Config`, `UsageDay`, `AppClassifier`, `ExemptTimeline`, `UsageReplayer`, `UsageSnapshot`. [`8-device-probe.md`](8-device-probe.md)의 `UsageEventSource`, `SystemRoles`, `SystemRolesResolver`, `Permissions`. 이 파일 Task 6B의 `DataStoreSettings`.
- Produces:

```kotlin
class LimitService : Service() {
    companion object {
        val state: StateFlow<EngineState?>
        fun start(context: Context)
    }
}
class BlockOverlay(context: Context) { fun show(resetAt: Instant); fun hide() }
object Notifications {
    const val ONGOING_ID = 1
    fun ensureChannels(c: Context)
    fun ongoing(c: Context, s: EngineState?): Notification
    fun warn(c: Context, remaining: Duration)
    fun permissionNeeded(c: Context)
}
```

정해 둔 것:
- 서비스는 `foregroundServiceType="specialUse"`이고 `START_STICKY`다. Manifest에 `PROPERTY_SPECIAL_USE_FGS_SUBTYPE` 값으로 `screen time self-limit`를 넣는다.
- 화면이 켜져 있는 동안만 `Config.POLL_INTERVAL_MS`마다 `engine.tick(Instant.now())`를 부른다. `ACTION_SCREEN_OFF`에서 반복을 멈추고 오버레이를 걷으며, `ACTION_SCREEN_ON`과 `ACTION_USER_PRESENT`에서 다시 시작한다.
- roles는 서비스 시작과 `ACTION_PACKAGE_ADDED`/`REMOVED`/`CHANGED` 수신 때 다시 알아낸다.
- `tick` 결과 처리: `cover`이면 `overlay.show(day.end)`, 아니면 `hide()`. `warningMinutes`가 있으면 `Notifications.warn(remaining)`. `measuring`이 거짓이거나 `Permissions.canOverlay`가 거짓이면 `permissionNeeded`. 상시 알림은 분 단위 표시가 바뀔 때만 갱신한다.
- 오버레이는 `TYPE_APPLICATION_OVERLAY`, 전체 화면, 불투명 배경의 일반 `View`(Compose 아님)다. 터치를 아래 앱에 넘기지 않는다. 내용: `오늘의 사용 시간을 모두 썼습니다`, `HH:MM에 다시 쓸 수 있습니다`(초기화 시각), `홈으로` 버튼(`CATEGORY_HOME` 인텐트 실행). 그 외 조작은 없다.
- 알림 문구: 상시 `남은 사용 시간 H시간 M분`, 차단 중 `차단 중 · HH:MM에 풀립니다`, 사전 경고 `사용 시간이 M분 남았습니다`(M은 실제 남은 분), 권한 `측정이 멈췄습니다. 눌러서 권한을 다시 켜 주세요`(누르면 앱이 열린다).
- 채널: 상시는 `IMPORTANCE_LOW`, 사전 경고와 권한 안내는 `IMPORTANCE_HIGH`.
- `BootReceiver`는 `BOOT_COMPLETED`에서 저장값의 `onboarded`가 참이면 `LimitService.start`를 부른다.

- [ ] **Step 1:** 네 파일, Manifest, 임시 디버그 화면을 구현한다.
- [ ] **Step 2:** `./gradlew :core:test :app:testDebugUnitTest :app:assembleDebug`. Expected: PASS, `BUILD SUCCESSFUL`.
- [ ] **Step 3:** `./gradlew :app:installDebug` 뒤 본인 폰에서 아래 목록을 항목마다 적힌 몫대로 하나씩 확인하고(공통 파일의 [기기 확인의 몫](common.md#기기-확인의-몫)), 각 항목의 결과(통과/실패와 본 것)를 `docs/device-checklist.md`에 적는다. 실패한 항목은 고친 뒤 다시 확인한다. 다만 15~17번이 실패하면 이 이슈(#11)에서 고치지 않고, 본 것을 `docs/device-checklist.md`에 적고 버그 이슈를 낸다. 15, 16번은 화면을 끄는 13번보다 먼저 한다.

  1. **[에이전트]** 권한 세 개를 켜고 한도 1분으로 시작하면 상시 알림에 남은 시간이 보인다.
     - 통과: 알림 목록에 `남은 사용 시간 H시간 M분`이 있다.
  2. **[에이전트]** 일반 앱을 1분 쓰면 그 앱 위에 차단 화면이 뜬다(지연 2초 이내).
     - 통과: 일반 앱을 앞에 둔 채 남은 사용 시간이 다 지난 뒤 2초 안에 "덮임"이 보인다.
  3. **[에이전트]** 차단 화면에서 터치가 아래 앱에 전달되지 않는다. `홈으로`를 누르면 홈 화면이 보인다.
     - 통과: 계산기가 "덮임"일 때 숫자 버튼 자리를 탭해도 "덮임"이 유지된다. `홈으로`를 탭하면 "앞에 있는 앱"이 홈 앱이고 "덮임"이 아니다. 이어서 `am force-stop app.phonelimit`으로 차단을 걷고 계산기를 열면 그 숫자가 입력되어 있지 않고, 같은 자리를 탭하면 입력된다. 끝나면 앱을 열어 다시 시작한다.
  4. **[에이전트]** 차단 중 홈 화면, 설정, 전화 앱은 열린다. 다른 일반 앱은 다시 덮인다.
     - 통과: 홈 화면, 설정, 전화 앱을 차례로 열면 각각이 "앞에 있는 앱"이고 "덮임"이 아니다. 다른 일반 앱을 열면 "덮임"이다.
  5. **[사람]** 차단 중 다른 폰으로 전화를 걸면 수신 화면이 가려지지 않고 받을 수 있으며, 통화 중 화면도 가려지지 않는다.
  6. **[에이전트]** 차단 중 음악이나 영상의 소리는 덮인 뒤에도 계속 난다.
     - 통과: "덮임"이 보이는 동안 `dumpsys media_session`에서 그 앱의 재생 상태가 `PLAYING`이다. 소리를 귀로 듣는 대신 이것으로 친다.
  7. **[에이전트]** 차단 중 덮인 앱의 알림을 누르면 앱이 열렸다가 다시 덮인다.
     - 통과: 알림을 탭하면 "앞에 있는 앱"이 그 앱으로 바뀌고, 이어서 "덮임"이 보인다.
  8. **[에이전트]** 화면 분할로 일반 앱 두 개를 띄우면 덮인다.
     - 통과: `dumpsys window windows`에 두 앱의 창이 함께 보이는 상태에서 "덮임"이다.
  9. **[에이전트]** 최근 앱 목록에서 이 앱을 밀어 없애도 서비스가 살아 있거나 곧 되살아난다.
     - 통과: 밀어 없애고 1분 안에 `dumpsys activity services app.phonelimit`에 `LimitService`가 `isForeground=true`로 있고, 알림 목록에 상시 알림이 있다.
  10. **[에이전트]** 설정에서 이 앱을 강제 종료하면 차단이 풀린다. 앱을 다시 열면 같은 사용 시간으로 차단이 돌아온다.
      - 통과: 강제 종료 뒤 일반 앱을 열어도 "덮임"이 아니다. 앱을 다시 열면 디버그 화면의 사용 시간이 강제 종료 전의 값에서 이어지고(줄거나 0으로 돌아가지 않고), 일반 앱을 열면 "덮임"이다.
  11. **[사람]** 폰을 재부팅하면 앱을 열지 않아도 상시 알림이 다시 나타나고 차단이 유지된다.
  12. **[에이전트]** 사용 정보 접근을 끄면 권한 안내 알림이 뜬다. 다시 켜면 측정이 이어진다.
      - 통과: 끈 뒤 알림 목록에 `측정이 멈췄습니다. 눌러서 권한을 다시 켜 주세요`가 있다. 다시 켜면 디버그 화면의 `EngineState`에서 `measuring`이 참이고, 끄기 전의 사용 시간이 줄지 않았다.
  13. **[에이전트]** 화면을 끄고 10분 둔 뒤에도 사용 시간이 늘지 않는다.
      - 통과: 폰을 연결해 둔 채 차단 전 상태에서 화면을 끄고 10분 기다린다. 전원 버튼으로 화면만 켜고(잠금은 풀지 않는다) 몇 초 뒤 읽은 상시 알림의 남은 시간이 끄기 직전과 같다.
  14. **[사람]** 삼성의 절전(사용하지 않는 앱 절전)을 기본값으로 둔 채 하룻밤 뒤에도 서비스가 살아 있는지 본다. 죽었다면 필요한 절전 예외 설정을 적는다(Task 8의 안내 문구에 쓴다).
  15. **[에이전트]** 늦게 기록되는 이벤트: 일반 앱 두 개를 20번쯤 오간 뒤, 디버그 화면에서 엔진의 값과 처음부터 다시 재생한 값을 견준다.
      - 통과: 두 값의 사용 시간 차이가 1초 이내이고 현재 앱이 같다.
  16. **[에이전트]** 같은 사용일 안에서 시계가 앞으로 간다: 일반 앱을 앞에 둔 채 자동 시간 설정을 끄고 adb로 시계를 1시간 앞으로 옮긴다(`cmd alarm set-time`. 이 폰에서 되는지는 확인되지 않았다). 옮긴 뒤의 시각이 초기화 시각을 넘지 않는 때에 한다. 끝나면 자동 시간 설정을 다시 켠다.
      - 통과: 옮긴 직후 디버그 화면의 사용 시간이 옮기기 전 값에서 이어진다. 건너뛴 1시간이 더해지지 않는다.
  17. **[에이전트: 시계 옮기기와 관찰 / 사람: 재부팅과 잠금 해제]** 재부팅 직후 시계가 틀어져 있다: 자동 시간 설정을 끄고 시계를 이틀 앞으로 옮긴 채 재부팅한다. 잠금을 푼 뒤 자동 시간 설정을 켜서 시계를 되돌린다.
      - 통과: 되돌린 뒤 디버그 화면의 사용 시간과 차단 여부가 옮기기 전과 이어지고, `dumpsys activity services app.phonelimit`에 `LimitService`가 `isForeground=true`로 있다.

- [ ] **Step 4:** 커밋 `feat: 차단 서비스, 알림, 차단 화면 추가`. 확인 결과를 PR 본문에 요약해 PR을 열고 멈춘다.
