# 스토어 정책 점검표 (스팸·메타데이터·광고·등급)

> 2026-10-18 기준으로 앱 코드·콘텐츠·`listing.md` 를 직접 확인한 결과. 정책 문서는 자주 바뀌므로 제출 직전에 원문을 다시 볼 것.
> - Google Play: 정책 센터 → 스팸 및 최소 기능, 메타데이터, 광고, 가족, 지적 재산권
> - App Store(iOS 출시 시): App Review Guidelines 4.1(모방), 4.3(스팸), 2.3(정확한 메타데이터), 5.1(개인정보)

"4.3 스팸"은 Apple 심사 기준 번호다. Google Play 에는 같은 번호는 없고, **스팸 정책(반복 콘텐츠·같은 앱 여러 개 등록)** 과 **메타데이터 정책(키워드 반복·과장)** 이 같은 역할을 한다. 아래는 두 스토어 모두를 기준으로 했다.

## 1. 이번에 고친 것

| 항목 | 내용 |
|---|---|
| 민감 소재 퍼즐 제외 | 술 7, 담배 1, 가운뎃손가락 1, 종교 상징·시설 15, 일본 지도(독도 표기 논란 가능) 1 → 팩 37개·데일리 9개 제외. 목록은 `puzzle-tool` 의 `EXCLUDED_KEYS`, 결과는 `content/REPORT.md`. 다음 빌드에서도 자동으로 걸러진다 |
| 데일리 일정 | 빠진 자리 이후를 요일별 난이도에 맞춰 다시 배치, 385일(55주). epoch 2026-10-19 그대로 (출시 전이라 바꿔도 됨) |
| 영어 설명 | griddler, hanjie 삭제 (Griddlers 는 퍼즐 책·사이트 브랜드로 쓰이는 이름이라 상표 분쟁 소지). Picross·네모네모로직·Pic-a-Pix 는 원래 없음 |
| 출처 표기 | 일본어·중국어 번체 퍼즐 이름도 Unicode CLDR 에서 가져온 것이라 라이선스 화면·`content/licenses`·`index.json` 에 반영 |
| 광고 등급 | 대상 연령 13세 이상에 맞춰 광고 최대 등급 T(Teen) (`AdConfig.MAX_CONTENT_RATING`). 개인정보처리방침에 대상 연령·광고 등급을 실제 설정대로 적음 |

남긴 것과 이유: 주사위·화투·조커·슬롯머신·지폐 그림(그림일 뿐 도박 기능이 아님), 칼·활·폭탄·해골(정지된 이모지 그림, 폭력 장면 아님), 똥·구토 얼굴(이모지 수준), 금연 표시(흡연 반대 표시), 알약·주사기(의료). 등급 설문에서 "폭력·도박·약물 없음"으로 답해도 사실과 맞다. 더 보수적으로 가려면 `EXCLUDED_KEYS` 에 키를 더하고 `prune` 을 다시 돌리면 된다 (`docs/content-pipeline.md`).

## 2. 스팸·복제 (Apple 4.3 / Google 스팸 정책)

| 확인 | 상태 |
|---|---|
| 템플릿·리스킨 앱이 아님 | ✅ 직접 만든 코드, 모눈종이 노트 디자인, 자체 퍼즐 생성·검증 도구 |
| 퍼즐을 다른 사이트에서 가져오지 않음 | ✅ MIT 이모지 그림을 변환하고, 모든 퍼즐이 추리만으로 답이 하나인지 검증 |
| 같은 계정에 비슷한 앱 여러 개 | ⚠️ **같은 개발자 계정의 Everyday Puzzle 에 노노그램 모드가 있으면** 두 앱의 기능이 겹친다. Apple 은 이 경우를 4.3 으로 거절하는 일이 가장 많다. 겹친다면 설명·스크린샷에서 이 앱만의 기능을 앞세우고, 심사 메모에 차이를 적는다 |
| 변형 앱 따로 내지 않기 | 이 앱 하나에 흑백·컬러·데일리·무한 모드를 모두 넣었다. "컬러 버전", "쉬운 버전" 같은 앱을 따로 올리지 말 것 (Google 반복 콘텐츠, Apple 4.3(a)) |
| 이름이 다른 앱과 겹치지 않음 | ✅ 2026-10 검색에서 "Nonogram Notebook" 이라는 앱은 찾지 못함. 제출 전에 각 스토어에서 4개 언어 이름을 다시 검색할 것 |
| 아이콘·이름이 유명 앱을 흉내 내지 않음 | ✅ 하트 모눈 아이콘, 일반 명사(노노그램) + 노트 |

