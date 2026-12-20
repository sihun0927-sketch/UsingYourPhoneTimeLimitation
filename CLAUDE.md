## 저장소 규칙

### 브랜치

- `main`은 항상 빌드와 단위 테스트가 통과하는 상태다.
- 코드든 문서든 모든 변경은 이슈 하나에 브랜치 하나로 한다. 최신 `origin/main`에서 만들고, 이름은 `<type>/<이슈번호>-<영문-설명>`이다(예: `feat/12-block-overlay`, `docs/15-glossary-terms`).
- `type`은 `feat`, `fix`, `refactor`, `test`, `docs`, `chore` 중 하나다. 문서만 바꾸는 변경(`*.md`, `docs/`)은 `docs`를 쓴다.
- push하기 전의 브랜치는 `origin/main` 위로 rebase해서 맞춘다.
- push한 브랜치는 혼자 작업하고 리뷰 전일 때만 rebase할 수 있으며, `git push --force-with-lease --force-if-includes`로 올린다.
- 리뷰가 시작됐거나 여럿이 쓰는 브랜치는 `origin/main`을 merge해서 맞춘다.
- `main`에는 force-push하지 않고, `--force`는 어떤 브랜치에도 쓰지 않는다.
- push가 거부되면 강제하지 않고 원격의 커밋을 먼저 확인한다.

### 병합

- 모든 변경은 PR을 거쳐 `main`에 들어간다. `main`에는 PR 병합으로만 커밋이 생긴다. PR 본문에 `Closes #<이슈번호>`를 적는다.
- 병합 조건: 그 브랜치에서 빌드와 단위 테스트가 통과했고, 기기에서만 확인되는 변경이면 실제 폰에서 확인한 결과를 PR에 적었다. 문서만 바꾼 PR은 빌드와 테스트 조건이 적용되지 않는다.
- 병합 방식은 merge commit이다(`gh pr merge --merge`).
- PR이 병합되면 그 브랜치를 로컬과 원격에서 모두 지운다(`git branch -d`, `git push origin --delete`). 병합된 것을 확인한 브랜치만 지운다.
- 에이전트는 PR을 열고 멈춘다. push와 PR 병합은 본인이 요청할 때 한다. 병합이 확인된 브랜치의 삭제는 요청 없이 한다.

### 커밋

- 메시지 형식은 `<type>: <한국어 요약>`이다(예: `feat: 차단 화면 오버레이 추가`).
- 서명 키(`*.jks`, `*.keystore`), `local.properties`, 빌드 산출물은 `.gitignore`에 둔다.

### 코드 검토

- 코드를 검토할 때 `CODING_STANDARDS.md`를 읽는다.

## Agent skills

### Issue tracker

Issues live in this repo's GitHub Issues (via the `gh` CLI). See `docs/agents/issue-tracker.md`.

### Triage labels

Default five-label vocabulary (`needs-triage`, `needs-info`, `ready-for-agent`, `ready-for-human`, `wontfix`). See `docs/agents/triage-labels.md`.

### Domain docs

Single-context: one `GLOSSARY.md` and `docs/adr/` at the repo root. See `docs/agents/domain.md`.
