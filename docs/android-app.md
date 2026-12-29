# Android 앱 구조

## 아키텍처: MVVM + 단방향 데이터 흐름 (Jetpack Compose)

```
UI (Compose Screen) ──이벤트──▶ ViewModel ──호출──▶ core 규칙(GameSession) / Repository
        ▲                          │
        └──── StateFlow<UiState> ◀─┘
```

- **Screen**: 상태를 그리기만 한다. 로직 없음. (`ui/*/…Screen.kt`)
- **ViewModel**: 화면 상태(`StateFlow<…UiState>`)를 만들고, 사용자 이벤트를 받아 core/Repository에 위임한다.
- **core (`nonogram-core`)**: 게임 규칙(드래그·실행 취소·클리어 판정·힌트), 솔버, 데일리/연속 기록. Android 의존성 0 → JVM 테스트로 검증, iOS 포팅 기준.
- **Repository**: 콘텐츠(assets), 진행 저장(AtomicFile), 플레이어 상태(DataStore).
- **DI**: `AppContainer` 수동 DI (Hilt 없이 단순하게). ViewModel은 `viewModelFactory`로 생성.

MVP 대신 MVVM을 고른 이유: Compose는 상태를 관찰해 다시 그리는 구조라 ViewModel+StateFlow가 자연스럽고,
화면 회전·프로세스 재생성 시 상태 보존(ViewModel, SavedStateHandle)을 플랫폼이 지원한다. Google 공식 권장 구조이기도 하다.

```
app/src/main/kotlin/com/hyunnyApps/nonogram/
├─ NonogramApplication, AppContainer, MainActivity
├─ ads/      AdConfig, ConsentManager(UMP), AdsManager(초기화), RewardedAdManager, InterstitialAdManager, AppOpenAdManager, FullScreenAdPolicy, BannerAd
├─ data/     ContentRepository, ProgressRepository, PlayerRepository
└─ ui/       home/ pack/ game/ settings/ components/ theme/ NonogramNavHost
```

## 광고

| | debug | release |
|---|---|---|
| AdMob 앱 ID | Google 테스트 ID | `app/admob.properties` |
| 배너 / 보상형 / 전면 / 앱 오프닝 | Google 테스트 ID | `app/admob.properties` |
| 검증 | - | 비어 있음·형식 오류·테스트 ID면 **빌드 실패** |

### 흐름
1. 앱 시작: 이전 동의가 있으면 즉시 `MobileAds.initialize` (백그라운드 스레드)
2. 매 실행마다 UMP 동의 정보 갱신 → 필요 시(EEA·영국 등) 동의 양식 → 끝나면 초기화 재시도. 갱신이 실패했고 이전 동의도 없으면 30초→최대 5분 간격으로 다시 시도
3. 초기화 완료(`AdsManager.ready`) 전에는 어떤 광고도 요청하지 않는다
4. 설정 화면: 동의가 필요한 지역이면 "개인정보 · 광고 동의 설정" 버튼 노출 (UMP 필수 요구사항)

### 배너 (하단 고정, 앱 전체에 1개)
- 320×50 표준 배너, 모든 기기에서 높이 50dp (`AdConfig.USE_LARGE_BANNER = false`)
  - 대형 앵커 적응형(`getLargeAnchoredAdaptiveBannerAdSize`)은 SDK 계산 높이가 폰 108~123dp, 폴드 펼침·태블릿 150dp라 퍼즐 화면을 너무 많이 가린다.
    수익을 비교해 보고 싶으면 `USE_LARGE_BANNER = true` 한 줄로 바꿀 수 있다
  - 예전 앵커 적응형(`getCurrentOrientationAnchoredAdaptiveBannerAdSize`)은 SDK 25.0.0에서 지원 중단(deprecated)되어 쓰지 않는다
- 로드 전에도 배너 높이만큼 자리 확보 → 광고가 늦게 떠도 보드가 밀리지 않음 (오클릭 방지)
- 게임 조작 버튼과 배너 사이 20dp 여백, 완료 화면 버튼은 화면 위쪽에 배치
- 생명주기에 맞춰 pause/resume/destroy
- 성인용 광고 차단: 최대 콘텐츠 등급 T

