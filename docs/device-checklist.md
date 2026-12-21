# 기기 확인 기록

기기에서만 확인되는 항목과 그 결과를 적는다.

## 기기

- 기종: SM-N981N (`adb shell getprop ro.product.model`)
- 안드로이드 버전: 13 (`adb shell getprop ro.build.version.release`)

## 이슈 #7: 빈 앱

- [x] 2026-12-21: `./gradlew :app:installDebug`로 설치했고, 앱을 열면 `폰 사용 한도`가 보인다.
