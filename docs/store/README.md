# 출시 준비 자료

| 파일 | 할 일 |
|---|---|
| `app-ads.txt` | 개발자 웹사이트 **루트**에 그대로 올린다 (`https://<도메인>/app-ads.txt`). Play Console 스토어 등록정보의 웹사이트와 같은 도메인이어야 하고, AdMob → 앱 → app-ads.txt 에서 확인 상태를 본다. 미디에이션을 붙이면 각 네트워크가 주는 줄을 여기에 더한다 |
| `privacy-policy.txt` | 개인정보처리방침 (영문). 웹에 게시하고 URL 을 Play Console(앱 콘텐츠 → 개인정보처리방침)에 넣는다. 앱 동작(광고 형식·백업·권한)을 바꾸면 함께 고칠 것 |
| `data-safety.md` | Play Console "데이터 보안" 양식 답변 가이드 |
| `guideline-checklist.md` | 스팸(Apple 4.3)·메타데이터·광고·등급 정책 점검표와 iOS 심사 메모 초안. 제출 직전에 다시 확인 |
| `listing.md` | 스토어 등록정보 4개 언어 (앱 이름·짧은 설명·자세한 설명·카테고리·태그·검색 유입 메모) |
| `../../app/src/main/ic_launcher-playstore.png` | 스토어 아이콘 512×512 (32비트 PNG) |
| `../screenshots/` | 스토어 스크린샷으로 쓸 수 있는 화면들 (`./gradlew test` 로 다시 만든다) |

앱 이름·연락처·도메인처럼 아직 정하지 않은 값은 `[ ]` 로 비워 두었다.