### 보상형 (힌트)
- 하루 무료 힌트 3개. 다 쓰면 힌트 버튼이 "▶ +3" 광고 버튼으로 바뀌어 누르면 바로 광고 → 3개 받고 1개 즉시 사용
- 힌트가 남아 있어도 옆의 "▶ +3" 버튼으로 미리 충전 가능 (최대 99개)
- 막혔을 때 (게임 상단 돋보기): **틀린 칸 찾기**(그 순간 틀린 칸 표시, 틀린 칸이 없으면 광고 없이 알려줌), **정답 보기**(정답으로 채워 완성, 최고 기록·연속 기록에는 안 들어감). 보상은 광고가 닫힌 뒤 적용
- 미리 1개 로드, 보여준 뒤 즉시 다음 광고 로드, 실패 시 30초→최대 5분 백오프 재시도
- 로드 후 1시간이 지난 광고는 앱으로 돌아올 때(또는 필요해질 때) 새로 받는다

### 전면 (퍼즐 사이)
- 퍼즐 완성 → 결과 화면에서 "목록으로"·"다음 퍼즐"을 누를 때만 (게임 중·앱 시작·종료 때는 없음). 먼저 이동하고 그 위에 광고를 띄운다
- 완성 3판마다 한 번(횟수는 저장해서 앱을 껐다 켜도 이어진다), 처음 퍼즐 3개를 풀기 전에는 없음
- 준비가 안 됐으면 기다리지 않고 그냥 넘어간다. 로드 후 1시간 지난 광고는 퍼즐을 완성한 순간 새로 받는다

### 앱 오프닝 (복귀)
- 다른 앱에 30분 이상 있다가 돌아올 때만, 1시간에 한 번까지. 앱을 처음 켤 때(콜드 스타트)는 없음
- 돌아온 순간 광고가 준비돼 있을 때만 (기다리게 하지 않음). 로드 후 4시간 지나면 버림

### 전면형 광고 공통 규칙 (`ads/FullScreenAdPolicy.kt`, 숫자는 여기서 조정)
- 전면·앱 오프닝·보상형 중 어느 것이든 끝난 뒤 3분 안에는 전면·앱 오프닝을 띄우지 않는다
- 다른 광고가 떠 있는 동안에는 띄우지 않는다

### 운영 ID 넣기
`app/admob.properties`에 값을 채운다.
```
admob.appId=ca-app-pub-XXXXXXXXXXXXXXXX~YYYYYYYYYY
admob.bannerId=ca-app-pub-XXXXXXXXXXXXXXXX/ZZZZZZZZZZ
admob.rewardedId=ca-app-pub-XXXXXXXXXXXXXXXX/WWWWWWWWWW
admob.interstitialId=ca-app-pub-XXXXXXXXXXXXXXXX/VVVVVVVVVV
admob.appOpenId=ca-app-pub-XXXXXXXXXXXXXXXX/UUUUUUUUUU
```
CI에서는 `-Padmob.appId=…` 처럼 넘겨도 된다(파일보다 우선).

### 디버그에서 동의 양식 테스트
```bash
./gradlew installDebug -Pump.debugEea=true                       # 에뮬레이터
./gradlew installDebug -Pump.debugEea=true -Pump.testDeviceId=…   # 실기기 (logcat에 해시 ID가 출력됨)
```

## 디자인 컨셉: 모눈종이 노트