노노그램 앱은 이미 많다(포화 카테고리). Apple 은 이런 경우 차별점이 보이지 않으면 4.3(b)로 거절할 수 있다. iOS 제출 시 App Review 메모 초안:

```
Nonogram Notebook is an original nonogram game built from scratch (own code, own art pipeline, own design).
What is different from other nonogram apps:
- Every one of the 2,500+ puzzles is verified by our own solver to have a single solution reachable by logic alone.
- A daily puzzle whose difficulty follows the weekday, with streaks and an archive of past days.
- Endless mode generates new logic-only puzzles on the device (10x10, 15x15, 20x20).
- Large-board helpers: automatic zoom to a finger-friendly size and an enlarged clue bar for the current row/column.
- Graph-paper notebook design with handwriting fonts, fully localized in Korean, English, Japanese and Traditional Chinese.
- An illustrated how-to-play tutorial with a practice board for first-time players.
No account or login is required. Ads: AdMob banner, optional rewarded ads, and frequency-capped interstitial/app-open ads.
```

## 3. 스토어 문구 (Google 메타데이터 / Apple 2.3)

| 확인 | 상태 |
|---|---|
| 이름 30자 이하, 이름에 키워드 나열 없음 | ✅ ko 17 · en 28 · ja 18 · zh 14 · de 27 · fr 28 · es 30 · pt 29자. "앱 이름: 부제" 한 단계만 |
| 같은 단어 반복·키워드 목록 없음 | ✅ 다른 이름은 첫 문단에 한 번씩만 |
| 과장 표현(최고, No.1, 1위, best, #1) 없음 | ✅ |
| 가격·할인·"지금 설치" 같은 문구가 이름·아이콘에 없음 | ✅ |
| 출처 없는 사용자 후기 없음 | ✅ |
| 다른 회사 상표·경쟁 앱 이름 없음 | ✅ (Picross/ピクロス, 네모네모로직, Griddlers, Hanjie, Pic-a-Pix 제외) |
| 숫자 주장이 사실과 맞음 | ✅ 퍼즐 2,514개(팩 2,129 + 데일리 385) ≥ "2,500+", 배지 14개, 칠하기 색 6가지, 최대 30×30, 5단계 난이도 |
| 광고 포함을 밝힘 | ✅ 설명 끝에 "광고가 포함되어 있습니다" + Play Console "광고 포함: 예" |
| 스크린샷이 실제 앱 화면 | `docs/screenshots/` 사용. 없는 기능·다른 앱 화면 금지. 문구를 얹는 것은 괜찮다 |
| 일본어 "お絵かきロジック" | ⚠️ 일본에서 일반 명칭처럼 쓰이고 같은 단어를 이름에 쓴 앱도 많지만, 상표 등록 여부는 확인하지 못했다. 걱정되면 출시 전에 J-PlatPat(일본 특허청 검색)에서 "お絵かきロジック", "イラストロジック" 을 검색하고, 등록돼 있으면 이름에서 빼고 설명에만 "〜とも呼ばれる" 형태로 둔다 |

## 4. 광고 (AdMob·Google Play 광고 정책)

| 확인 | 상태 |
|---|---|
| 전면 광고는 자연스러운 쉬는 지점에서만 | ✅ 퍼즐을 완성한 뒤 결과 화면에서 나갈 때만, 3판에 한 번, 다른 전면형 광고 뒤 3분 간격 |
| 앱 시작·종료·뒤로 가기 때 갑자기 뜨는 광고 없음 | ✅ 앱 오프닝 광고는 30분 이상 다른 앱에 있다 돌아올 때만, 1시간에 한 번 |
| 처음 쓰는 사용자에게 전면형 광고 없음 | ✅ 퍼즐 3개를 풀기 전에는 전면·앱 오프닝 광고를 띄우지 않음 |
| 보상형 광고는 사용자가 고르고, 보상을 먼저 알림 | ✅ "광고 보고 힌트 받기" 등. 무료 힌트·최근 7일 데일리는 광고 없이도 쓸 수 있음 |
| 배너가 버튼과 붙어 있지 않음(오클릭 유도 금지) | ✅ 화면 아래 고정, 구분선 + 조작 버튼과 20dp 간격. 보드·버튼을 가리지 않음 |
| 알림·위젯에 광고 없음 | ✅ |
| 광고 콘텐츠 등급 | 코드에서 최대 **T(Teen)**. 대상 연령이 13세 이상이라 맞는 설정이다. 내용 등급(IARC)은 설문 답으로 정해져 전체 이용가가 나오지만, 광고 등급과 대상 연령은 따로 정하는 항목이라 함께 써도 된다. 성인용(MA) 광고는 받지 않는다 |
| app-ads.txt | 개발자 웹사이트 루트에 올려야 함 (`docs/store/README.md`) |

## 5. 등급·대상 연령·권한

| 항목 | 답 |
|---|---|
| IARC 설문 | 폭력 없음, 성적 내용 없음, 도박(실제·모의) 없음, 약물·술·담배 없음(그림까지 제외), 욕설 없음, 사용자 간 소통·위치 공유·디지털 구매 없음, 광고 있음 → 예상 전체이용가 / PEGI 3 / ESRB Everyone |
| 타깃 연령 | 13세 이상. "어린이의 관심을 끌도록 만들었나" 질문에는 아니오 (노트·두뇌 퍼즐 설명, 아이 대상 문구 없음). Google 이 어린이 대상으로 판단해 가족 정책을 요구하면 광고 요청에 아동 태그와 가족용 인증 광고만 쓰도록 바꿔야 한다 |
| 권한 | 알림(매일 알림을 켤 때만 요청). 나머지는 라이브러리에서 병합됨: 인터넷·네트워크 상태·광고 ID(AD_ID)·ACCESS_ADSERVICES_*(AdMob), WAKE_LOCK·FOREGROUND_SERVICE(WorkManager, 유형 지정 없음 → Play 의 포그라운드 서비스 신고 대상 아님). 위치·연락처·저장소·카메라 없음 |
| 데이터 보안 | `data-safety.md` 와 같음 (개발자 서버 없음, 광고 SDK 수집만) |
| 라이선스 화면 | 없애면 안 된다. 퍼즐 그림(Fluent Emoji, MIT)과 퍼즐 이름(Unicode CLDR)은 라이선스 조건상 저작권·라이선스 고지를 앱과 함께 줘야 하고, AndroidX 등 Apache 2.0 라이브러리도 라이선스 사본을 함께 줘야 한다. 설정 맨 아래 한 줄이라 화면을 차지하지 않는다 |
| 글꼴 라이선스 | Gaegu·Klee One·Iansui 모두 SIL OFL 1.1, 예약 글꼴 이름(Reserved Font Name) 없음 → 글자를 추린 수정본을 앱에 넣어도 된다. 라이선스 화면에 고지함 |

## 6. iOS 로 낼 때 더 볼 것

- 4.3 메모(위 초안)를 App Review Information 에 넣는다.
- 2.3.7: 이름 30자, 부제 30자, 키워드 100자. 키워드 칸에 경쟁 앱 이름·상표(Picross 등) 금지.
- 연령 등급은 광고 내용까지 포함해 정해야 한다. 광고를 T 로 두면 App Store 연령 등급은 13+ 로 고른다 (4+ 로 내려면 광고를 G 로).
- 개인 맞춤 광고에는 App Tracking Transparency 동의창이 필요하다 (UMP 와 함께). 개인정보 라벨은 `data-safety.md` 를 기준으로 채운다.
- 앱 안 결제가 없어도 보상형 광고는 괜찮다 (보상은 현금화·양도 불가).
