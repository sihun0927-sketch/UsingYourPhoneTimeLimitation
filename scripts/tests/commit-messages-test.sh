#!/bin/sh
# 커밋 메시지 검사의 테스트. 임시 저장소에 훅을 연결하고 실제 git 명령으로 확인한다.
# 실행: sh scripts/tests/commit-messages-test.sh
set -u

root=$(cd "$(dirname "$0")/../.." && pwd)
work=$(mktemp -d)
trap 'rm -rf "$work"' EXIT
failures=0

pass() { echo "ok   - $1"; }
fail() {
  echo "FAIL - $1"
  sed 's/^/       /' "$work/output"
  failures=$((failures + 1))
}

expect_accept() {
  name=$1
  shift
  if "$@" >"$work/output" 2>&1; then pass "$name"; else fail "$name"; fi
}

# 실패한 것만으로는 부족하다. 안내에 $2가 들어 있어야 검사가 거부한 것이다.
expect_reject() {
  name=$1
  expected=$2
  shift 2
  if "$@" >"$work/output" 2>&1; then
    fail "$name"
  elif grep -qF -- "$expected" "$work/output"; then
    pass "$name"
  else
    fail "$name"
  fi
}

commit() { git commit --allow-empty -m "$1"; }

git init -q -b main "$work/repo"
cp -R "$root/.githooks" "$root/scripts" "$work/repo/"
cd "$work/repo" || exit 1
git config user.name test
git config user.email test@example.com
git config core.hooksPath .githooks

format='<type>: <한국어 요약>'

expect_reject '형식이 없는 메시지는 거부하고 형식을 알려준다' "$format" commit '잘못된 메시지'

expect_accept '형식에 맞는 메시지는 통과한다' commit 'docs: 설명 보완'

for type in feat fix refactor test docs chore; do
  expect_accept "$type 은 허용된 type이다" commit "$type: README.md 보완"
done
expect_reject '목록에 없는 type은 거부하고 목록을 알려준다' 'feat fix refactor test docs chore' commit 'feature: 설명 보완'
expect_reject '콜론 뒤에 공백이 없으면 거부한다' "$format" commit 'docs:설명 보완'
expect_reject '콜론 뒤의 공백이 둘이면 거부한다' "$format" commit 'docs:  설명 보완'
expect_reject '요약이 비면 거부한다' "$format" commit 'docs: '
expect_reject '본문만 형식에 맞으면 거부한다' "$format" commit '잘못된 메시지

docs: 설명 보완'
expect_reject 'git revert의 기본 메시지는 예외가 아니다' "$format" commit 'Revert "docs: 설명 보완"'

# 편집기로 쓰는 커밋: 주석과 빈 줄이 첫 줄보다 앞에 있어도 git이 지운 뒤의 첫 줄을 본다.
printf '\n# 안내 주석\ndocs: 편집기로 쓴 메시지\n' >"$work/edited"
expect_accept '편집기의 주석과 빈 줄은 건너뛴다' \
  env GIT_EDITOR="cp '$work/edited'" git commit --allow-empty

git checkout -q -b topic
commit 'feat: 브랜치 작업' >/dev/null 2>&1
git checkout -q main
expect_accept '병합 커밋은 통과한다' git merge --no-ff --no-edit topic

# PR 범위 검사. 훅을 건너뛴 커밋을 만들어 확인한다.
check_range() { sh scripts/check-commit-range.sh "$1" "$2"; }
skip_hook() { git commit --no-verify --allow-empty -m "$1" >/dev/null 2>&1; }

base=$(git rev-parse HEAD)
git checkout -q -b good
skip_hook 'feat: 첫 번째'
skip_hook 'fix: 두 번째'
expect_accept '형식에 맞는 커밋만 있는 범위는 통과한다' check_range "$base" good

git checkout -q -b bad
skip_hook '잘못된 커밋 하나'
first_bad=$(git rev-parse --short HEAD)
skip_hook 'docs: 형식에 맞는 마지막 커밋'
expect_reject '중간의 잘못된 커밋을 찾아 알려준다' "$first_bad" check_range "$base" bad
skip_hook 'feature: 잘못된 커밋 둘'
expect_reject '잘못된 커밋이 여럿이어도 첫 커밋을 알려준다' "$first_bad" check_range "$base" bad
expect_reject '잘못된 커밋이 여럿이면 마지막 커밋도 알려준다' "$(git rev-parse --short HEAD)" check_range "$base" bad

git checkout -q -b merged good
git checkout -q -b side "$base"
skip_hook 'docs: 옆 브랜치'
git checkout -q merged
git merge -q --no-ff --no-verify -m '메시지를 바꾼 병합' side
expect_accept '병합 커밋은 메시지와 관계없이 범위 검사에서 뺀다' check_range "$base" merged

git checkout -q -b split "$base"
skip_hook 'docs:
둘째 줄'
expect_reject '첫 줄이 다음 줄과 이어져 형식에 맞아 보여도 거부한다' "$format" check_range "$base" split
expect_reject '없는 커밋을 주면 통과시키지 않는다' 'no-such' check_range "$base" no-such

echo
if [ "$failures" -gt 0 ]; then
  echo "실패 $failures개"
  exit 1
fi
echo '모두 통과'
