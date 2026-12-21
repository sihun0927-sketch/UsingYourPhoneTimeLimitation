# UsingYourPhoneTimeLimitation

## 빌드 환경 설치 (Windows)

저장소 루트의 PowerShell에서 실행한다.

```powershell
powershell -ExecutionPolicy Bypass -File scripts\setup-android-env.ps1
```

JDK와 Android SDK를 설치하고 사용자 환경 변수 `ANDROID_HOME`과 PATH를 설정한다. 이미 설치된 것은 건너뛴다. 설치할 버전은 스크립트 맨 위에 있다.

- JDK를 설치할 때 관리자 권한을 묻는 창이 뜰 수 있다.
- SDK를 설치하기 전에 라이선스 동의를 묻는다. 거절하면 SDK를 설치하지 않고 끝난다.

끝나면 **터미널과 Orca를 다시 연다.** 환경 변수는 새로 시작한 프로그램에만 적용된다.

## 커밋 메시지 훅 연결

클론마다 저장소 루트에서 한 번 실행한다. 워크트리는 저장소 설정을 함께 쓰므로 따로 실행하지 않는다.

```
git config core.hooksPath .githooks
```

형식(`docs/agents/git-workflow.md`의 "커밋" 절)에 맞지 않는 커밋 메시지를 거부한다. 훅을 건너뛴 커밋은 PR의 `commit-messages` 검사가 잡는다.

훅이나 검사 스크립트를 바꾸면 Git Bash에서 테스트를 실행한다: `sh scripts/tests/commit-messages-test.sh`

