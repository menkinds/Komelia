---
type: "handoff"
project: "Komelia"
date: "2026-12-26"
session: 1
summary: "오프라인에서 앱을 열면 자동으로 오프라인 모드 진입, 온라인 로그인 때 오프라인 데이터 저장"
tags: ["handoff", "Komelia"]
hub: "[[gbrain-notes/bossard/project-logs/Komelia/README_CLAUDE.md|README_CLAUDE]]"
pair: "[[Komelia-2026-12-26-1-case]]"
prev: "[[Komelia-2026-12-22-1-handoff]]"
next: "[[Komelia-2026-12-28-1-handoff]]"
---

# 2026-12-26 — 오프라인에서 앱을 열면 자동으로 오프라인 모드 진입, 온라인 로그인 때 오프라인 데이터 저장

## 한 일
- 원인: 오프라인 서버·사용자 행을 `BookDownloadService`만 처음 만들었음(`SyncManager`는 서버 행이 있어야 저장). 다운로드한 적이 없으면 `Go offline` 버튼 조건이 거짓.
- `OfflineLoginStore`(core): 온라인 로그인 성공마다 서버·사용자·마지막 사용자 id 저장. 같은 계정이 새 주소로 로그인하면 저장된 서버의 주소를 바꿔 다운로드한 책이 계속 보이게 함.
- `LoginViewModel`: 시작·재시도 로그인이 `IOException`이면 현재 사용자(마지막 로그인 id 또는 사용자 이름 일치)로 자동 진입, `AppNotifications` 알림(영어·한국어).
- 오프라인 진입 때 쓰는 라이브러리 API를 `RestrictedKomgaApi`로 감쌈(로그인 화면 Go offline, Offline mode 목록 모두). 기존에는 19+ 라이브러리가 잠긴 상태에서도 목록에 들어갔음(코드로 확인).
- `LoginScreen`: `LaunchedEffect(vm)` — 오프라인 전환으로 ViewModel이 새로 만들어져도 초기화되게.

## 결정과 이유
- 자동 진입은 메모리에만(`putSessionOfflineMode`). 저장하면 연결이 돌아와도 계속 오프라인이고 읽기 동기화가 안 됨. 수동 Go offline은 기존대로 저장.
- SSL 인증서 오류(`SSLHandshakeException`, `SSLPeerUnverifiedException`)는 자동 진입 안 함(서버 문제가 보여야 함). Go offline 버튼은 있음.
- Android 17 근거리 네트워크 권한이 없으면 DNS 실패(`UnknownHostException`)만 자동 진입(권한 요청 화면이 가려지지 않게).
- 라이브러리 정보는 로그인 때 저장하지 않음(다운로드한 책이 없으면 오프라인 화면은 비어 있음).

## 확인
- `:komelia-domain:core:jvmTest` 57개, `:komelia-ui:jvmTest` 16개 통과(새 테스트 6 + 8).
- `:komelia-app:shared:compileAndroidMain` 통과. APK 빌드·실기기 확인 안 함. 실제 DB 저장소와 Compose 화면 전환은 테스트가 다루지 않음.
- 빌드 도구(JDK 17, android-37.0)는 `/tmp` 임시 폴더에 받음. 테스트 실행이 `komelia-ui/?/.skiko`를 만들어 지움.

## 다음에 할 일
- 실기기 확인에서 나온 문제 수정.
- (선택) 읽기 동기화 실패 시 동기화 시각을 옮기지 않게 수정(`SyncReadProgressAction`).

## 주인이 할 일
- [ ] PR 확인 후 병합(병합하면 android-release가 APK를 냄)
- [ ] 새 APK 설치 후 온라인으로 한 번 열기 → 비행기 모드로 다시 열어 확인

## 연결
- 허브: [[gbrain-notes/bossard/project-logs/Komelia/README_CLAUDE.md|README_CLAUDE]]
- 짝: [[Komelia-2026-12-26-1-case]]
- 이전: [[Komelia-2026-12-22-1-handoff]]
- 다음: [[Komelia-2026-12-28-1-handoff]]