"AI 템플릿 같은" 기본 Material 화면을 피하려고, 앱 전체를 하나의 물성으로 통일했다.
- **배경**: 크림색 모눈종이 (`PaperBackground`), 밤에는 남색 노트
- **색**: 만년필 잉크(네이비) · 빨간 색연필(강조/버튼) · 형광펜(선택/강조) · 마스킹테이프
- **글꼴**: 제목·숫자·버튼은 손글씨체, 본문은 시스템 글꼴 (가독성). 손글씨체는 언어별로 다르다 (모두 SIL OFL)
  - 한국어·영어: Gaegu (`res/font/hand.ttf`)
  - 일본어: Klee One (`res/font/hand_ja.ttf`), 중국어 번체: Iansui (`res/font/hand_zh_hant.ttf`) — 앱 문자열·퍼즐 이름 글자만 추린 글꼴. 한국어 Gaegu 도 자주 쓰는 한글 2,350자 + 사용 글자로 추림
  - 언어별로 리소스 이름을 나눈 이유: 같은 이름을 언어 폴더로 나누면 앱을 켠 채 언어를 바꿀 때 글꼴이 안 바뀐다 (`Theme.kt` 의 `HandFont`)
  - 문자열을 바꾸면 다시 추린다: `scripts/fetch_fonts.sh && python3 scripts/subset_fonts.py` (fonttools 필요)
- **언어**: 기본 영어(`values`), 한국어 `values-ko`, 일본어 `values-ja`, 중국어 번체 `values-b+zh+Hant`. 그 밖의 언어 기기는 영어
- **아이콘**: 이모지·기성 아이콘 대신 직접 그린 12×12 픽셀 아이콘 (`PixelIcons`)
- **부품** (`ui/components/Notebook.kt`): 종이 카드(살짝 기울임, 테이프), 스티커 버튼(잉크 테두리 + 딱 떨어지는 그림자, 누르면 눌림), 난이도 꼬리표, 연필 밑줄, "참 잘했어요" 도장
- **팩** = 스프링 노트, **컬렉션** = 폴라로이드, **퍼즐 목록** = 메모지

## 게임 연출·손맛
- **줄 완성**: 단서 위로 형광펜이 지나가고(0.7초) 숫자에 연필 줄이 그어짐 + 효과음 + 진동
- **칠하기**: 칸마다 연필 사각 소리 + 가벼운 진동 (같은 소리 45ms 간격 제한)
- **완성 연출**: 단서·격자가 사라지고 그림이 가운데로 모이며 대각선 물결로 컬러 그림이 칠해짐(2초) → "참 잘했어요" 도장 쾅 → 결과. 다시 열면 연출 없이 결과 (`ui/game/RevealBoard.kt`)
- **효과음**: 외부 음원 없이 `content/scripts/make_sounds.py`로 합성 (라이선스 문제 없음)
- 설정에서 효과음·진동 각각 끄기 가능

## 기기·화면 크기 대응 (폰 · 폴드 · 태블릿 · 분할 화면)
기기 종류가 아니라 **지금 창의 크기(dp)** 로 배치를 고른다 → 새 기기가 나와도 같은 규칙으로 동작.

| 상황 | 배치 |
|---|---|
| 폰, 폴드 커버(약 340~410dp 폭) | 세로 고정. 보드 아래 조작부 |
| 폴드 펼침(약 690~990dp), 세로 태블릿 | 자유 회전. 보드 아래 조작부(폭 560dp 제한), 홈은 가운데 640dp |
| 가로 태블릿, 가로로 긴 분할·자유 창 | 보드 오른쪽에 조작부, 완성 화면도 그림 \| 결과 |
| 폭 840dp 이상 홈 | 두 단: 왼쪽 오늘 할 일, 오른쪽 퍼즐 책장 |

- **방향**: 디스플레이 짧은 변이 600dp 미만(폰·폴드 커버)이면 세로 고정, 이상이면 자유 회전 (`MainActivity.applyOrientationPolicy`).
  Android 16(API 36 타깃)부터 600dp 이상 화면에서는 시스템이 방향 고정을 무시하므로 같은 기준을 쓴다. 분할 화면에서는 요청이 무시되므로 모든 화면이 어떤 비율에서도 성립하게 만들었다.
