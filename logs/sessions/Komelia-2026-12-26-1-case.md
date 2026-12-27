---
type: "case"
project: "Komelia"
date: "2026-12-26"
session: 1
summary: "오프라인에서 앱을 열면 자동으로 오프라인 모드 진입, 온라인 로그인 때 오프라인 데이터 저장"
tool: "Claude Code"
model: "claude-sonnet-5-6"
tokens: ""
skills: ""
free_llm: ""
applied: "병합 전 (menkinds/Komelia)"
tags: ["case", "Komelia"]
hub: "[[gbrain-notes/bossard/project-logs/Komelia/AI_CASE_LOG.md|AI_CASE_LOG]]"
pair: "[[Komelia-2026-12-26-1-handoff]]"
prev: "[[Komelia-2026-12-22-1-case]]"
next: "[[Komelia-2026-12-28-1-case]]"
---

# 2026-12-26 — 오프라인에서 앱을 열면 자동으로 오프라인 모드 진입, 온라인 로그인 때 오프라인 데이터 저장

- 목표/요청: 비행기 모드에서 앱을 열어도 로그인 오류에 막히지 않고 자동으로 오프라인 모드로 진입.
- 도구: Claude Code (claude-runner 헤드리스 세션)
- 모델: claude-sonnet-5-6
- 토큰 사용량: 기록 안 함
- 핵심 프롬프트(원문):
  > Make offline mode seamless in `menkinds/Komelia` (PAGES, Android APK) so the user never gets stuck on a `Login error: UnknownHostException` screen when opening the app in airplane mode.
- 진행 내용:
  1. 로그인 화면의 `Go offline` 조건을 따라가 오프라인 데이터가 다운로드 때만 저장됨을 확인.
  2. 저장 시점을 로그인으로 옮기고 연결 실패 시 자동 진입, 테스트 작성.
  3. JDK·Android SDK를 받아 JVM 테스트와 Android 컴파일 확인.
- 막힌 점 · 실패와 원인: 테스트 가짜로 쓴 Java `Proxy`가 `UnknownHostException`을 다른 예외로 감싸 실패 → `getMe`만 직접 구현.
- 결과물: 작업 브랜치 커밋(병합·릴리스 전, 실기기 확인 전).

## 연결
- 허브: [[gbrain-notes/bossard/project-logs/Komelia/AI_CASE_LOG.md|AI_CASE_LOG]]
- 짝: [[Komelia-2026-12-26-1-handoff]]
- 이전: [[Komelia-2026-12-22-1-case]]
- 다음: [[Komelia-2026-12-28-1-case]]
