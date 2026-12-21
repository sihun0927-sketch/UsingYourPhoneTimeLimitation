# 이슈 #7: 빌드 환경과 빈 앱

먼저 공통 파일 [`common.md`](common.md)를 읽는다.

## Task 1: 빌드 환경과 빈 앱 (PR 1)

**Files:**
- Create: `settings.gradle.kts`, `build.gradle.kts`, `gradle/libs.versions.toml`, `gradlew`, `gradlew.bat`, `gradle/wrapper/*`, `.gitignore`, `core/build.gradle.kts`, `app/build.gradle.kts`, `app/src/main/AndroidManifest.xml`, `app/src/main/java/app/phonelimit/ui/MainActivity.kt`, `app/src/main/res/values/strings.xml`, `docs/device-checklist.md`, 병합된 매니페스트 검사(Gradle 검사 작업이든 단위 테스트든 구현자가 고른다)
- Modify: `CLAUDE.md` (빌드, 테스트, 설치 명령 세 줄을 독립된 `## 명령` 절로 추가)

**Interfaces:**
- Produces: 공통 파일의 Global Constraints에 있는 Gradle 명령 세 개가 동작하는 두 모듈(`core`, `app`) 프로젝트와, Global Constraints의 두 장치(모듈 경계, 병합된 매니페스트 검사). `MainActivity`는 Compose로 앱 이름만 표시한다.

- [ ] **Step 1:** 이슈 #7의 번호로 브랜치를 만든다.
- [ ] **Step 2:** 빌드 환경을 설치한다: 저장소 루트에서 `powershell -ExecutionPolicy Bypass -File scripts\setup-android-env.ps1`. 이미 설치된 것은 건너뛴다. 라이선스 동의를 물으면 본인이 직접 답해야 하므로 에이전트는 본인에게 실행을 요청한다. 선택한 AGP가 다른 JDK나 SDK 버전을 요구하면 스크립트 맨 위의 버전을 고치고 다시 실행한다. 끝나면 터미널과 Orca를 다시 연다. 확인: `java -version`과 `adb version`이 버전을 출력한다.
- [ ] **Step 3:** 프로젝트를 만든다. Gradle 배포판을 한 번 내려받아 `gradle wrapper`로 래퍼를 생성하고, 이후에는 `./gradlew`만 쓴다. `settings.gradle.kts`에 `core`와 `app` 두 모듈을 넣는다. `core/build.gradle.kts`는 Kotlin JVM 플러그인만 쓰는 모듈이고 kotlinx-coroutines, kotlinx-serialization, JUnit 4, kotlinx-coroutines-test를 넣는다. `app/build.gradle.kts`에 `core` 모듈 의존, `namespace = "app.phonelimit"`, `minSdk = 33`, Compose, JUnit 4, kotlinx-coroutines-test, DataStore Preferences, kotlinx-serialization-json을 넣는다.
- [ ] **Step 4:** 병합된 매니페스트 검사를 만든다. 검사할 것은 공통 파일의 Global Constraints에 있다.
- [ ] **Step 5:** `.gitignore`에 `local.properties`, `*.jks`, `*.keystore`, `build/`, `.gradle/`, `.idea/`, `*.apk`를 넣는다.
- [ ] **Step 6:** `./gradlew :app:assembleDebug`와 `./gradlew :core:test :app:testDebugUnitTest`를 실행한다. Expected: 둘 다 `BUILD SUCCESSFUL`.
- [ ] **Step 7:** 두 장치가 실제로 막는지 한 번씩 확인하고, 확인에 쓴 변경은 되돌린다. 본 출력을 PR 본문에 적는다.
  1. `core` 모듈에 `android.content.Context`를 import하는 임시 파일을 두고 빌드한다. Expected: 컴파일 실패.
  2. `app/src/main/AndroidManifest.xml`에 `INTERNET` 권한을 임시로 넣고 단위 테스트 명령을 실행한다. Expected: 검사 실패.
- [ ] **Step 8:** **[사람: USB 디버깅 켜기와 연결 / 에이전트: 연결 확인, 설치, 기종 기록]** 본인에게 폰의 USB 디버깅을 켜고 연결해 달라고 요청한 뒤 `adb devices`로 기기를 확인하고 `./gradlew :app:installDebug`를 실행한다. Expected: 폰에서 `폰 사용 한도` 앱이 열린다. `adb shell getprop ro.build.version.release`와 `ro.product.model`의 출력을 `docs/device-checklist.md` 첫머리에 기록한다.
  - 통과(에이전트 몫): `adb devices`에 폰이 `device` 상태로 있다(`unauthorized`나 `offline`이 아니다). 설치가 `BUILD SUCCESSFUL`로 끝나고, 앱을 실행하면 "앞에 있는 앱"이 `app.phonelimit`이다. 안드로이드 버전과 기종이 `docs/device-checklist.md` 첫머리에 있다. 몫과 따옴표로 묶은 관찰은 공통 파일의 [기기 확인의 몫](common.md#기기-확인의-몫)을 따른다.
- [ ] **Step 9:** 커밋(`chore: 안드로이드 프로젝트와 빌드 환경 추가`)하고 PR을 연 뒤 멈춘다.
