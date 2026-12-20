# 이슈 #13: 첫 화면과 7일 기록

먼저 공통 파일 [`common.md`](common.md)를 읽는다.

## Task 9: 첫 화면과 마무리 (PR 7)

**Files:**
- Create: `ui/HomeScreen.kt`
- Modify: `ui/MainActivity.kt`, `ui/AppViewModel.kt`, `docs/device-checklist.md`, `README.md`(설치 방법과 탈출구 설명)

**Interfaces:**
- Consumes: [`11-service-blocking.md`](11-service-blocking.md)의 `LimitService`, `DataStoreSettings.flow`(기록). [`10-limit-engine.md`](10-limit-engine.md)의 `EngineState`, `Persisted`, `DayRecord`. [`9-usage-rules.md`](9-usage-rules.md)의 `UsageDay`. [`12-setup-settings.md`](12-setup-settings.md)가 만드는 `AppViewModel`. [`8-device-probe.md`](8-device-probe.md)의 `Permissions`.

정해 둔 것:
- 첫 화면: 오늘 사용일의 `사용 시간 H시간 M분`과 `남은 시간 H시간 M분`을 크게, 차단 중이면 `차단 중 · HH:MM에 풀립니다`. 아래에 지난 7 사용일의 막대(날짜 라벨, 일일 한도 선). 기록이 없는 날은 빈 칸으로 둔다.
- 필수 권한이 꺼져 있으면 첫 화면 맨 위에 `측정이 멈췄습니다` 띠와 권한 열기 버튼을 보여준다.
- 앱을 열 때 `onboarded`이면 `LimitService.start`를 부른다(강제 종료 뒤 복귀 경로).
- `README.md`에 설치 명령, 필요한 권한, "급할 때는 앱을 강제 종료하거나 삭제한다"를 적는다.

- [ ] **Step 1:** 구현한다.
- [ ] **Step 2:** `./gradlew :core:test :app:testDebugUnitTest :app:assembleDebug`. Expected: PASS, `BUILD SUCCESSFUL`.
- [ ] **Step 3:** 앱 데이터를 지우고(`adb shell pm clear app.phonelimit`) 새로 설치한 것처럼 본인 폰에서 확인해 `docs/device-checklist.md`에 결과를 적는다. 12번이 말하는 Task 7 목록은 [`11-service-blocking.md`](11-service-blocking.md)에 있다.

  1. 첫 설정에서 권한 세 개를 켜기 전에는 다음으로 넘어갈 수 없다.
  2. 예외 앱 화면에 전화와 설정이 `항상 예외`로 보이고 끌 수 없다.
  3. 일일 한도 화면에 지난 7일 평균과 그 80% 제안값이 보인다.
  4. 첫 설정을 마치면 설치 전에 쓴 시간도 오늘 사용 시간에 들어 있다.
  5. 설정에서 한도를 늘리면 `예약`으로 보이고 오늘의 남은 시간은 그대로다. `예약 취소`가 된다.
  6. 한도를 줄이면 남은 시간이 즉시 줄어든다.
  7. 예외 앱을 추가하면 `다음 사용일부터`로 보이고 차단 중에는 그 앱이 여전히 덮인다.
  8. 예외 앱을 빼면 즉시 그 앱 사용이 세어지고, 빼기 전에 쓴 시간은 더해지지 않는다.
  9. 남은 시간이 30분, 5분일 때 알림이 한 번씩 온다.
  10. 다음 날 4시 이후 사용 시간이 0에서 시작하고, 어제의 막대가 생기며, 예약한 변경이 적용되어 있다.
  11. 앱을 삭제할 수 있다(설정 > 앱 > 삭제가 막히지 않는다).
  12. Task 7 목록의 2, 5, 10, 11번을 최종 빌드로 다시 확인한다.

- [ ] **Step 4:** 커밋 `feat: 첫 화면과 7일 기록 추가`. 확인 결과를 PR 본문에 요약해 PR을 열고 멈춘다.
- [ ] **Step 5:** 병합 뒤 이슈 #13의 완료 조건대로 실사용 검증 일수(스펙 5.9)를 묻는다.
