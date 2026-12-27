---
type: "case"
project: "Komelia"
date: "2026-12-28"
session: 1
summary: "v0.2.25 실기기에서도 비행기 모드 자동 오프라인이 안 되던 문제: 저장 데이터 조회·예외 판별·화면 모델 교체 경합 수정"
tool: "Claude Code"
model: "claude-opus-5-5"
tokens: ""
skills: ""
free_llm: ""
applied: "병합 전 (menkinds/Komelia)"
tags: ["case", "Komelia"]
hub: "[[gbrain-notes/bossard/project-logs/Komelia/AI_CASE_LOG.md|AI_CASE_LOG]]"
pair: "[[Komelia-2026-12-28-1-handoff]]"
prev: "[[Komelia-2026-12-26-1-case]]"
next: "[[Komelia-2026-12-28-2-case]]"
---

# 2026-12-28 — v0.2.25 실기기 비행기 모드 자동 오프라인 실패 수정

- 목표/요청: PR #41(v0.2.25) 설치 후 온라인 로그인·다운로드까지 했는데도 비행기 모드에서 `Login error: UnknownHostException` 화면에 막히는 문제의 실제 원인 수정.
- 도구: Claude Code (claude-runner 헤드리스 세션)
- 모델: claude-opus-5-5
- 토큰 사용량: 기록 안 함
- 핵심 프롬프트(원문):
  > Fix the real-device Android bug in `menkinds/Komelia` (PAGES) where `v0.2.25` (which includes PR #41, commit `0a32057a`) STILL fails to enter offline mode in airplane mode even after the user installed `v0.2.25`, opened it online, logged in, and downloaded books.
- 진행 내용:
  1. 오류 화면 문구로 화면·모델을 찾음(PR #41이 고친 같은 화면).
  2. 실제 SQLite로 저장→조회 테스트를 먼저 돌려 DB 계층은 정상임을 확인.
  3. 남은 후보(엄격한 주소 조회, 화면 모델 교체 경합, 복원 경로의 저장 누락, 감싼 예외)를 모두 고치고 각각 재현 테스트 작성.
- 막힌 점 · 실패와 원인: 실기기 DB·로그를 볼 수 없어 하나로 확정 못 함. 그래서 하나만 고치지 않고 후보를 모두 막음.
- 결과물: 작업 브랜치 커밋(병합·릴리스 전, 실기기 확인 전).

## 연결
- 허브: [[gbrain-notes/bossard/project-logs/Komelia/AI_CASE_LOG.md|AI_CASE_LOG]]
- 짝: [[Komelia-2026-12-28-1-handoff]]
- 이전: [[Komelia-2026-12-26-1-case]]
- 다음: [[Komelia-2026-12-28-2-case]]
