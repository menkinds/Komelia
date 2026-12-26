---
type: "handoff"
project: "Komelia"
date: "2026-12-22"
session: 1
summary: "하단 Libraries 길게 눌러 19+ 표시·숨김, 페이지 북마크(Komga 저장)와 Bookmarks 탭, PR #39 머지·v0.2.24"
tags: ["handoff", "Komelia"]
hub: "[[gbrain-notes/bossard/project-logs/Komelia/README_CLAUDE.md|README_CLAUDE]]"
pair: "[[Komelia-2026-12-22-1-case]]"
prev: "[[komelia-2026-11-28-1-handoff]]"
next: "[[Komelia-2026-12-26-1-handoff]]"
gbrain: "전송됨"
---

# 2026-12-22 — 하단 Libraries 길게 눌러 19+ 표시·숨김, 페이지 북마크(Komga 저장)와 Bookmarks 탭, PR #39 머지·v0.2.24

## 한 일
- 하단 Libraries 탭 길게 누르기: 잠김이면 지문 인증 후 19+ 라이브러리 표시(설정창 없음), 표시 중이면 인증 없이 바로 숨김. 19+ 지정이 없으면 무동작. 왼쪽 상단 Libraries 길게 누르기(선택창)는 그대로. `MainScreen.kt`의 `rememberRestrictedLibrariesToggle`.
- 페이지 북마크: 리더 상단 바 버튼(`ReaderBookmarkButton`), 하단 Bookmarks 탭(`BookmarksScreen`, Home과 Search 사이), 항목을 누르면 `ImageReaderScreen(startPage=…)`로 그 페이지에서 열림.
- 저장: Komga 사용자 설정 API(`KomgaBookmarkApi`), 기기 캐시 DB V22 `fork_bookmarks_cache`(`BookmarkStore`, 서버·사용자별).
- PR #39 squash 머지(main a92fa11), android-release 성공, v0.2.24 릴리스(`komelia-v0.2.24-arm64.apk`).
- 검증: `:komelia-domain:core:jvmTest`, `:komelia-ui:jvmTest` 통과. 새 테스트 `BookmarkStoreTest` 7개, `KomgaBookmarkApiTest` 3개, `BookmarksTest` 2개. `:komelia-app:shared:compileAndroidMain` 통과(세션에 Android SDK 설치). PR CI 통과.

## 결정과 이유
- 북마크는 Komga에 저장(사용자 결정). 서버 수정 없이 기기 간 공유되고 앱을 지워도 남음.
- 북마크 하나에 키 하나(`pages.bookmark.<책 id 소문자>.<페이지>`). 목록 전체를 덮어쓰지 않아 여러 기기의 추가가 서로 지우지 않음. Komga는 소문자 키만 받아서 책 id 원문은 값(JSON)에 둠.
- 추가·삭제는 온라인에서만. 오프라인 변경 합치기는 충돌 처리 때문에 제외하기로 함.
- 이미지·PDF 책만. EPUB 소설은 페이지 구조가 달라 제외.
- 북마크로 열어도 읽은 위치는 평소처럼 기록. 다 읽은 책을 중간부터 읽으면 다시 읽는 중이 됨.

## 막힌 점
- Maven Central 429 → init 스크립트로 저장소 URL을 Google 미러로 교체해 해결.
- 처음에 "Komga에 북마크 자리가 없어 폰에 저장"이라고 설명했다가, client-settings API를 확인하고 정정함.

## 다음에 할 일
- 실기기 확인에서 나온 문제 수정.
- 북마크 저장에서 "Komga 버전이 낮다"는 안내가 뜨면 서버 버전 확인과 업데이트 안내.
- (선택) Komga 웹 화면에도 북마크를 보이려면 웹 쪽에서 같은 키를 읽는 기능이 따로 필요.

## 주인이 할 일
- [ ] PAGES v0.2.24 설치
- [ ] 하단 Libraries 꾹 누르기로 19+ 표시(지문)·숨김, 왼쪽 상단 꾹 누르기로 설정창이 뜨는지 폰에서 확인
- [ ] 리더에서 북마크 저장 후 Bookmarks 탭에서 그 페이지로 열리는지 확인 (Komga 버전 안내가 뜨면 Komga 업데이트)

## 연결
- 허브: [[gbrain-notes/bossard/project-logs/Komelia/README_CLAUDE.md|README_CLAUDE]]
- 짝: [[Komelia-2026-12-22-1-case]]
- 이전: [[komelia-2026-11-28-1-handoff]]
- 다음: [[Komelia-2026-12-26-1-handoff]]
