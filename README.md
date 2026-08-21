# Message Alarm Bot

카카오톡 알림과 카카오톡의 로컬 데이터베이스를 이용해 동작하는 개인용 Android 챗봇입니다. 그룹 채팅방에서 `.명령어` 형식의 텍스트에 반응해 포인트/직업, 정당, 주제, 퀴즈, 마피아 게임, 미디어(볼륨·유튜브), AI 챗봇(또봇) 기능을 제공합니다.

## 로컬 설정

민감한 값은 Git에 포함되지 않는 루트 `local.properties`에서 관리합니다.

```properties
sdk.dir=/path/to/Android/sdk
GEMINI_API_KEY=your_api_key
```

Gradle은 이 값을 `BuildConfig.GEMINI_API_KEY`로 전달합니다. 키가 비어 있으면 AI 응답 기능(또봇)은 요청을 수행하지 않습니다.

> 저장소나 대화에 한 번이라도 노출된 API 키는 Google Cloud Console에서 폐기하고 새 키로 교체하세요.

## 전체 동작 흐름

```
카카오톡 알림 (NotificationListenerService)
    │  KakaoNotificationParser: 알림에서 답장 액션·발신자·방 정보 파싱
    ▼
notification.AlarmBotNotificationListenerService
    │  파싱된 답장 액션을 등록 (engine.ChatReplyActionRegistry)
    ▼
kakao.ChatLogsObserver / ChatMembersObserver
    │  카카오톡 사설 DB(KakaoTalk.db, KakaoTalk2.db)를 직접 폴링·복호화(KakaoDecrypt)해서
    │  실제 대화 내용(Message)과 멤버 목록을 만들어냄
    ▼
engine.CommandProcessor → MessageEventProcessor
    │  대화를 8개 feature 핸들러(MessageHandler)에 전달
    ▼
feature.* (common/bot/point/topic/party/media/quiz/mafia)
    │  각자 명령어를 처리하고 Command(대부분 "단순 텍스트 응답")를 채널로 발행
    ▼
engine.CommandExecutor
    │  Command를 실제로 실행. 텍스트 응답은 ChatReplyActionRegistry가 카카오톡 답장 액션으로 전송
    │  shell 실행이 필요한 경우에만 exec.ShellCommandRunner에 위임
```

## 패키지 구조