- **게임 배치 결정** (`ui/game/GameLayout.kt`): 아래 배치와 옆 배치에서 보드가 가질 수 있는 크기를 비교해 더 큰 쪽(비슷하면 아래 배치).
- **보드 칸 크기**: 최대 72dp (큰 태블릿에서 작은 판이 과하게 커지지 않게, `BoardMetrics`)
- **글꼴 크기 설정**: 스티커 버튼 글자는 칸에 맞춰 자동 축소(최대 200% 글꼴에서 확인)
- **안전 영역**: 위쪽(상태바·카메라 홀)은 각 화면, 좌우(가로 화면의 카메라 홀·내비게이션 바)는 앱 전체에서 한 번
- **화면 재생성**: 폴드 접기/펴기·회전으로 화면이 다시 만들어져도 퍼즐 진행(ViewModel), 확대 상태, 튜토리얼 연습판, 알림으로 들어온 이동이 유지된다

## 재방문 장치
- **첫 퍼즐**: 튜토리얼 끝의 "퍼즐 시작하기"를 누르면, 아직 푼 퍼즐이 없는 사용자는 입문 노트의 첫 퍼즐로 바로 들어간다
- **입문 노트**: 여러 팩에 흩어진 10×10 이하 흑백 퍼즐 28개를 모은 노트. 홈 기본 탭 맨 위에 있고, 다 풀 때까지 "다음 퍼즐"이 노트 안에서 이어진다. 퍼즐은 원래 팩에도 그대로 있고 진행을 함께 쓴다 (목록·순서는 `ContentRepository.kt` 의 `STARTER_PUZZLES`)
- **다음 퍼즐**: 오늘의 퍼즐·팩 마지막 퍼즐을 풀어도 안 푼 퍼즐로 이어진다 (`ContentRepository.nextPuzzle`)
- **공유**: 글에 스토어 링크(`utm_source=share`), 그림 아래에 앱 이름
- **이어서 그리기**: 마지막으로 연 미완성 퍼즐을 홈 상단에서 바로 이어하기 (칠한 비율 표시)
- **매일 알림**: 설정 또는 첫 완성 후 제안 카드에서 켬. 아침 8시/낮 12시/저녁 7시/밤 9시. 오늘의 퍼즐을 이미 풀었으면 보내지 않음. 알림을 누르면 오늘의 퍼즐로 바로 이동. Android 13+ 알림 권한은 켤 때 요청 (`reminder/DailyReminder.kt`, WorkManager)
- **평점·리뷰 요청**: 퍼즐 5개 이상 푼 뒤 결과 화면을 떠날 때, 전면 광고를 안 띄운 경우에만 Play 앱 내 리뷰 창 요청. 60일에 한 번까지. 창을 띄울지는 Play 가 정하고, 스토어에서 설치한 앱에서만 뜬다 (`review/ReviewPrompter.kt`)
- **연속 기록 지키기**: 2일 이상 이어온 기록이 어제 하루 끊겼으면 홈에 카드 → 보상형 광고 시청 시 어제 푼 것으로 처리
- **칠하기 색**: 6가지 (다크 모드는 밝은 색으로 자동 전환)
- **내 컬렉션**: 완성한 컬러 그림 모음

## 저장
- 퍼즐 진행: `files/progress/<puzzleId>.json` (AtomicFile), 목록용 요약 `summary.json`
- 저장 시점: 칸 변경 후 0.4초 디바운스, 화면이 가려질 때(onPause), ViewModel 종료 시. 앱 범위 코루틴에서 써서 화면이 닫혀도 끝까지 쓴다
- 손상되었거나 판 크기가 다른 저장 파일은 무시하고 새로 시작한다
- 힌트·연속 기록: DataStore

## 로컬에서 실행하기

### 터미널만으로 (Android Studio 불필요) — 권장
```bash
git clone -b claude/blissful-pasteur-grgmnf https://github.com/2ls2891/Dev.git nonogram
cd nonogram
scripts/run-android.sh          # SDK 설치 → 에뮬레이터 생성·부팅 → 빌드 → 설치 → 실행
```
- 필요한 것: **JDK 17+** 하나 (`brew install --cask temurin@21`). 나머지(SDK, 에뮬레이터, 시스템 이미지)는 스크립트가 받는다.
- 처음 한 번은 약 3GB를 받는다. 이후 실행은 빌드·설치만 하므로 빠르다 (에뮬레이터가 켜져 있으면 재사용).
- SDK 위치: `ANDROID_HOME` → `local.properties` → `~/Library/Android/sdk` (Android Studio 기본 위치와 같아 공유된다)
- Apple Silicon은 arm64 이미지, Intel 맥은 x86_64 이미지를 자동 선택 (Android 16 / API 36, Google Play 포함)

