---
type: "handoff"
project: "Komelia"
date: "2026-12-28"
session: 1
summary: "v0.2.25 실기기에서도 비행기 모드 자동 오프라인이 안 되던 문제: 저장 데이터 조회·예외 판별·화면 모델 교체 경합 수정"
tags: ["handoff", "Komelia"]
hub: "[[gbrain-notes/bossard/project-logs/Komelia/README_CLAUDE.md|README_CLAUDE]]"
pair: "[[Komelia-2026-12-28-1-case]]"
prev: "[[Komelia-2026-12-26-1-handoff]]"
next: "[[Komelia-2026-12-28-2-handoff]]"
---

# 2026-12-28 — v0.2.25 실기기 비행기 모드 자동 오프라인 실패 수정

## 증상 (주인 실기기, v0.2.25 = PR #41)
- 온라인으로 열고 로그인·책 다운로드 후 비행기 모드로 열면 `Login error: UnknownHostException Unable to resolve host "k.sbossard.synology.me"`, 버튼은 `Login with another account`, `Retry`만. 자동 진입 없음, `Go offline` 없음.

## 확인한 것 (코드 추적)
- 그 화면은 `LoginScreen` → `LoginViewModel.tryAutologin` → `LoginContent.AutoLoginError`. PR #41이 고친 바로 그 화면이다(다른 화면 아님).
- 오류 문구의 클래스 이름이 `UnknownHostException`이라 최상위 예외는 감싸지지 않은 IOException → `isConnectionError()`는 참. 그런데도 진입 실패 + `Go offline` 없음 = 그 시점 `offlineUser`가 null(저장 사용자 조회 실패)이거나, 오류를 띄운 화면 모델이 자동 진입 중이던 것과 다른 모델.
- 실제 SQLite(xerial)·Exposed 저장소·`ExposedTransactionTemplate`로 저장→새 프로세스 조회를 돌려 보니 정상(새 테스트 `OfflineLoginDatabaseTest`). DB 계층 자체는 원인 아님.
- 실기기 DB를 볼 수 없어 단일 원인은 확정 못 함. 코드에서 재현되는 원인 후보와 수정:
  1. **조회가 너무 엄격**: 서버 주소 문자열이 정확히 같아야 했음(끝 `/`, 대소문자, `:443`이 다르면 실패). 다운로드 때만 저장된 옛 데이터는 마지막 사용자 id도 없음. 서버 주소가 바뀌면 다른 서버 아래 저장된 사용자는 못 찾음. → 주소 비교 키(`serverUrlKey`), 서버에 맞는 사용자 없으면 마지막 로그인 사용자 → 이름 일치 → 저장 사용자가 하나뿐이면 그 사용자.
  2. **화면 모델 교체 경합**: `LoginScreen`이 모델을 오프라인 모드 값으로 키잉. 자동 진입이 세션 오프라인을 켜면 키가 바뀌어 새 모델이 생기고, 새 모델은 아직 서버 api(`komgaApi`는 `stateIn`이라 늦게 바뀜)로 요청 → UnknownHostException → "이미 오프라인이면 자동 진입 안 함" 조건 때문에 그대로 오류 화면. 첫 모델의 성공은 화면에 반영 안 됨. → 모델 키 제거(화면당 하나), 이미 오프라인인데 연결 오류면 바로 오프라인 진입.
  3. **저장 경로 누락**: 오프라인 데이터 저장이 로그인 화면 경로에만 있었음. Android가 앱을 멈춘 뒤 복원되는 경로(`KomgaAuthenticationState.tryReloadState`)는 저장 안 함. → `AppModule`에서 온라인 사용자가 정해질 때마다 저장(오프라인 모드면 건너뜀, 모드 값은 `stateIn` 사본이 아니라 저장소에서 읽음).
  4. **예외 판별**: 감싼 예외(cause 체인)와 IOException이 아닌 `UnresolvedAddressException`(java.nio)을 놓쳤음. → cause 체인 검사, `ResponseException`(401/403 등)과 인증서 오류는 체인 어디에 있어도 제외.
- 오류 화면 버튼: 현재 사용자가 정해지지 않아도 저장 사용자가 있으면 `Go offline`(오프라인 사용자 목록 화면으로).
- 콜드 스타트 Flow 초기값 경합은 해당 없음: 조회는 suspend DB 조회, 설정은 `MutableStateFlow` 기반. 그래도 오류 직전에 DB에서 다시 읽게 함(`refreshOfflineAvailability`).

## 그대로 둔 것
- 401/403은 자동 진입 안 함, 인증서 오류도 안 함(버튼은 있음). 자동 진입은 저장 안 함(다음 실행은 온라인부터).
- 19+: 오프라인 진입은 기존처럼 `RestrictedKomgaApi`로 감싼 라이브러리 api, 콜드 스타트 잠김 그대로.

## 확인
- `:komelia-domain:core:jvmTest` 66개 통과(새 `ConnectionErrorTest` 5, `OfflineLoginStoreTest` 4 추가·1 변경).
- `:komelia-ui:jvmTest` 21개 통과(`LoginViewModelOfflineTest` 5 추가).
- `:komelia-infra:database:sqlite:jvmTest` 2개 통과(새 실제 DB 테스트, jvmTest 의존성 추가).
- `:komelia-app:shared:compileAndroidMain` 통과. APK·실기기는 미확인.
- 빌드 도구: JDK 17, cmdline-tools + `platforms;android-37.0`을 `/tmp`에 받음. 서브모듈은 ChipTextField·compose-sonner·secret-service만 받음.

## 다음에 할 일
- 실기기 확인 결과에 따라 후속 수정.

## 주인이 할 일
- [ ] PR 확인 후 병합(병합하면 android-release가 v0.2.26을 냄)
- [ ] v0.2.26 설치 → 온라인으로 한 번 열기 → 비행기 모드로 다시 열어 자동 진입 확인. 안 되면 오류 화면에 `Go offline`이 보이는지도 알려 주기.

## 연결
- 허브: [[gbrain-notes/bossard/project-logs/Komelia/README_CLAUDE.md|README_CLAUDE]]
- 짝: [[Komelia-2026-12-28-1-case]]
- 이전: [[Komelia-2026-12-26-1-handoff]]
- 다음: [[Komelia-2026-12-28-2-handoff]]