| 패키지 | 역할 |
|---|---|
| `notification` | 안드로이드 진입점. `NotificationListenerService`로 카카오톡 알림을 받고, 답장 액션을 파싱(`KakaoNotificationParser`)하고, `BotWorkScheduler`로 WorkManager 예약 작업을 건다 |
| `kakao` | 카카오톡 앱의 사설 SQLite DB(`KakaoTalk.db`, `KakaoTalk2.db`)를 기기 로컬 경로에서 직접 열어 대화·멤버 변화를 실시간 폴링하고, `KakaoDecrypt`로 메시지를 복호화한다. 텍스트 응답이 아닌 "특수 I/O" 영역 |
| `engine` | 명령 처리 엔진. `CommandProcessor`가 전체 컴포넌트를 조립하고, `MessageEventProcessor`가 대화를 feature 핸들러에 분배하며, `CommandExecutor`가 핸들러가 만든 `Command`(포인트 초기화, 주간 랭킹, 유저 갱신 등)를 실행한다. `usecase/`에는 정당·포인트 관련 비즈니스 로직(`UseCaseParty`, `UseCasePoint`)이 있다 |
| `exec` | 실제 `su` shell 프로세스를 실행하는 코드만 격리해 둔 곳(`ShellCommandRunner`). 뉴스 매크로 실행과 루트 권한 체크 두 가지뿐이며, 나머지 모든 "단순 텍스트 응답"과 명확히 구분된다 |
| `feature` | 채팅방 명령어 기능 단위. 아래 [기능 설명](#기능-설명) 참고 |
| `scheduler` | `WorkManager` 워커. 매일/매주 정산과 퀴즈 자동 시작·종료를 브로드캐스트로 트리거한다 |
| `storage` | Room 데이터베이스. `database/{member,topic,quiz,party}/{dao,model}`로 도메인별 DAO·엔티티가 나뉘어 있다 |
| `timing` | `CountdownTimer`(마피아 게임 타이머), `DateFormat`(시간 표시용 포맷 확장 함수) |
| `diagnostics` | 화면(대시보드)과 Logcat을 함께 지원하는 진단 로거(`Logger`) |
| `model` | 앱 전반에서 공유하는 값 객체 — 채팅방 키/타입(`ChatRoomKey`, `ChatRoomType`), 직업 랭크(`Rank`), 정당 관련 enum(`PartyEnums`), 기타 상수(`Const`) |
| `ui` | 서비스 상태·설정(방/관리자 키)·실시간 로그를 보여주는 대시보드. 화면은 기능 확인용으로만 쓰이며 꾸미기보다 상태를 직관적으로 드러내는 데 집중되어 있다 |

각 `feature/{이름}` 패키지는 다음 세 파일로 통일된 구조를 가진다.

```
feature/{이름}/
  {이름}Keyword.kt   명령어 트리거 문자열 (object)
  {이름}Messages.kt  사용자에게 보내는 응답 텍스트 (object)
  {이름}Content.kt   실제 로직 (MessageHandler 구현)
```

## 기능 설명

모든 명령어는 메인 그룹방(GroupRoom1)을 기준으로 하며, 별도 표기가 없으면 누구나 사용할 수 있습니다.

### common — 기본 명령어·관리자·프로필
- `.?` 전체 도움말, `.? 관리자`/`.? 정당`/`.? 유튜브`/`.? 직업`/`.? 마피아` 하위 도움말, `.미션` 마피아 미션 목록
- `.조회 @유저` 공개 프로필, `조회 @유저`(관리자만, 관리자방) 상세 프로필
- `.제재 / .경고 / .감면 @유저 [횟수] [사유]`(관리자만), `.제재내역 @유저`(관리자만, 관리자방에 표시)
- `.임명 / .해제 @유저`(슈퍼관리자만) — 부방장 임명/해제
- `.업데이트` 카카오 멤버 정보 강제 갱신, `.테스트` 뉴스 매크로 실행 테스트
- `!내용` — 메인방↔서브방(GroupRoom2) 사이에 메시지를 중계

### bot — AI 챗봇 "또봇"
- `또봇 질문...` — Gemini(`GEMINI_API_KEY`)에게 질문. 최근 대화 히스토리를 함께 전달
- `또봇 요약 ...` — 지금까지의 대화를 요약
- 둘 다 유저 포인트를 소모하며, 포인트가 부족하면 요청을 보내지 않고 안내 메시지만 응답

### point — 좋아요/싫어요 포인트, 랭킹
- `.랭킹` / `.랭킹 주간` — 좋아요·싫어요 TOP 10 (전체/주간)
- `.좋아 @유저 [n]` / `.싫어 @유저 [n]` — 지정 포인트만큼 좋아요·싫어요 부여 (기본 10, 최대 10000). 누적 포인트에 따라 `model.Rank` 직업이 자동 승급
- 매일 오전 6시(`scheduler.MemberPointResetWorker`)에 유저별 증정 포인트가 초기화됨

### topic — 주제 등록/추천/답글
- `.주제 내용` — 새 주제 등록
- `.추천` / `.추천 n` — 랜덤 추천 또는 특정 번호 주제 확인 (답글 포함)
- `.목록 n` — 주제 목록 페이지 조회
- `.삭제 n` / `.삭제 n-m` — 주제 삭제 또는 n번 주제의 m번째 답글 삭제 (직업 티어 4 이상)
- 추천된 주제 메시지에 카카오톡 "답장"을 하면 해당 주제에 답글로 등록됨

### party — 정당 시스템
- `.창당 이름` / `.해산`(당대표만) — 정당 생성/해산
- `.당조회 이름` / `.당랭킹` — 정당 정보/인원수 랭킹 조회
- `.당명` / `.당소개`(당대표만) — 정당명·소개글 변경
- `.당규추가` / `.당규삭제 n` / `.당규 이름`(당대표만 추가·삭제) — 당규 관리
- `.신청 이름` / `.취소` / `.승인 @유저` / `.거절 @유저`(승인·거절은 당대표만) — 가입 신청 처리
- `.위임 @유저`(당대표만) / `.탈당` / `.제명 @유저`(당대표만) / `.신청목록 이름`

### media — 미디어 볼륨·유튜브 재생목록
- `.볼륨` 현재 볼륨 표시, `.볼륨증가`/`.볼륨감소`(별칭 `.볼륨+`/`.볼륨-`) — 미디어 스트림 볼륨을 최대치 기준 5%씩 조절
- `.유튜브 링크` — 재생목록에 등록 후 YouTube 앱/브라우저로 재생 (YouTube API 키 없이 동작하도록 영상 제목 대신 링크·등록자만 표시)
- `.유튜브목록` / `.유튜브재생 n` / `.유튜브삭제 n`

### quiz — 퀴즈
- 그룹방에서 진행 중인 퀴즈의 정답을 맞히면 포인트 1 지급
- 5·25·45분에 자동 출제, 15·35·55분에 자동 마감(`scheduler.QuizStartWorker`/`QuizEndWorker`)
- 운영자방 전용: `.퀴즈추가 질문:정답`, `.퀴즈 n`(조회), `.퀴즈삭제 n`, `.퀴즈중지`/`.퀴즈재개`

### mafia — 마피아 게임
- `.마피아`(확장룰) / `.마퍄`(간단룰, 의도된 별칭) — 게임 시작, `참여`로 참가, 호스트가 `.참여종료`로 마감
- 인원 확인 → 직업 랜덤 배정(시민/경찰/의사/보디가드/마피아 + 확장룰의 정치인·국정원·군인·영매·바보·마술사) → 낮(대화·투표)·밤(암살·조사) 반복
- `.마피아시간` 남은 시간 확인, `.마피아종료`(호스트만) 게임 종료
- 상태 전이와 인원 배합 로직은 `MafiaGameState`/`MafiaPlayer`에, 진행 텍스트는 `MafiaMessages`에 있음

## 시스템 앱 배포

일반 APK 설치만으로는 시스템 앱이 되지 않습니다. 플랫폼 서명과 `/system/priv-app` 또는 `/product/priv-app` 배치 절차 문서는 아직 이 저장소에 없습니다 (별도 정리 필요).

## 검증

```shell
./gradlew testDebugUnitTest assembleDebug lintDebug
```
