---
type: "case"
project: "Komelia"
date: "2026-12-28"
session: 2
summary: "v0.2.26 실기기 오류 로그의 SQLITE_CONSTRAINT_FOREIGNKEY로 진짜 원인 확정: 공유 라이브러리 외래 키가 다운로드와 오프라인 사용자 저장을 모두 롤백"
tool: "Claude Code"
model: "claude-opus-5-5"
tokens: ""
skills: ""
free_llm: ""
applied: "병합 전 (menkinds/Komelia)"
tags: ["case", "Komelia"]
hub: "[[gbrain-notes/bossard/project-logs/Komelia/AI_CASE_LOG.md|AI_CASE_LOG]]"
pair: "[[Komelia-2026-12-28-2-handoff]]"
prev: "[[Komelia-2026-12-28-1-case]]"
next: ""
---

# 2026-12-28 (2) — 공유 라이브러리 외래 키 오류로 다운로드·오프라인 저장 실패

- 목표/요청: v0.2.26 실기기 오프라인 로그의 `SQLITE_CONSTRAINT_FOREIGNKEY`(`INSERT INTO USER_LIBRARY_SHARING`) 근본 수정. 다운로드와 오프라인 사용자 저장이 둘 다 롤백되던 문제.
- 도구: Claude Code (claude-runner 헤드리스 세션)
- 모델: claude-opus-5-5
- 토큰 사용량: 기록 안 함
- 핵심 프롬프트(원문):
  > Fix the real-device SQLite foreign key crash (`SQLITE_CONSTRAINT_FOREIGNKEY` on `INSERT INTO USER_LIBRARY_SHARING (user_id, library_id)`) in `menkinds/Komelia` (PAGES, `v0.2.26`) that causes BOTH offline book downloads AND offline user persistence to fail and roll back.
- 진행 내용:
  1. 스키마(V1)에서 `library_id → LIBRARY` 외래 키 확인, 사용자 저장이 서버 공유 목록 전체를 넣는 것 확인.
  2. 공유 라이브러리 10개 중 1개만 받은 사용자로 실제 SQLite 테스트를 쓰고, 수정 없이 실기기와 같은 오류로 실패함을 확인.
  3. V2 마이그레이션으로 외래 키 제거(행 보존), 저장 실패를 앱 오프라인 로그에도 남김.
- 막힌 점 · 실패와 원인: 앞선 두 세션(#41, #42)은 공유 목록이 빈 관리자 사용자로만 테스트해 "DB 정상"이라 판단했음. 실기기 오류 로그 한 줄이 바로 원인을 보여 줌.
- 교훈: 실기기 로그·오류 화면을 먼저 받으면 추측 수정을 줄일 수 있음. 테스트 데이터는 실제 계정 조건(제한된 공유 등)과 맞춰야 함. 실패를 경고 로그로만 삼키면 사용자는 증상만 봄.
- 결과물: 작업 브랜치 커밋(병합·릴리스 전, 실기기 확인 전).

## 연결
- 허브: [[gbrain-notes/bossard/project-logs/Komelia/AI_CASE_LOG.md|AI_CASE_LOG]]
- 짝: [[Komelia-2026-12-28-2-handoff]]
- 이전: [[Komelia-2026-12-28-1-case]]
- 다음:
