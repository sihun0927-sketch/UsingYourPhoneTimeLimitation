## 저장소 규칙

### 브랜치

- `main`은 항상 빌드와 단위 테스트가 통과하는 상태다.
- 코드 작업은 이슈 하나에 브랜치 하나로 한다. 최신 `main`에서 만들고, 이름은 `<type>/<이슈번호>-<영문-설명>`이다(예: `feat/12-block-overlay`).
- `type`은 `feat`, `fix`, `refactor`, `test`, `docs`, `chore` 중 하나다.
- `main`에 직접 커밋하는 것은 문서만 바꾸는 변경(`*.md`, `docs/`)뿐이다.
- 브랜치가 `main`보다 뒤처지면 `main`을 그 브랜치에 merge해서 맞춘다. push한 커밋은 고쳐 쓰지 않고 새 커밋을 쌓는다. force-push(`--force`, `--force-with-lease`)는 어떤 브랜치에도 쓰지 않는다.

### 병합

- 코드 변경은 PR을 거쳐 `main`에 들어간다. PR 본문에 `Closes #<이슈번호>`를 적는다.
- 병합 조건: 그 브랜치에서 빌드와 단위 테스트가 통과했고, 기기에서만 확인되는 변경이면 실제 폰에서 확인한 결과를 PR에 적었다.
- 병합 방식은 merge commit이다(`gh pr merge --merge`). 병합한 브랜치는 지운다.
- 에이전트는 PR을 열고 멈춘다. push, PR 병합, 브랜치 삭제는 본인이 요청할 때 한다.

### 커밋

- 메시지 형식은 `<type>: <한국어 요약>`이다(예: `feat: 차단 화면 오버레이 추가`).
- 서명 키(`*.jks`, `*.keystore`), `local.properties`, 빌드 산출물은 `.gitignore`에 둔다.

## Agent skills

### Issue tracker

Issues live in this repo's GitHub Issues (via the `gh` CLI). See `docs/agents/issue-tracker.md`.

### Triage labels

Default five-label vocabulary (`needs-triage`, `needs-info`, `ready-for-agent`, `ready-for-human`, `wontfix`). See `docs/agents/triage-labels.md`.

### Domain docs

Single-context: one `GLOSSARY.md` and `docs/adr/` at the repo root. See `docs/agents/domain.md`.
