---
type: "case"
project: "Komelia"
date: "2026-12-22"
session: 1
summary: "하단 Libraries 길게 눌러 19+ 표시·숨김, 페이지 북마크(Komga 저장)와 Bookmarks 탭, PR #39 머지·v0.2.24"
tool: "Claude Code"
model: ""
tokens: "응답 수 35 · 입력 77 · 캐시 생성 294,292 · 캐시 읽기 8,378,363 · 출력 48,063 · 합계 8,720,795"
skills: ""
free_llm: ""
applied: "예 (menkinds/Komelia)"
tags: ["case", "Komelia"]
hub: "[[gbrain-notes/bossard/project-logs/Komelia/AI_CASE_LOG.md|AI_CASE_LOG]]"
pair: "[[Komelia-2026-12-22-1-handoff]]"
prev: "[[komelia-2026-11-28-1-case]]"
next: "[[Komelia-2026-12-26-1-case]]"
gbrain: "전송됨"
---

# 2026-12-22 — 하단 Libraries 길게 눌러 19+ 표시·숨김, 페이지 북마크(Komga 저장)와 Bookmarks 탭, PR #39 머지·v0.2.24

- 목표/요청: 하단 Libraries 탭을 꾹 눌러 19금 목록을 지문으로 풀고 다시 숨기기, 책의 페이지 북마크와 바로 가기 탭 추가.
- 도구: Claude Code
- 모델: 기록 안 함
- 토큰 사용량: 응답 수 35 · 입력 77 · 캐시 생성 294,292 · 캐시 읽기 8,378,363 · 출력 48,063 · 합계 8,720,795
- 핵심 프롬프트(원문):
  > (앱 스크린샷) 저 부분 꾹 누르면 지문인식 뜨면서 19금 리스트 해제되게.
  > 왼쪽 상단 라이브러리즈 꾹 누르면 원래 동작대로, 설정창이 뜨는 거고.
  > 왼쪽 아래 다시 꾹 누르면 19금 숨겨지게.
  > 그리고 각 책별로 북마크 기능 추가하고싶어.
  > 아래에 홈이랑 서치 사이에 북마크 해놓은 부분 바로 가서 다시 읽을 수 있게 탭 추가하고.
  > 북마크도 콤가에 태우는 기능까지하면 투머치?
  > ㄱㄱ
- 진행 내용:
  1. 코드를 먼저 읽고 화면에서 보이는 동작 기준으로 설계를 설명한 뒤 승인받음.
  2. 북마크 저장 위치를 폰에서 Komga 서버로 바꿈(사용자 질문이 계기). 서버를 고치지 않고 Komga의 사용자별 설정 저장 기능을 사용.
  3. 저장 규칙(여러 페이지, 실패, 오프라인, 계정 전환)을 테스트 12개로 고정하고 화면을 붙임.
  4. 클라우드 세션에 Android SDK를 받아 머지 전에 안드로이드 컴파일까지 확인.
  5. PR #39 CI 통과 → 머지 → 자동 APK 릴리스 v0.2.24.
- 막힌 점 · 실패와 원인:
  - 처음에 "Komga에 저장할 자리가 없다"고 설명했지만 서버 코드를 확인하니 쓸 수 있는 기능이 있었음. 단정하기 전에 서버 쪽 코드도 봐야 했음.
  - 라이브러리 저장소(Maven Central) 요청 제한(429) → 미러 주소로 바꿔 해결.
- 결과물: PR #39 머지(main `a92fa11`), 릴리스 v0.2.24(`komelia-v0.2.24-arm64.apk`). 실기기와 실제 Komga 서버 확인 전.

## 연결
- 허브: [[gbrain-notes/bossard/project-logs/Komelia/AI_CASE_LOG.md|AI_CASE_LOG]]
- 짝: [[Komelia-2026-12-22-1-handoff]]
- 이전: [[komelia-2026-11-28-1-case]]
- 다음: [[Komelia-2026-12-26-1-case]]
