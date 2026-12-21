## 저장소 규칙

- 커밋, 브랜치, push, PR 작업 전에 `docs/agents/git-workflow.md`를 읽는다.
- 에이전트는 PR을 열고 멈춘다. push와 PR 병합은 본인이 요청할 때 한다.
- `main`에는 force-push하지 않고, `--force`는 어떤 브랜치에도 쓰지 않는다.

## 명령

- 빌드: `./gradlew :app:assembleDebug`
- 단위 테스트: `./gradlew :core:test :app:testDebugUnitTest`
- 기기 설치: `./gradlew :app:installDebug`

## 코드 검토

- 코드를 검토할 때 `CODING_STANDARDS.md`를 읽는다.

## Agent skills

### Issue tracker

Issues live in this repo's GitHub Issues (via the `gh` CLI). See `docs/agents/issue-tracker.md`.

### Triage labels

Default five-label vocabulary (`needs-triage`, `needs-info`, `ready-for-agent`, `ready-for-human`, `wontfix`). See `docs/agents/triage-labels.md`.

### Domain docs

Single-context: one `GLOSSARY.md` and `docs/adr/` at the repo root. See `docs/agents/domain.md`.