| 명령 | 용도 |
|---|---|
| `scripts/run-android.sh --logs` | 실행 후 앱 로그 보기 (크래시 확인) |
| `scripts/run-android.sh --eea` | 유럽 사용자처럼 광고 동의 양식 테스트 |
| `scripts/run-android.sh --wipe` | 에뮬레이터 초기화 후 실행 (첫 실행 상태) |
| `scripts/run-android.sh --device` | USB로 연결한 실기기에 설치 |
| `scripts/run-android.sh --stop` | 에뮬레이터 종료 |
| `scripts/run-android.sh --lang en` | 앱을 영어로 보기 (기본은 한국어. 기기 언어는 그대로) |

코드를 고친 뒤에는 같은 명령을 다시 실행하면 된다.

### Android Studio로
**Android Studio Quail 4 (2026.1.4) 이상** (AGP 9.4 지원 버전)에서 폴더를 열고 `app` 실행 구성을 Run.

디버그 빌드는 Google 테스트 광고가 나온다 (배너에 "Test Ad" 표시).
Python·콘텐츠 도구는 필요 없다 (생성된 퍼즐이 `content/packs/`에 커밋되어 있음).

## 화면 스냅샷 (디자인 검토)

에뮬레이터 없이 JVM(Robolectric)에서 실제 화면을 렌더링해 `docs/screenshots/`에 저장한다.
```bash
./gradlew :app:testDebugUnitTest      # 단위 테스트 + 화면 스냅샷 갱신
```
시나리오는 `app/src/test/.../screenshot/Screenshots.kt` (홈, 팩, 게임 진행/완료, 컬러, 튜토리얼, 규칙).
기기 크기별 화면은 `DeviceScreenshots.kt` → `docs/screenshots/devices/` (폴드 커버 344/412dp, 폴드 펼침 690/984dp·가로,
태블릿 세로/가로, 폰 가로 창, 작은 폰+글꼴 200%). 배너 자리는 실제와 같은 320×50으로 그린다.
화면을 바꾸면 스냅샷도 함께 커밋해 변경 전후를 비교한다.

## 출시 전 체크리스트
- [x] `applicationId` = `com.hyunnyApps.nonogram` (디버그: `com.hyunnyApps.nonogram.debug`)
- [x] `app/admob.properties` 운영 ID 입력 (앱·배너·보상형·전면·앱 오프닝 모두 사용 중)
- [x] 데일리 시작일(epoch) 2026-10-19(월) 확정, 일정 385일(55주). 출시일보다 앞서면 문제없고, 출시 후에는 바꾸지 말 것 (`Builder.kt` 의 `epoch`)
- [ ] 앱 이름·아이콘 확정 (`res/values*/strings.xml`, `res/drawable/ic_launcher_foreground.xml`)
- [ ] 서명 키 / Play App Signing 설정, `./gradlew bundleRelease`
- [ ] 개발자 웹사이트에 app-ads.txt 게시 → AdMob 앱 검토 (내용은 `docs/store/app-ads.txt`, 개인정보처리방침·스토어 문구·데이터 보안 초안도 `docs/store/`)
- [ ] AdMob → 개인정보 보호 및 메시지: 이 앱에 유럽 규정(GDPR) 메시지 게시. 없으면 앱 로그에 `no form(s) configured` 가 나오고 유럽 사용자에게 동의 양식을 띄울 수 없다
- [ ] Play Console: 데이터 보안(광고 ID 수집), 타깃 연령 13세 이상, 광고 포함 표시
- [ ] 개인 계정이면 비공개 테스트 12명 × 14일
