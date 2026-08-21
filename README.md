# Message Alarm Bot

카카오톡 알림과 로컬 데이터베이스를 이용해 동작하는 Android 챗봇입니다.

## 로컬 설정

민감한 값은 Git에 포함되지 않는 루트 `local.properties`에서 관리합니다.

```properties
sdk.dir=/path/to/Android/sdk
GEMINI_API_KEY=your_api_key
```

Gradle은 이 값을 `BuildConfig.GEMINI_API_KEY`로 전달합니다. 키가 비어 있으면 AI 응답 기능은 요청을 수행하지 않습니다.

> 저장소나 대화에 한 번이라도 노출된 API 키는 Google Cloud Console에서 폐기하고 새 키로 교체하세요.

## 구조

- `notification`: 알림 수신 진입점 (NotificationListenerService, 알림 파싱, WorkManager 예약)
- `kakao`: 카카오톡 사설 DB 직접 관찰 + 복호화
- `engine`: 명령 처리 엔진 (CommandProcessor/CommandExecutor, 메시지 라우팅, usecase)
- `exec`: 실제 shell(su) 프로세스를 실행하는 코드만 모아둔 곳 — 단순 텍스트 응답과 명확히 분리
- `feature`: 채팅방 명령어 기능 단위 (common/bot/point/topic/party/media/quiz/mafia)
- `scheduler`: WorkManager 워커 (매일/매주 정산, 퀴즈 시작·종료 브로드캐스트)
- `storage`: Room 데이터베이스
- `timing`: 카운트다운 타이머, 날짜 포맷
- `diagnostics`: 화면과 Logcat을 함께 지원하는 진단 로거
- `model`: 앱 전반에서 공유하는 값 객체
- `ui`: 서비스 상태·설정·실시간 로그 대시보드

## 시스템 앱 배포

일반 APK 설치만으로는 시스템 앱이 되지 않습니다. 플랫폼 서명과 `/system/priv-app` 또는 `/product/priv-app` 배치 절차 문서는 아직 이 저장소에 없습니다 (별도 정리 필요).

## 유튜브 재생목록 명령

메인 카카오톡 방에서 다음 명령을 사용할 수 있습니다. 등록된 링크는 앱의 로컬 설정에 저장됩니다.

```text
.유튜브 https://youtu.be/영상ID   링크 등록 후 YouTube 앱/브라우저로 재생
.유튜브목록                    등록된 링크 목록 표시
.유튜브재생 1                  목록의 1번 링크 재생
.유튜브삭제 1                  목록의 1번 링크 삭제
```

현재는 YouTube API 키 없이 동작하도록 영상 제목 대신 링크와 등록자만 표시합니다. 재생은 Android의 YouTube 앱 또는 기본 브라우저에 위임됩니다.

## 미디어 볼륨 명령

메인 카카오톡 방에서 미디어 스트림 볼륨을 최대치 기준 5%씩 조절합니다.

```text
.볼륨       현재 미디어 볼륨 표시
.볼륨증가   5% 증가
.볼륨감소   5% 감소
.볼륨+      증가 별칭
.볼륨-      감소 별칭
```

## 검증

```shell
./gradlew testDebugUnitTest assembleDebug lintDebug
```
