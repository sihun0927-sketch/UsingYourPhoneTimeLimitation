#!/bin/sh
# <base>에는 없고 <head>에는 있는 커밋의 메시지를 모두 검사한다. 병합 커밋은 뺀다.
# 사용법: sh scripts/check-commit-range.sh <base> <head>
set -eu

check="$(dirname "$0")/check-commit-subject.sh"
commits=$(git rev-list --no-merges --reverse "$1..$2")
failed=0

for commit in $commits; do
  # %s는 이어진 여러 줄을 한 줄로 합치므로 쓰지 않는다.
  subject=$(git log -1 --format=%B "$commit" | git stripspace | head -n 1)
  if ! sh "$check" "$subject"; then
    echo "  커밋: $(git rev-parse --short "$commit")" >&2
    failed=1
  fi
done

exit "$failed"
