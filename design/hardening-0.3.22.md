0.3.22(같은 은행 두 통장 PR #123 · 자산 화면 PR #124)를 내며 드러난 개선 후보입니다(전역 지침: 릴리스 때 이슈로 등록하고 그대로 릴리스).

- [ ] 자산 화면 새 부분(아이콘·색 고르기 줄, '내 통장 포함' 칩, 용돈 카드 아래 '내 통장' 줄, 나만 보는 통장 고치기)을 기기에서 보지 못함 · 램 부족·연결 기기 없음으로 단위 시험·CI만 · 다음에 폰이나 에뮬레이터로 배치·문구 확인 · `ui/AssetsScreen.kt`, `ui/AccountLook.kt`, `ui/AccountScreens.kt`, `ui/HomeScreen.kt`
- [ ] 잔액 맞춤 차이의 그 전 기억(kv `anchor.prevs`·`private.balances`의 `pb`)을 쓰는 코드에 JVM 시험이 없음 · `writePrivateAnchor`·`rememberAnchor`는 코드 읽기로만 확인 · 순수 함수로 빼 `BanksTest`에 · `capture/CaptureProcessor.kt`
- [ ] 같은 알림 판정(`Banks.sameNotice`)이 같은 잔액·3분으로 어림 · 3분 안에 금액이 맞아떨어지는 다른 거래 두 건이면 앞 맞춤을 그 전 기억으로 남기지 않음(차이가 한 번 덜 보임) · 알림 원문 경로(`Notices`)와 묶어 보기 · `logic/Banks.kt`
- [ ] 백업 복원 때 나만 보는 통장 kv는 합치기만 함 · 이름·아이콘을 지운 뒤 예전 백업을 복원하면 되살아남 · 지운 표시를 두거나 그대로 받아들이기로 정하기 · `importPrivate`
- [ ] 쌓은 PR(#124가 #123 위)은 base가 main이 아니라 PR CI가 늦게 돎 · 이번엔 리베이스 뒤 트리가 같아 그대로 머지 · `android.yml`의 pull_request 대상 브랜치에 `claude/**`를 더할지 · `.github/workflows/android.yml`
