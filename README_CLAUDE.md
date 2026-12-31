# README_CLAUDE.md (인계)


## 현재 상태
- 2026-12-31: 설정 메뉴 "오프라인 모드" 아래에 "다운로드" 추가(`DownloadsScreen`, 브랜치 claude/festive-maxwell-1o40v6). 받은 책 탭: 시리즈별 묶음·펼치기, 권수·용량, 제목/용량순, 모두·읽은 책 선택, 확인창 뒤 일괄 삭제(시리즈를 다 고르면 `deleteSeries`, 일부면 `deleteBook`). 대기열·저장 위치 탭: 오프라인 모드 화면의 Downloads 탭을 옮김. 목록은 `OfflineBookRepository.findAllDownloaded`. 19+ 잠금 중인 라이브러리는 목록·대기열에서 숨김(`TaskData.DownloadBook.libraryId` 추가, 옛 대기열 항목은 null이라 보임). 읽음 표시는 기기에 동기화된 기록 기준. sqlite 11·core 66·ui JVM 테스트, androidApp·desktopApp 컴파일 통과, 목록 화면은 데스크톱 렌더링으로 확인. 실기기 미확인. 알려진 한계: 저장 위치가 SAF 폴더면 파일을 지울 때마다 전체 폴더를 훑어 많은 권수의 파일 삭제는 느릴 수 있음(`BookDeleteFilesAction`).
- 2026-12-30: 오프라인 다운로드 큐 개편(브랜치 claude/festive-maxwell-1o40v6). 느린 원인: 오프라인 DB 쓰기 연결이 1개인데 책·시리즈 저장(`BookKomgaImportAction`, `SeriesKomgaImportAction`)과 읽기 진행 동기화(`SyncReadProgressAction`)가 트랜잭션 안에서 서버 응답을 기다려 큐 등록까지 막힘 → 서버 요청을 트랜잭션 밖으로 뺌(앞으로도 트랜잭션 안에서 네트워크 금지). 새 `DownloadQueue`(TASK 표, status `DOWNLOAD`, 마이그레이션 없음): 중복 등록 방지, 여러 권 한 번에 저장, 앱 종료 뒤에도 유지. `BookDownloadRunner`: 동시 3권, 연결 오류·5xx는 큐에 남기고 재시도(책마다 최대 5회). 안드로이드는 책마다 워커 → 워커 1개 + 포그라운드 서비스(dataSync, 매니페스트 3개), 앱 화면 없이 시작돼도 `initAppDependencies`로 초기화. UI: 시리즈 화면 "책 선택" 버튼, 선택 메뉴 맨 앞에 다운로드, 표지에 대기 표시, 설정 > 다운로드에 대기열·모두 취소. sqlite 9·core·ui JVM 테스트와 androidApp 컴파일 통과(CI에 sqlite 테스트 추가). 실기기 미확인: 백그라운드·화면 끔·최근 앱에서 밀어 종료, 비행기 모드 뒤 재개. Android 15+는 dataSync 포그라운드 서비스가 하루 6시간 제한.
- 2026-12-28 (2): v0.2.26 실기기 오프라인 로그로 원인 확정 → 수정(브랜치 claude/hook-20261227-222643-682ece, main 병합 전). 오프라인 DB `USER_LIBRARY_SHARING.library_id`가 `LIBRARY`를 외래 키로 가리켜, 서버 공유 라이브러리가 여럿인 사용자(`sharedAllLibraries = false`)의 저장이 `SQLITE_CONSTRAINT_FOREIGNKEY`로 실패 → 책 다운로드와 로그인 때 오프라인 사용자 저장이 모두 롤백(그래서 #41·#42 뒤에도 비행기 모드 진입 불가). 오프라인 DB V2 마이그레이션으로 그 외래 키만 제거(행 보존, 재설치 불필요), 로그인 저장 실패를 앱 오프라인 로그에도 기록. 19+ 잠금은 이 표를 안 써서 영향 없음. 실제 SQLite 재현 테스트(수정 전 같은 오류로 실패, 수정 후 통과)와 sqlite 4·core 66·ui 21 JVM 테스트, shared Android 컴파일 통과. 실기기 미확인. 상세: [[Komelia-2026-12-28-2-handoff]].
- 2026-12-28: v0.2.25(PR #41) 실기기에서도 비행기 모드 자동 오프라인 실패(`Go offline`도 없음) → 수정(브랜치 claude/hook-20261227-172502-761075, main 병합 전). DB 계층은 실제 SQLite 테스트로 정상 확인, 실기기 데이터를 못 봐 원인 하나로 확정 못 해 후보를 모두 막음: 저장 사용자 조회를 주소 표기 차이(끝 `/`·대소문자·기본 포트)와 다른 서버·옛 다운로드 데이터까지 찾게(`OfflineLoginStore.findCurrentUser`, `serverUrlKey`), `LoginScreen` 모델을 오프라인 값으로 키잉하던 것 제거(자동 진입 중 새 모델이 옛 서버 api로 실패하던 경합), 이미 오프라인인 연결 오류도 진입, 복원 경로 포함 모든 온라인 로그인에서 저장(`AppModule`), cause 체인·`UnresolvedAddressException` 판별. core 66·ui 21·sqlite 2 JVM 테스트와 shared Android 컴파일 통과. 실기기 미확인. 상세: [[Komelia-2026-12-28-1-handoff]].
- 2026-12-26: 비행기 모드에서 `Login error: UnknownHostException`에 막히던 문제 수정(브랜치 claude/hook-20261226-015138-f0c972, main 병합 전 → 릴리스 안 됨). 원인: 오프라인 서버·사용자 행이 책 다운로드 때만 저장돼 `Go offline` 버튼조차 안 떴음. 이제 온라인 로그인마다 저장(`OfflineLoginStore`), 시작 시 연결 실패(IOException, 인증서 오류 제외)면 자동 오프라인 + 알림. 401/403은 그대로 로그인 화면. 자동 진입은 저장 안 함(`putSessionOfflineMode`, 다음 실행은 온라인부터). 수동 오프라인 진입에서 19+ 라이브러리가 목록에 보이던 문제도 수정. core·ui JVM 테스트와 shared Android 컴파일 통과. 실기기 미확인. 상세: [[Komelia-2026-12-26-1-handoff]].
- 2026-12-22: 하단 Libraries 탭 꾹 누르기로 19+ 바로 표시(지문)/숨김, 왼쪽 상단 Libraries 꾹은 기존 선택창 그대로. 페이지 북마크 추가: 리더 상단 바 버튼, 하단 Bookmarks 탭(Home과 Search 사이). 북마크는 Komga 사용자 설정(`/api/v1/client-settings/user`, 키 `pages.bookmark.<책 id 소문자>.<페이지>`)에 저장, 마지막 목록은 DB V22(`fork_bookmarks_cache`)에 캐시(오프라인은 읽기만). 이미지·PDF 책만. 설계: `docs/superpowers/specs/2026-12-22-page-bookmarks-and-lock-toggle-design.md`. core·ui JVM 테스트와 shared Android 컴파일 통과. 실기기와 실제 Komga 서버(버전 지원 여부)는 미확인. PR #39 병합(main a92fa11) → android-release 성공, 릴리스 v0.2.24.
- 2026-11-27: PR #36 병합(main 1194568) → android-release #32 성공(14:52 UTC). 리더를 열 때마다 뜨던 `Paged / Left to right` 같은 모드·방향 알림 제거(`reader/image/common/ReaderContent.kt`의 `ReaderTypeNotification` 호출·함수와 그 함수만 쓰던 import 8개, -47줄). 모드·방향 동작은 그대로. `:komelia-ui:compileKotlinJvm` 통과. 실기기 미확인.
- 2026-11-18 (2): PR #34 병합(main 9a9d705) → android-release #31 성공, 릴리스 v0.2.22. CI가 onnxruntime 서브모듈을 건너뛰고(`submodule.third_party/onnxruntime.update=none`) #33 CF Access 토큰 코드가 처음으로 컴파일됨. 실기기 미확인. 자바 CVE-2026-114938은 AVX-512 VBMI x86-64 CPU에서만 발생(oss-security 2026-11-17) → 사용자 NAS DS723+(Ryzen R1600, Zen 1)는 해당 없음(CPU 플래그는 사용자 확인 전). 사용자 결정: 토큰 기능은 그대로 둠, Temurin 확인 예약 작업은 끔.
- 2026-11-18: PR #33 병합(main 48ee22a). 로그인 화면에 선택 항목 "Cloudflare Access 토큰"(클라이언트 ID·시크릿). SharedPreferences에 서버 호스트와 함께 저장, `AndroidAppModule`의 OkHttp 인터셉터가 그 호스트 요청에만 `CF-Access-Client-Id`/`CF-Access-Client-Secret`를 붙임. 목적: Komga를 Cloudflare Access 뒤에 두기(자바 CVE-2026-114938 대응). 컴파일·실기기 미확인. 병합 후 android-release #30은 코드와 무관하게 체크아웃에서 실패(`microsoft/onnxruntime` 서브모듈 "Repository not found") → CI에서 그 서브모듈을 건너뛰는 수정(795ae15)을 작업 브랜치에 올림.
- 옮긴 옛 기록: [[Komelia-readme-archive-2026-11]] #2026-11
- 옮긴 옛 기록: [[Komelia-readme-archive-2026-10]] #2026-10
- 옮긴 옛 기록: [[komelia-readme-archive-2026-11]] #2026-11
- 옮긴 옛 기록: [[Komelia-readme-archive-2026-12]] #2026-12

## 2026-11-07 시리즈 커버 읽기 버튼 (브랜치 claude/friendly-babbage-2yplaz)
- 시리즈 화면 커버 가운데 빨간 원형 버튼(#FF0335, MenuBook 아이콘). 커버를 탭해도 같은 동작. Komga 웹 UI의 같은 기능과 맞춤.
- 대상: `SeriesViewModel.nextBook` = 진행 중 책(번호순 첫 권) → 없으면 첫 안 읽은 책 → 없으면 첫 권. READY·삭제 안 된 책만. 초기화, reload, 이 시리즈의 BookEvent/ReadProgressSeriesEvent 때 다시 계산.
- 열기: 기존 `onBookReadClick(book, true)`(진행 저장). EPUB는 `readIsSupported` 검사, 라이브러리 unavailable이면 버튼 없음. 19+ 숨김은 기존 RestrictedKomgaApi가 그대로 적용.
- 미검증: 실기기 확인 안 함.

## 2026-11-02 변경 요약
- 기능 추가: OCR 글자 양 기반 자동 넘김(#18, V19). 19+ 잠금 오버레이 개선(#20), 최근 앱 미리보기 숨김(#22).
- 수정: 별점 프롬프트 코루틴(#21), ML Kit R8 크래시(#23).
- 제거: ttsu 리더, 패널 감지, 공지, Komf(#24). 웹앱(wasm)과 안드로이드 ONNX 런타임(#25).
- 빌드 복구: #26(android 플러그인), #27(vips 직접 의존). 둘 다 #25의 후속 오류.
- DB 마이그레이션: V19 추가(#18). 이번 날 다른 마이그레이션 없음. 제거 작업은 마이그레이션 없이 저장값을 무시·대체함.
- 2026-11-01 변경(요약): 19+ 잠금 V16~V17, 런처 아이콘, 라이브러리 필터 V18, 별점 ★N. 상세는 아래 절.

## 2026-11-02 기능 4개 제거: ttsu 리더, 패널 감지, 공지, Komf (PR "PAGES: remove ttsu reader, panel detection, announcements, Komf")
- 제거: (1) ttsu EPUB 리더 + "Epub Reader Settings" 화면 + `komelia-epub-reader/ttu-ebook-reader` + gradle ttsu 빌드 태스크. EPUB은 항상 Komga 리더. (2) 패널 감지(ONNX RF-DETR): "Panels" 리더 모드, 설정 섹션, 모델 다운로드, `OnnxRuntimeRfDetr`/JNI/CMake 항목. (3) 공지 화면과 `*AnnouncementsApi`. (4) Komf: 설정 화면, 식별/리셋/MangaBaka 다이얼로그, 메뉴 항목, `komf-client` 의존성, `komelia-komf-extension` 모듈, `komfWebUI`/`komfExtension*` 태스크, MangaBaka 시리즈 화면(Komf 데이터 기반).
- 같이 제거: ttsu 전용이던 사용자 폰트 저장소(`fonts/*`, UserFontsRepository), Komf 전용 `WEB_KOMF` 플랫폼 타입과 API 키 로그인 화면. 웹앱(wasm) 진입점은 `PlatformType.DESKTOP`으로 컴파일만 유지.
- 유지: `EpubReaderSettingsRepository`는 Komga 리더 설정(JSON)이 써서 남김(리더 종류/ttsu 설정 메서드만 제거). ONNX 업스케일러(데스크톱)와 ONNX 런타임 로딩은 그대로. 안드로이드는 업스케일러가 null이라 ONNX 설정 섹션은 데스크톱에서만 표시.
- 저장값 호환(마이그레이션 없음): `ReaderType.fromStored`가 "PANELS" 등 모르는 값을 PAGED로 대체(sqlite), wasm localStorage JSON은 `coerceInputValues`. `EpubReaderSettings` 표의 `reader_type`/`ttsu_settings_json` 컬럼은 NOT NULL이라 남기고 저장 시 상수("KOMGA_EPUB", "{}")를 씀(읽지 않음). KomfSettings/UserFonts 표와 V10/V13 마이그레이션은 DB에 그대로 남음.
- 안드로이드 ONNX 런타임 로딩/네이티브 빌드는 이제 쓰는 곳이 없음(업스케일러 null). 제거는 CI/네이티브 빌드를 건드려야 해서 이번에 안 함 → 후속 후보.
- 미검증: java/Android SDK 없음. rg로 참조만 확인했고 컴파일/테스트는 Release 빌드(CI)에서 확인해야 함.

## 2026-11-02 웹앱(wasm) 제거 + 안드로이드 ONNX 정리 (PR "PAGES: remove wasm web app and unused ONNX code")
- 제거(wasm): 모듈 `komelia-app:webApp`, `komelia-infra:database:wasm`, `komelia-infra:image-decoder:wasm-image-worker`, 모든 모듈의 `wasmJs {}` 타깃과 `wasmJsMain` 소스셋(ui, core, offline, webview, database:transaction), `kotlin-js-store/`, 버전 카탈로그의 `kotlinx-browser`/`ktor-client-js`, commonMain의 wasm 전용 오류 처리(`ErrorMessage.kt`). 워크플로에는 wasm 단계가 없어 변경 없음.
- 제거(ONNX, 안드로이드 전용): `OnnxRuntimeSharedLibraries`(android actual), `onnxruntime:jvm` 모듈의 android 타깃과 androidApp/ui/core android 의존성, AndroidAppModule의 ONNX 라이브러리 로딩과 `JvmOnnxRuntime` 생성(이제 `createOnnxRuntime()`=null), 안드로이드 네이티브 빌드의 onnxruntime(`ep_onnxruntime`, `ep_komelia_onnxruntime`)과 복사 목록의 `libonnxruntime*.so`, `libkomelia_onnxruntime.so`.
- 유지: 데스크톱(JVM) ONNX 업스케일러 전부(`onnxruntime:api`, `onnxruntime:jvm`의 jvm 소스, native/, `cmake/external/onnxruntime.cmake`), 안드로이드의 `OnnxRuntime`/`KomeliaUpscaler` 인터페이스와 `AndroidOnnxModelDownloader`(AppModule/UI 시그니처), `libomp.so`(vips가 OpenMP 사용).
- 중요: 안드로이드 업스케일러는 이 작업 전에도 `createUpscaler()`=null이라 동작하지 않았음. "안드로이드에서 업스케일러 유지" 요청은 현재 상태(없음)를 유지한 것. 안드로이드 업스케일러가 필요하면 별도 구현 필요.
- 미검증: SDK 없음. rg로 참조만 확인. Release 빌드(CI)가 컴파일 확인.

## 열린 항목
- 자동 오프라인 진입·책 다운로드 실기기 확인: v0.2.26에서 `USER_LIBRARY_SHARING` 외래 키 오류 보고(2026-12-28) → 12-28 (2) 수정본(v0.2.27 예정) 덮어 설치 → 온라인으로 열고 책 1권 다운로드 → 비행기 모드로 다시 열어 자동 진입·책 열기 확인. 안 되면 설정 > 오프라인 > 로그의 `Saving offline login failed` 줄과 오류 화면의 `Go offline` 여부 확인.
- `SyncReadProgressAction`은 책 동기화가 실패해도 동기화 시각을 앞으로 옮김(기존 동작, 코드로만 확인). 연결 없이 Go online 하면 오프라인 읽기 위치가 다시 안 올라갈 수 있음.
- 하단 Libraries 길게 누르기와 페이지 북마크(#39, v0.2.24) 실기기 확인, Komga 서버가 client-settings API를 지원하는지 확인. 미지원이면 앱이 업데이트 안내를 띄움.
- CF Access 토큰(#33, v0.2.22): 컴파일은 #31에서 확인. 쓰게 되면 실기기에서 Service Auth 정책 뒤 Komga 로그인·자동 로그인·이미지 확인. Access가 막으면 앱은 "예상치 못한 응답"만 표시.
- 자동 넘기기 그림(선) 기준(#31) 실기기 확인: v0.2.20에서 '측정값 화면에 표시'로 요츠바랑 등의 선 %를 사용자에게 받아 '그림(선) 1%당 ms' 기본값(300)과 경계 임계값(48)·샘플 폭(400)을 조정.
- android-release 실제 러너 실행 결과(SDK 설치, 네이티브 Docker 빌드, 서명, 자동 릴리스) — 미확인.
- `:komelia-domain:core:jvmTest`, `:komelia-ui:jvmTest`는 2026-12-22에 전체 통과. Android 컴파일은 cmdline-tools로 `platforms;android-37.0`을 받고 `ANDROID_HOME`을 주면 세션에서도 `:komelia-app:shared:compileAndroidMain`으로 확인 가능.
- 빌드 팁(11-08): Maven Central 429면 Gradle init 스크립트로 repo.maven.apache.org를 `https://maven-central.storage-download.googleapis.com/maven2/`로 바꿔서 돌림(settings 저장소만 교체, 저장소 추가 금지). 먼저 `git submodule update --init --depth 1`. Android SDK 없음.
- 19+ 잠금의 남은 누출 가능성(저자 자동완성, 태그 목록, 컬렉션 카드 개수 등)과 Android 오버레이·최근 앱 미리보기 실기기 확인.
- OCR 자동 넘김: ML Kit 일본어 세로쓰기 인식률, 모델 다운로드, R8 keep 규칙(#23) 실기기 확인.
- 제거된 기능의 저장값(ttsu/PANELS, Komf 표 등)이 기기에 남은 경우의 동작 실기기 확인.
- 안드로이드 업스케일러는 이전부터 없음(`createUpscaler()`=null). 필요하면 별도 구현.
- Komga EPUB 리더는 별점 프롬프트 없음.
- 동시 머지 시 가운데 릴리스 실행이 취소될 수 있음(아래 자동 릴리스 항목).

## 다음 단계 (제안, 추정)
- 2026-11-27: 폰에 #32 릴리스 APK 설치 후 책을 열 때 알림이 안 뜨는지 확인.
- 빌드 팁 추가(11-27): `git submodule update --init`이 `microsoft/onnxruntime`(세션 범위 밖)에서 실패하면 뒤 서브모듈이 빈 채로 남음. Gradle에 필요한 `third_party/ChipTextField`, `compose-sonner`, `secret-service`만 기록된 커밋으로 `fetch --depth 1 origin <sha>` + `checkout -f <sha>`. Maven 429는 2분 간격 재시도.
- android-release push 조건: `*.md`·`.github/**`만 바뀌면 안 돌지만 `android-release.yml` 자체는 예외로 포함돼 그 파일을 바꾸면 main 병합만으로 릴리스됨(#34에서 확인).
- 사용자가 v0.2.20 측정값 표시로 본 선 %를 받아 "그림(선) 1%당 ms" 기본값(300) 조정. (릴리스 빌드는 11-08 #30·#31 기준 성공해 V16~V20 컴파일은 확인됨.)
- 첫 자동 릴리스 태그와 앱 내 업데이트, 19+ 재인증 흐름, OCR 자동 넘김을 실기기로 확인.


## menkinds/komelia 포크 (Android 전용)
- 추가: `.github/workflows/android-release.yml`(태그 v* → 서명 APK Release), `.github/workflows/upstream-sync.yml` + `.github/scripts/upstream-sync.sh`(월요일 Snd-R/Komelia 최신 릴리스 병합 PR, 충돌 시 이슈), README "포크 사용법".
- Gradle: `./gradlew :androidRelease`(= androidApp:assembleRelease). 서명은 Gradle이 아니라 워크플로에서 zipalign+apksigner (업스트림 파일 수정 없음).
- 네이티브: `cmake/android-build.sh aarch64`를 러너에서 직접 실행(NDK 28.0.13004108), 이후 `android-aarch64_copyJniLibs`, `buildEpubReaders`. arm64만 빌드.
- 미검증: 이 세션에는 java/Android SDK/actionlint/gh가 없어 빌드·actionlint를 못 돌림. YAML 파싱과 `bash -n`만 확인. 첫 실행(workflow_dispatch)에서 네이티브 빌드 의존성(meson 등) 오류 가능.
- komga 저장소의 upstream-sync.yml은 읽지 못해(도구 없음, raw 404) 같은 패턴을 새로 작성함.

## android-release 네이티브 빌드 수정 (2026-10-31, #2026-10)
- 증상: run 41179339901의 "Build native libraries (aarch64)"가 `ninja: build stopped: subcommand failed`로 실패.
- 이 세션에서는 `gh` 실행이 거부되어 전체 로그를 못 봄 → 첫 오류 줄은 확인 못 함. 원인은 추정: 호스트(ubuntu-24.04 + pip meson)와 업스트림 환경(ubuntu 25.10 Docker) 차이.
- 조치: 업스트림 README 방식대로 `cmake/android.Dockerfile`을 빌드해 실행(`--user $(id -u):$(id -g)`, chown/chmod 없음). 호스트 apt 설치 단계 제거. 실패 시 로그를 tee해 첫 오류를 출력하고 artifact로 업로드.
- 미검증: 러너에서 재실행 필요. 재실행 후 native-build-log artifact에서 실제 오류 확인.

## 1b: PAGES 이름, Unread first, 태그 APK 이름 (2026-10-31)
- 앱 라벨 `komelia-app/androidApp/.../res/values/strings.xml` app_name=PAGES (applicationId 불변, versionCode 25 그대로 → 올리려면 gradle/libs.versions.toml).
- Unread first: `BooksSort.UNREAD_FIRST`(기본값). `SeriesBooksState.fetchBooksPage`가 미완독(UNREAD+IN_PROGRESS) → READ 두 쿼리로 페이징(경계 페이지는 짧을 수 있음). 순서/페이지 로직은 `series/UnreadFirstOrdering.kt`, 테스트는 komelia-ui `commonTest`(jvmTest로 실행). 정렬 선택은 기존대로 저장되지 않음(화면 진입마다 기본값).
- 장르/저자 탭 필터는 업스트림에 이미 있음(SeriesContent/BookInfoContent → LibraryScreen(filter) → SeriesFilterState.applyFilter, 필터 UI에 활성 표시). 변경 없음. 시리즈 화면은 writer/penciller만 표시.
- 워크플로: 서명 단계에서 RELEASE_TAG가 있으면 `komelia-<tag>-arm64.apk`.
- 미검증: java/Gradle 없어 컴파일·테스트 실행 못 함. `Page.totalElements` 사용은 다른 코드(CollectionViewModel)와 같은 API.

## 앱 내 업데이트 → menkinds/Komelia Releases (2026-10-31)
- 업스트림에 이미 업데이트 체크(StartupUpdateChecker, AndroidAppUpdater, 설정>Updates 화면, UpdateDialog)가 있어 재사용. 새로 만들지 않음.
- 포크 소유 파일: `komelia-domain/core/.../updates/ForkUpdates.kt` (`FORK_RELEASES_REPO`, 태그 파싱, versionCode 계산, APK/sha256 선택) + `commonTest/.../ForkUpdatesTest.kt`.
- 업스트림 파일 수정: UpdateClient(repo 상수, draft/prerelease 필터, 403/429 메시지, getText), AppVersion(`current`를 var로, `v` 접두 허용, AppRelease.checksumUrl), StartupUpdateChecker(24h→12h), AndroidAppUpdater(파일로 받아 SHA-256 검증 후 PackageInstaller 세션, 알 수 없는 앱 설치 허용 화면 이동, 캐시 정리, 오류는 AppNotifications), AndroidAppModule/App.kt(설치된 versionName을 AppVersion.current로), androidApp/build.gradle.kts(-Pkomelia.versionName/versionCode), strings.xml(Dismiss→Later), core/build.gradle.kts(commonTest 의존성), android-release.yml.
- 설치된 버전 비교는 versionName 기준. 태그 없는 로컬 빌드는 0.20.0이라 업데이트 안 뜸(의도).
- 미검증: java 없어 컴파일/테스트 못 돌림. `./gradlew :komelia-domain:core:jvmTest`로 확인 필요.

## main 푸시 시 자동 릴리스 (2026-10-31)
- `android-release.yml`: `push: branches [main]` 추가. 다음 태그 = 기존 `^vX.Y.Z$` 중 최고 + PATCH 1 (없으면 v0.3.0). 계산은 `.github/scripts/next-tag.sh`(테스트: `bash .github/scripts/next-tag.test.sh`). Release가 태그를 만든다(git push 안 함).
- 건너뛰기: 커밋 메시지에 `[skip release]`, 또는 .md / .github/**(이 워크플로 제외)만 바뀐 푸시(paths 필터). minor/major는 수동 실행 `tag` 입력.
- 동시성: 그룹 `android-release-<ref>`, cancel-in-progress false. GitHub는 대기 중 실행을 1개만 유지하므로 빌드 중 3번 연속 머지하면 가운데 실행은 취소될 수 있음(마지막 커밋은 릴리스됨).
- 미검증: actionlint 없음(YAML 파싱·bash 테스트만). 실제 러너 실행 필요.

## 페이지 모드 자동 넘김 (2026-10-31)
- 하단바(페이지 슬라이더 오른쪽)에 재생/일시정지 버튼 + "10s" 텍스트(탭하면 3~60초 슬라이더 행이 슬라이더 위에 열림). 페이지 모드(PAGED)에서만. 연속/패널 모드 변경 없음.
- 타이머는 `common/ReaderContent.kt`의 LaunchedEffect 하나: 키(켜짐, 간격, 오버레이 열림, 페이지, 줌, 전환 페이지)가 바뀌면 처음부터 다시 셈. 오버레이 열림/줌인(`PagedReaderState.spreadFitZoom`보다 큼)/책 전환 페이지에서는 대기만 함. 마지막 페이지 도달 시 OFF(다음 책으로 안 감).
- OFF 조건: 앱 백그라운드(ON_STOP, `AppBackgroundEffect`, Android만), 리더 종료(`ReaderState.onDispose`), 비 페이지 모드. 켜진 동안 `KeepScreenOnEffect`(View.keepScreenOn, Android만).
- 간격만 저장: ImageReaderSettings.autoTurnIntervalSeconds, 마이그레이션 `V14__auto_page_turn.sql`. ON/OFF는 저장 안 함.
- 설정(톱니) 패널의 간격 항목은 만들지 않음(오버레이 행만).
- 미검증: 컴파일 못 함(java 없음). CI android-release로 확인 필요.

## 리더 시계 (2026-10-31, #9 병합됨)
- 설정(톱니) 패널 "Show clock" 토글(기본 OFF, 저장). 켜면 `ReaderClockOverlay`(우하단, 반투명 검정 배경+흰 글씨, 터치 통과)가 모든 리더 모드(paged/continuous/panels)에서 표시. 탭 오버레이가 열려 있는 동안은 숨김(슬라이더 가림 방지).
- 저장: 마이그레이션 `V15__fork_show_clock.sql`(`fork_show_clock`), V14 수정 없음. 포크 마이그레이션은 V15부터 `V<n>__fork_*.sql`.
- 시간: `ClockPlatform`(expect/actual). Android만 구현(기기 12/24h, 분 경계 정렬 갱신, ON_STOP 동안 정지). jvm/wasm은 빈 문자열(미표시).
- 미검증: 컴파일 못 함(java 없음). CI android-release로 확인 필요.

## 19+ 라이브러리 잠금 (2026-11-01) — PR "feat: 19+ library lock (hidden adult library, biometric unlock)"
- 마이그레이션: **V16** `V16__fork_restricted_library.sql` (`AppSettings.fork_restricted_library_id`, nullable TEXT). 설정 이름 `restrictedLibraryId`(코드명), UI 문자열에는 "adult" 없음.
- 상태: `snd.komelia.adult.AdultLockState`(core). `unlocked: StateFlow<Boolean>` 기본 false(콜드 스타트 잠김), `libraryId`(설정값, null이면 기능 꺼짐), `hiddenLibraryId`(지금 숨길 id 또는 null).
- 중앙 필터: `RestrictedKomgaApi`(core, `KomgaApi by delegate`)가 AppModule의 `komgaApi` 두 경로(remote/offline) 모두를 감쌈. library/series/book/collections/readList/referential API만 재정의.
  - libraryIds 인자가 있는 API(getNewSeries, getUpdatedSeries, getBooksOnDeck, collections/readLists getAll, referential 목록)는 서버 필터로 "숨길 것 제외 전체 id"를 넘김. 나머지(검색, 조건 목록, latest, 컬렉션/읽기목록 내용)는 결과를 클라이언트에서 `libraryId`로 거름. 이때 `totalElements`는 그 페이지에서 뺀 개수만큼만 보정(페이지가 짧을 수 있음, 전체 페이지 수는 서버 값).
  - 개별 조회(getOneSeries, getOne(book), getLibrary)는 숨김 라이브러리면 `NotFoundException("Not found")`. `LibraryScreen`은 숨김 id면 빈 화면.
- 잠금 해제: 드로어/네비의 "Libraries" 버튼 길게 누르기(탭 동작 그대로). 버튼 모양은 기능 on/off와 무관하게 동일(항상 long-click 변형 사용). 기능이 꺼졌거나 이미 해제면 아무 일 없음.
- Android(`AdultLockPlatform.android.kt`): `BiometricPrompt` + `BIOMETRIC_STRONG or DEVICE_CREDENTIAL`(API 30 미만은 라이브러리 제약으로 `BIOMETRIC_WEAK or DEVICE_CREDENTIAL`), negative button 없음. 성공 → unlock, 오류/취소 → 아무것도 안 함. 재잠금: `ProcessLifecycleOwner` ON_STOP → lock (MainView에서 세션 내내 구성됨). BiometricPrompt는 같은 Activity의 fragment라 프로세스 ON_STOP을 안 일으킴. API 28-29 기기 자격증명 화면은 ON_STOP 후 성공 콜백이 unlock하므로 최종 상태는 해제.
- 비 Android(jvm/wasmJs): expect/actual 스텁(`rememberAdultUnlockRequest` = 아무것도 안 하는 람다, `AdultRelockEffect` = 없음). 설정이 있으면 라이브러리는 숨겨진 채 해제 수단 없음.
- 화면 갱신: `MainScreenViewModel`이 `hiddenLibraryId` 변화 시 메인 스택을 Home으로 교체+reload, 재잠금 시 루트 스택(리더/설정)을 MainScreen까지 pop. `AppModule`은 `hiddenLibraryId` 변화 시 `KomgaAuthenticationState.reloadLibraries()`.
- 설정 항목: 외형(Appearance) 설정의 드롭다운(`settings_restricted_library*`, ko 포함 `values-ko`). 설정값이 있으면 해제 상태에서만 보임(잠김 땐 숨김). 새로 고르면 즉시 lock.
- 위험한 곳(컴파일 못 함): expect/actual 3개 타깃, `androidx.biometric:biometric:1.1.0`·`androidx.lifecycle:lifecycle-process:2.10.0` 버전, `combinedClickable` opt-in, `Page(...)` 생성자 인자(RemoteBookApi 것과 동일), `LabeledEntry<String?>`, `values-ko` 리소스 폴더, 마이그레이션 파일 등록.
- 남은 누출 가능성: 저자 이름 자동완성(`getAuthorsNames/Roles`), `getSeriesTags(libraryId)`, 컬렉션/읽기목록 카드의 항목 수·썸네일(섞인 항목), 검색 결과 전체 건수/페이지 수(서버 값).

## 19+ 잠금 v2: 여러 라이브러리 + 길게 누르기로 선택 (2026-11-01)
- 마이그레이션 **V17** `V17__fork_restricted_libraries.sql`: 새 열 `fork_restricted_library_ids` (TEXT NOT NULL DEFAULT '', 쉼표 구분). V16의 단일 id는 UPDATE로 복사. 옛 열 `fork_restricted_library_id`는 남겨 두고 코드에서 쓰지 않음. 설정 코드명 `restrictedLibraryIds: Set<String>`(`getRestrictedLibraryIds/putRestrictedLibraryIds`).
- `AdultLockState`: `libraryIds`, `hiddenLibraryIds`, `currentHiddenLibraryIds()`, `isHidden()`(집합 포함 여부). `RestrictedKomgaApi`는 `isHidden`만 쓰므로 필터는 모든 id에 적용됨.
- 설정 > 외형의 19+ 항목 제거. 라이브러리 목록 제목(드로어/네비의 Libraries 버튼) 길게 누르기: 집합이 비었거나 해제 상태 → unlock 후 `RestrictedLibrariesDialog`(체크박스, 변경 즉시 저장). 잠김+비어 있지 않음 → BiometricPrompt, 성공 시 unlock + 다이얼로그.
- 비 Android: `adultLockSupported=false`라 길게 눌러도 아무 일 없음(선택 불가, 해제 불가).
- 미검증: 컴파일 못 함.

## 라이브러리 정렬/필터 기억 + 태그 탭은 전체 라이브러리 검색 (2026-11-01)
- 마이그레이션 **V18** `V18__fork_library_series_filter.sql`: `AppSettings.fork_library_series_filter` (TEXT NOT NULL DEFAULT ''). 값은 JSON(`SavedSeriesFilter`, series/SavedSeriesFilter.kt). 설정 API `getLibrarySeriesFilter/putLibrarySeriesFilter`(CommonSettingsRepository).
- 모든 라이브러리 화면(전체 보기 포함)이 한 세트를 공유. 변경 즉시 저장(`LibrarySeriesTabState.saveFilter`), 화면 진입 시 복원(`restoreSavedFilter`). 검색어는 저장 안 함. "Reset filters" → 기본값 저장.
- 현재 라이브러리에 없는 태그/장르/출판사/언어/연령/출간연도/저자는 적용만 건너뛰고(`SeriesFilterState.restore`), 저장값에서는 지우지 않음(`unavailable`을 저장 시 합침). 저자는 이름 검색으로 확인(조회 실패 시 유지).
- 장르/태그/저자 칩 탭 → `LibraryScreen(null, filter)`(전체 라이브러리 화면 재사용, `SeriesScreenFilter.libraryIdFor`). 필터가 넘어오면 임시 필터라 저장/복원 안 함. 19+ 숨김은 기존 `RestrictedKomgaApi`가 그대로 적용. 다른 칩(출판사, 상태, 연령, 언어)은 기존처럼 해당 라이브러리.
- 알려진 한계: 이미 기본값인데 숨겨진 저장값만 남은 경우 Reset은 상태 변화가 없어 저장을 다시 하지 않음.
- 미검증: 컴파일 못 함(java/SDK 없음).

## 시리즈 별점 ★N 태그 (2026-11-01)
- 별점 = Komga 시리즈 태그 `★N`(U+2605, N=1..5). 다른 저장소/DB 캐시 없음, 항상 시리즈 메타데이터에서 읽음(cBossard가 양방향 동기화).
- 새 파일: `komelia-ui/.../ui/pages/SeriesRating.kt` (파싱/갱신 `SeriesRating`, 별 UI `SeriesRatingStars`, 완독 프롬프트 `SeriesRatingPrompts` + `SeriesRatingPromptHost`).
- 설정: `withRating`이 `★*` 전부 제거 후 `★N` 추가, 다른 태그 유지. 같은 별 다시 탭 → 해제. `SeriesViewModel.setRating`이 즉시 반영, 서버 실패 시 되돌리고 오류 알림.
- 프롬프트: `ReaderState.onProgressChange`가 마지막 페이지 근처에서 책을 다시 조회해 completed 확인 → `getBookSiblingNext == null`(시리즈 마지막 책) → 별점 없음이면 `MainView`의 호스트가 다이얼로그 표시.
- 한계: 이미지 리더(ReaderState)만 연결. Ttsu/Komga EPUB 리더 완독은 프롬프트 안 뜸. 한국어 `dialog_confirm`="확인"을 values-ko에 추가(앱 전체 확인 버튼에 적용).
- 미검증: 컴파일 못 함(java/SDK 없음). `tags` 타입은 List<String>으로 가정.

## 19+ 잠금: 재인증 후 같은 화면 유지 (2026-11-01)
- 이전: ON_STOP마다 `lock()` → `MainScreenViewModel`이 리더 pop + 메인 스택 Home 교체. 인증해도 책 위치를 잃음. 마이그레이션 변경 없음(V16/V17/V18 그대로).
- 지금: `AdultLockState.lockOnBackground()`(Android `AdultRelockEffect`의 ON_STOP). 숨김 라이브러리 화면이 열려 있으면 `resumePending=true` + 잠금(API 필터는 즉시 적용, 유예 없음)만 하고 **화면 스택은 그대로**. 아니면 예전처럼 일반 잠금.
- "숨김 라이브러리 화면" 판별: 화면이 `AdultLockScreenTag(libraryId)`(platform/AdultLockScreenTag.kt)로 지금 보이는 내용의 libraryId를 등록. 적용: ImageReader, Epub, Book, Oneshot, Series, Library 화면. 컬렉션/읽기목록 화면은 태그 없음(일반 잠금).
- 오버레이: `AdultResumeOverlay`(MainView 최상단, Android 구현). 불투명 배경으로 아래 화면을 완전히 가리고 터치 차단. 액티비티가 RESUMED가 되면 BiometricPrompt 자동 표시.
  - 성공 → `unlockAfterResume()`: 오버레이 제거, 화면 리셋 없음(`consumeKeepScreens`), `screenReloadFlow`로 잠긴 동안 실패했을 수 있는 데이터만 재조회. 리더는 같은 ViewModel이라 책/페이지/모드/줌/읽기 진행 그대로.
  - 취소/실패/뒤로가기 → `cancelResume()`: 잠금 유지, 리더 pop + Home 교체(예전 동작). 진행은 리더가 페이지 변경 때마다 저장한 값 유지.
  - 시스템 취소(`ERROR_CANCELED`, 인증 중 다시 백그라운드)는 오버레이 유지, 다음 RESUME에 다시 표시.
- 프로세스 종료(5번): **자동 복원 안 함**. 재실행은 항상 잠김 + 오버레이 대상 아님. 인증 후 책을 직접 열면 서버에 저장된 마지막 페이지에서 이어 읽음(기존 동작). 이유: 복원된 Voyager 스택의 리더가 잠긴 API에서 책 조회 실패 → 자동 복원은 스택 복원/인증 순서를 건드려야 해서 침습적.
- 알려진 한계: 로딩 중(libraryId 미확정)에 백그라운드로 가면 일반 잠금. 시리즈/책 화면의 SSE 핸들러가 잠긴 동안 재조회해 실패할 수 있음(해제 후 reload로 복구).
- 테스트: `komelia-domain/core/src/commonTest/.../adult/AdultLockStateTest.kt`(순수 Kotlin 상태 로직). 러너에 Android SDK/java가 없어 실행 못 함 → 첫 컴파일·테스트는 릴리스 빌드/CI. Android 오버레이·BiometricPrompt 흐름은 실기기 확인 필요.

## 19+ 잠금: 컬렉션/읽기 목록에서 연 책도 재인증 후 유지 (2026-11-01)
- 위 "재인증 후 같은 화면 유지" 방식을 그대로 재사용(같은 `AdultLockScreenTag`/오버레이). 판단은 책·시리즈 화면별: 리더/책/시리즈는 원래 자기 libraryId로 태그됨.
- 컬렉션·읽기 목록 화면: 지금 보이는 항목(`series`/`books`)의 libraryId 전체를 태그(`AdultLockScreenTag(Collection<KomgaLibraryId>)`, `AdultLockState.registerVisibleScreen(token, Collection)`). 하나라도 잠금 라이브러리면 그 화면도 잠금(오버레이로 가림). 모두 일반 라이브러리면 예전처럼 일반 잠금.
- 로딩 중: `ImageReaderScreen(libraryIdHint)`(`readerScreen(book)`이 book.libraryId를 넘김)과 EpubScreen의 `book`으로 책 로딩 전에도 태그. 로딩이 잠금에 끊겨 Error가 되면, 해제 후 `screenReloadEvents`에서 같은 책으로 `initialize` 재시도(이미지 리더). BookScreen/Oneshot/Series는 기존대로 vm의 항목이 이미 있으면 그 libraryId 사용.
- 한계: bookId만으로 열린 리더(힌트 없음)는 로딩 중 일반 잠금. Epub 리더는 로딩 실패 시 재시도 없음(Error 화면).
- 테스트: `AdultLockStateTest`에 혼합 컬렉션, 일반 항목만 있는 읽기 목록, 잠금 항목 있는 읽기 목록, 책 로딩 상태(힌트 유무) 추가. 러너에 Android SDK/java가 없어 실행·컴파일 못 함 → 첫 컴파일은 릴리스 빌드.

## 글자 양에 맞춘 자동 넘김 (ML Kit OCR) (2026-11-01)
- 자동 넘김 오버레이(하단 "10s" 탭)의 슬라이더 아래에 "글자 양에 맞춰 조절"(기본 OFF). 켜면 페이지별 지연 = clamp(기본 간격 + 글자당 ms × 글자 수, 최소, 최대). 기본: 글자당 100ms, 최소 2s, 최대 30s. 꺼져 있으면 동작 변화 없음.
- 마이그레이션 **V19** `V19__fork_text_aware_auto_turn.sql`(ImageReaderSettings에 `fork_auto_turn_*` 5열: text_aware, per_char_ms, min_seconds, max_seconds, ocr_language). 설정 API `getTextAwareAutoTurn/putTextAwareAutoTurn`(`TextAwareAutoTurnSettings`, core `snd.komelia.pages`). OCR 언어 기본 JAPANESE, 선택 저장.
- 순수 로직(core `snd/komelia/pages/TextAwareAutoTurn.kt`): `TextAwareDelay.delayMs`, `OcrTextCounter`(공백·기호 제외, 글자/숫자만 셈; 신뢰도 0.4 미만 줄 제외; 블록 글자 3자 미만=고립 기호/짧은 효과음 제외), `SimpleLru`(50). 테스트 `commonTest/.../pages/TextAwareAutoTurnTest.kt`.
- UI(`komelia-ui/.../ui/pages/`): `TextAwareAutoTurnState`(설정+글자 수 캐시+대기), `TextAwareAutoTurnSettingsPanel`(스위치, 슬라이더, OCR 언어 행: 없음/다운로드 중/설치됨 + 다운로드 버튼, 이유 문구), `PageTextRecognizer`(인터페이스; expect `rememberPageTextRecognizer`). jvm/wasm은 `NoPageTextRecognizer`(null → 기본 간격).
- 타이머(`ReaderContent` LaunchedEffect): 기본 간격으로 시작, 그 안에 글자 수가 도착하면 남은 시간을 조정, 못 오면(또는 OCR 실패) 기본 간격에 넘김. 다음 스프레드는 현재 페이지 표시 중 미리 OCR. 키는 책+페이지+언어, 이미지는 `BookImageLoader.loadImage`로 따로 디코드(디스크 캐시 재사용, 리더 이미지와 공유 안 함).
- Android(`PageTextRecognizer.android.kt`): 번들 없는 Play 서비스 ML Kit(`play-services-mlkit-text-recognition`, `-japanese/-korean/-chinese`), 모델은 `ModuleInstallClient`로 요청 시 다운로드(APK 크기 증가 없음). 긴 변 2048px로 축소 후 ARGB 비트맵으로 인식(Default 디스패처). 이미지 데이터는 기기 밖으로 안 나감.
- 업스트림 파일 수정: ReaderState(ctor에 imageLoader, `textAwareAutoTurn`), ReaderViewModel, ReaderContent, SettingsContent, ImageReaderSettings/Repository/Wrapper/Exposed/Table, AppMigrations, strings(values, values-ko), libs.versions.toml, komelia-ui/build.gradle.kts.
- 한계/미검증: java/Android SDK 없어 컴파일·테스트 못 함. ML Kit 일본어 인식기는 세로쓰기 인식률이 낮을 수 있음(실기기 확인 필요). `play-services-base:18.5.0`, ML Kit 버전, `TextRecognizer`가 `OptionalModuleApi`인 점, `Line.confidence` API는 CI에서 확인.

## 2026-11-02 PR #20~#23 수정 요약
- #20 19+ 잠금 오버레이: 오버레이에 잠금 아이콘·문구·해제 버튼 추가. 인증 프롬프트를 즉시 표시하고 재시도 가능하게 변경. 액티비티 정지 때 일찍 잠금. 파일 `AdultLockPlatform.android.kt`, strings(values, values-ko), `AdultLockStateTest`(+25줄). 상세 동작은 코드 참고(이 문서에 더 자세한 기록 없음).
- #21 별점 프롬프트: 별을 누르면 "rememberCoroutineScope left the composition"이 뜨고 저장이 안 되던 문제. `SeriesRatingPromptHost`의 scope를 early return 앞으로 옮겨 다이얼로그가 닫혀도 유지. `onBookProgress`는 CancellationException을 다시 던져 오류 알림을 띄우지 않음.
- #23 ML Kit: 릴리스 빌드 초기화 NPE. R8 keep 규칙 `komelia-app/androidApp/mlkit.pro` 추가(`build.gradle.kts`에 연결), `PageTextRecognizer.android.kt`의 OCR 호출을 예외 안전하게 변경. 원인은 커밋 메시지 기준(R8 규칙 부재). 실기기 미확인.

## 19+ 최근 앱 미리보기 숨김 (2026-11-02, #22)
- 판단 출처: `AdultLockState.viewingRestrictedContent` (기존 `isViewingRestrictedContent()`와 같은 규칙, 화면 태그 `AdultLockScreenTag` 등록 기준을 Flow로 노출). 새 규칙 없음.
- `AdultRecentsPreviewEffect`(common expect, MainView에서 세션 내내 합성). Android: API 33+ `setRecentsScreenshotEnabled(false)`, 그 미만 `FLAG_SECURE`(스크린샷도 막힘). 숨김 해제/dispose 시 복원. ON_PAUSE가 아니라 콘텐츠 표시 시점에 설정. jvm/wasmJs는 no-op.
- 컴파일·실기기 확인 안 함. 잠금 타이밍, 생체 인증, 오버레이는 변경 없음.

## 2026-11-02 PR #25 후 빌드 수정 (#26, #27)
- #26 원인: #25가 `onnxruntime:jvm`의 android 타깃과 설정만 지우고 `androidMultiplatformLibrary` 플러그인은 남겨 Gradle 구성 단계에서 "compileSdk version is not set" 발생. 플러그인 제거(이제 JVM 전용). 데스크톱 의존(desktopApp, core/ui jvmMain)만 이 모듈을 씀. android 플러그인을 쓰는 다른 모듈은 모두 `android {}` 설정이 있음. 워크플로 단계 `android-aarch64_copyJniLibs buildEpubReaders`는 ttsu/ONNX .so를 참조하지 않음.
- #27 원인: #25가 androidApp의 `onnxruntime:jvm` 의존을 지웠는데, 그것이 `imageDecoder:vips`(VipsImageDecoder, VipsSharedLibrariesLoader)를 api로 전달하던 유일한 경로였다. androidApp에 vips를 직접 의존으로 추가.
- 두 수정 모두 Android SDK 없어 컴파일 미검증. main 릴리스 빌드로 확인 필요.

## 세션 기록

- [[Komelia-2026-12-28-1-handoff]] — v0.2.25 실기기에서도 비행기 모드 자동 오프라인 실패: 저장 사용자 조회 완화, 로그인 화면 모델 교체 경합, 복원 경로 저장, 감싼 예외 판별 #2026-12
- [[Komelia-2026-12-26-1-handoff]] — 오프라인에서 앱을 열면 자동으로 오프라인 모드 진입, 온라인 로그인 때 오프라인 데이터 저장 #2026-12
- [[Komelia-2026-12-22-1-handoff]] — 하단 Libraries 길게 눌러 19+ 표시·숨김, 페이지 북마크(Komga 저장)와 Bookmarks 탭, PR #39 머지·v0.2.24 #2026-12
- [[komelia-2026-11-28-1-handoff]] — 리더를 열 때 뜨던 읽기 방식 알림(ReaderTypeNotification) 제거, PR #36 머지·릴리스 #32 #2026-11
- [[komelia-2026-11-18-2-handoff]] — PR #34 병합·v0.2.22 릴리스(토큰 기능 첫 컴파일), Java4Shell은 AVX-512 CPU 한정 → DS723+ 해당 없음, 패치 확인 예약 끔 #2026-11
- [[komelia-2026-11-18-1-handoff]] — PAGES Cloudflare Access 서비스 토큰 헤더(PR #33), 자바 취약점 대응 점검, CI onnxruntime 서브모듈 건너뛰기 #2026-11
- [[Komelia-2026-11-08-2-handoff]] — 자동 넘기기: 그림 양을 선(경계) 픽셀로 측정, 측정값 화면 표시, PR #31 병합, v0.2.20 릴리스 #2026-11
- [[Komelia-2026-11-08-1-handoff]] — 자동 넘기기: 그림(흑백 비율)과 글자 수 중 더 긴 시간 사용, PR #30 병합, v0.2.19 릴리스 #2026-11
