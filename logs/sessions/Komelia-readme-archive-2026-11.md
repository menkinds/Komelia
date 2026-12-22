# Komelia README_CLAUDE에서 옮긴 기록 2026-11

## 현재 상태 — 2026-11-08에 옮김

- 빌드·테스트를 실제로 돌린 기록은 없음(이 세션들에 java/Android SDK 없음). 11-02에 #25 후 빌드 오류가 두 번(#26, #27) 나왔다는 것은 릴리스 빌드(CI)가 컴파일을 확인했다는 뜻으로 추정. CI 로그는 미확인. #27 후 빌드 성공 여부는 미확인.

## 현재 상태 — 2026-12-22에 옮김

- 2026-11-08: PR #30 병합(main a3f6f2e) → android-release 성공, 릴리스 v0.2.19(서명 arm64 APK). 자동 넘기기가 그림(검은 픽셀 %) 기준 시간과 OCR 글자 기준 시간 중 더 긴 쪽을 씀. DB V20(`fork_auto_turn_per_ink_percent_ms`, 기본 300). TextAwareAutoTurnTest 14/14 통과, komelia-ui·sqlite JVM 컴파일 통과(이 세션에서 실제 실행). 실기기 감(1%당 ms 기본값)은 미확인.

- 2026-11-08 (2): PR #31 병합(main 970ef65) → android-release 성공, 릴리스 v0.2.20. 자동 넘기기의 그림 기준을 검은 픽셀 %에서 선(경계) 픽셀 %(`EdgeRatio`, 샘플 폭 400px, 이웃 밝기 차 48 이상)로 교체. 설정 "측정값 화면에 표시"(저장 안 함)를 켜면 리더 왼쪽 위에 `선 · 검은 · 글자 → 초` 표시. 슬라이더 "그림(선) 1%당 ms"(DB 컬럼 `fork_auto_turn_per_ink_percent_ms` 그대로, 기본 300). TextAwareAutoTurnTest 17/17, komelia-ui JVM 컴파일 통과. 실제 페이지의 선 %는 미측정.
