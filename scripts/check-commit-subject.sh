#!/bin/sh
# 커밋 메시지 첫 줄의 규칙. commit-msg 훅과 PR 검사가 함께 쓴다.
# 사용법: sh scripts/check-commit-subject.sh <첫 줄>

# 기준은 docs/agents/git-workflow.md의 "브랜치" 절이다.
types='feat fix refactor test docs chore'

subject=$1

# 병합 커밋의 기본 메시지는 git과 GitHub가 정한다.
case $subject in
  "Merge "*) exit 0 ;;
esac

for type in $types; do
  case $subject in
    "$type: "[![:space:]]*) exit 0 ;;
  esac
done

cat >&2 <<MESSAGE
커밋 메시지의 첫 줄이 형식에 맞지 않는다: $subject
  기대하는 형식: <type>: <한국어 요약>
  허용되는 type: $types
  예: feat: 차단 화면 오버레이 추가
MESSAGE
exit 1
