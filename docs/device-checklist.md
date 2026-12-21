# 기기 확인 기록

기기에서만 확인되는 항목과 그 결과를 적는다.

## 기기

- 기종: SM-N981N (`adb shell getprop ro.product.model`)
- 안드로이드 버전: 13 (`adb shell getprop ro.build.version.release`)

## 이슈 #7: 빈 앱

- [x] 2026-12-21: `./gradlew :app:installDebug`로 설치했고, 앱을 열면 `폰 사용 한도`가 보인다.

## 이슈 #8: 기기 확인

항목과 통과 기준은 [`8-device-probe.md`](superpowers/plans/mvp/8-device-probe.md)의 Step 5에 있다.

- [x] 1. 제한된 설정 (2026-12-21, 에이전트): 통과. adb로 설치한 상태에서 사용 정보 접근과 다른 앱 위에 표시의 스위치가 막혀 있지 않았고, 설정 화면에서 켠 뒤 디버그 화면에 둘 다 `켜짐`으로 보였다. 제한된 설정을 푸는 안내는 이 폰에서 필요 없다. 사용 정보 접근은 이 앱의 화면이 바로 열리고, 다른 앱 위에 표시는 앱 목록이 이 앱의 위치까지 스크롤되어 열린다.
- [x] 2. 역할 (2026-12-21, 에이전트): 통과. `역할 보기`의 결과를 `telecom get-default-dialer`, `cmd package query-services`, `cmd package resolve-activity`의 출력과 견줬다.
  - `alwaysExempt`: 기본 전화 앱 `com.samsung.android.dialer`, 통화 중 화면 `com.samsung.android.incallui`, 설정 `com.android.settings`, 긴급 통화 `com.samsung.android.app.telephonyui`, 긴급 정보 `com.samsung.android.emergency`. 통화 화면이 있는 `com.skt.prod.dialer`와, 본인이 항상 예외로 두기로 정한 블루투스 `com.android.bluetooth`도 들어간다. `InCallService`를 구현했지만 통화 화면이 없는 구글 앱, Play 서비스, 빅스비는 빠진다.
  - `home`: `com.sec.android.app.launcher`.
  - `uncounted`: `app.phonelimit`, `com.android.systemui`, `com.google.android.packageinstaller`, `com.google.android.permissioncontroller`, `com.sec.android.app.clockpackage`.
- [x] 3. 이벤트 (2026-12-21, 조작은 본인, `최근 이벤트` 목록 확인은 에이전트): 통과. 앱 두 개를 오가고, 화면을 껐다 켜고, 잠금을 푼 조작이 실제 순서대로 보인다. `AppResumed`, `AppPaused`, `ScreenOn`, `ScreenOff`, `KeyguardShown`, `KeyguardHidden`이 모두 왔고, 오지 않은 종류는 없다. `DeviceShutdown`은 이 항목에서 보지 않았다.
  - 화면을 끌 때: `ScreenOff` 뒤에 `KeyguardShown`과 앱의 `AppPaused`가 0.3~0.8초 늦게 온다. 둘의 순서는 일정하지 않다.
  - 잠금을 풀 때: 앱의 `AppResumed`가 `KeyguardHidden`보다 먼저 온다.
- [x] 4. 오버레이 (2026-12-21, 에이전트): 통과. 시계 앱이 앞에 있을 때 `app.phonelimit`의 `APPLICATION_OVERLAY` 창이 전체 화면(1080x2400)으로 보였다. 덮인 동안 `스톱워치` 탭 자리를 탭해도 걷힌 뒤 화면은 `알람` 탭 그대로였고, 걷힌 뒤 같은 자리를 탭하면 `스톱워치`로 바뀌었다. 창은 걷힌 뒤 남지 않았다.
  - 설정 앱 위에서는 시스템이 다른 앱의 오버레이를 숨긴다(`mForceHideNonSystemOverlayWindow=true`). 이때는 터치도 설정 앱에 전달된다. 설정은 항상 예외 앱이라 차단에는 영향이 없다.
- [ ] 5. 오버레이 중 전화 수신 (사람): 확인하지 못함(2026-12-21). 오버레이는 떴지만 폰의 음성 통신망이 서비스 안 됨(`OUT_OF_SERVICE`) 상태이고, 그 시간에 전화가 온 기록이 없다. 본인이 이슈 #11의 기기 확인 5번(차단 중 전화 받기)으로 미루기로 정했다.
