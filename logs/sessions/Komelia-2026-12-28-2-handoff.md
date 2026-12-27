---
type: "handoff"
project: "Komelia"
date: "2026-12-28"
session: 2
summary: "v0.2.26 실기기: USER_LIBRARY_SHARING 외래 키 오류로 책 다운로드와 오프라인 사용자 저장이 모두 롤백 → V2 마이그레이션으로 library_id 외래 키 제거"
tags: ["handoff", "Komelia"]
hub: "[[gbrain-notes/bossard/project-logs/Komelia/README_CLAUDE.md|README_CLAUDE]]"
pair: "[[Komelia-2026-12-28-2-case]]"
prev: "[[Komelia-2026-12-28-1-handoff]]"
next: ""
---

# 2026-12-28 (2) — USER_LIBRARY_SHARING 외래 키 오류 수정

## 증상 (주인 실기기, v0.2.26, 07:23 KST)
- 오프라인 로그 화면: `Book downloaded error [安田佳澄] フールナイト 第03巻` / `ExposedSQLException: [SQLITE_CONSTRAINT_FOREIGNKEY] ... SQL: [INSERT INTO USER_LIBRARY_SHARING (user_id, library_id) VALUES (?, ?), ...]`(8개 이상 묶음).
- 책은 다운로드 안 된 상태로 남고, 비행기 모드 콜드 스타트는 여전히 `Login error: UnknownHostException`(자동 진입·`Go offline` 없음).

## 원인 (코드와 테스트로 확정)
- 오프라인 DB V1의 `USER_LIBRARY_SHARING`에 `FOREIGN KEY (library_id) REFERENCES LIBRARY (id)`가 있고 연결은 `enforceForeignKeys(true)`.
- `ExposedOfflineUserRepository.save`는 서버가 준 `sharedLibrariesIds` 전부를 넣음. 오프라인 `LIBRARY`에는 다운로드한 라이브러리만 있음 → 사용자가 `sharedAllLibraries = false`이고 공유 라이브러리가 여럿이면 저장이 항상 실패.
- 두 경로가 같은 저장을 씀:
  1. 책 다운로드(`BookDownloadService`): 서버 → 라이브러리 → 시리즈 → **사용자 저장에서 실패** → 책 저장 전에 예외, 파일 삭제. 다운로드한 라이브러리 1개만 `LIBRARY`에 있어 나머지에서 실패.
  2. 온라인 로그인 저장(`OfflineLoginStore.remember`, PR #41·#42): 같은 트랜잭션에서 서버+사용자 저장 → 롤백, 저장 사용자 없음 → 비행기 모드 자동 진입 불가. `AppModule`은 `logger.warn`만 남겨 앱에서는 안 보였음.
- 이전 테스트는 `sharedAllLibraries = true`, 공유 목록 빈 사용자만 써서 못 잡음. #41·#42의 "DB는 정상" 판단도 이 조건을 빠뜨린 것.
- 덤: `LIBRARY` 삭제(`LibraryDeleteAction`)도 그 라이브러리를 가리키는 공유 행이 있으면 같은 외래 키로 막혔을 것.

## 고친 것
- 선택: 외래 키 제거. `USER_LIBRARY_SHARING`은 서버 쪽 공유 목록(다운로드 여부와 무관)을 그대로 보관하는 표라서, 목록을 다운로드한 라이브러리로 거르거나 라이브러리 행을 미리 만드는 것보다 이쪽이 원래 의미에 맞음. 거르면 나중에 다른 라이브러리를 받을 때마다 공유 행을 다시 맞춰야 함.
- `V2__user_library_sharing_without_library_fk.sql`(새): 표를 새로 만들어 행 복사 → 옛 표 삭제 → 이름 변경. `user_id → USER` 외래 키와 기본 키는 유지. SQLite는 제약만 지울 수 없어 다시 만듦. 기존 행 보존, 재설치 불필요.
- `OfflineMigrations`에 V2 등록. Exposed `OfflineUserLibrarySharingTable`에서 `library_id` 외래 키 선언 제거(스키마와 맞춤).
- `AppModule`: 로그인 저장 실패를 오프라인 로그(설정 > 오프라인 > 로그)에도 ERROR로 남김. 이제 실패가 있으면 화면에서 보임.

## 19+ 잠금
- 숨김 라이브러리는 `AdultLockState.hiddenLibraryIds`/`RestrictedKomgaApi`가 정하고 `USER_LIBRARY_SHARING`을 읽지 않음(코드 검색으로 확인). 오프라인 라이브러리 목록도 다운로드한 `LIBRARY` 행 기준. 이번 변경은 잠금 동작을 바꾸지 않음. 콜드 스타트 잠김은 그대로.

## 확인
- 새 `OfflineUserLibrarySharingDatabaseTest`(실제 SQLite 파일, 외래 키 켬, 공유 라이브러리 10개 중 1개만 다운로드):
  1. 다운로드 0권 상태 온라인 로그인 저장 성공, 공유 id 10개 보관.
  2. 다운로드 순서대로 서버·라이브러리·시리즈·사용자·책 저장 성공.
  3. 새 프로세스로 열어 `findCurrentUser`가 사용자를 찾고 책 행과 파일이 있음. 다운로드한 라이브러리 삭제도 성공.
  4. V1만 적용된 옛 DB(사용자 + 공유 행) → V2 업그레이드 후 행 유지, 이후 저장 성공.
- 수정을 빼고 돌리면 두 테스트가 실기기와 같은 `SQLITE_CONSTRAINT_FOREIGNKEY ... INSERT INTO USER_LIBRARY_SHARING`으로 실패, 넣으면 통과(재현 확인).
- `:komelia-infra:database:sqlite:jvmTest` 4개, `:komelia-domain:core:jvmTest` 66개, `:komelia-ui:jvmTest` 21개 통과. `:komelia-app:shared:compileAndroidMain` 통과.
- 책 다운로드 테스트는 `BookKomgaImportAction`(Komga 클라이언트 필요) 대신 같은 저장소로 책 행을 저장함. 실제 다운로드의 실패 지점은 그 앞의 사용자 저장이었음.
- 빌드 도구: JDK 17, cmdline-tools + `platforms;android-37.0`을 `/tmp`에 받음(sdkmanager는 실행 권한 없이 `bash`로 실행). 서브모듈은 ChipTextField·compose-sonner·secret-service만.

## 주인이 할 일
- [ ] PR 확인 후 병합(병합하면 android-release가 v0.2.27을 냄)
- [ ] v0.2.27 설치(기존 앱 위에 덮어 설치, 재설치 불필요) → 온라인으로 열기 → 책 1권 다운로드(`Download` 버튼이 사라지는지) → 비행기 모드로 다시 열어 자동 진입과 책 열기 확인
- [ ] 실패하면 설정 > 오프라인 > 로그에 `Saving offline login failed` 줄이 있는지 알려 주기

## 연결
- 허브: [[gbrain-notes/bossard/project-logs/Komelia/README_CLAUDE.md|README_CLAUDE]]
- 짝: [[Komelia-2026-12-28-2-case]]
- 이전: [[Komelia-2026-12-28-1-handoff]]
- 다음:
