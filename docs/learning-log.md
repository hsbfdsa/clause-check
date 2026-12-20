# 2026-12-19 | clause-check 초기 세팅

## 한 것
- 새 저장소 clause-check 생성 (Spring Boot 4.2.1, Java 21, PostgreSQL 16 on Docker, Flyway, Actuator)
- `/actuator/health` UP 확인, DB 컨테이너를 끄면 DOWN으로 바뀌는 것 확인
- Flyway로 member 테이블 생성 (`V1__create_member.sql`)
- Member 엔티티, MemberRepository, MemberService, DuplicateEmailException 다시 작성
- `spring.jpa.open-in-view=false` 설정

## 막혔던 것과 원인
| 증상 | 원인 | 해결 |
|---|---|---|
| `git push` 403 | 기존 토큰에 새 저장소 권한이 없음 | 토큰 권한 수정 / 다시 로그인 |
| `port is already allocated` | 기존 프로젝트 DB 컨테이너가 5432 사용 중 | 기존 컨테이너 stop |
| `/actuator/health` 404 | build.gradle 수정 후 Gradle 새로 고침·재시작 안 함 | Load Gradle Changes 후 재시작 |
| Flyway가 테이블을 안 만듦 | 파일명이 `V1_` (밑줄 1개) | `V1__`로 변경. 틀리면 에러 없이 무시됨 |
| `role "..." does not exist` | psql 명령의 예시 자리를 그대로 입력 | 컨테이너 환경 변수 `$POSTGRES_USER` 사용 |

## 배운 것
- **포트** `"맥:컨테이너"`: 맥의 포트로 들어오면 컨테이너 포트로 연결
- **볼륨**: 컨테이너를 지워도 남는 데이터 보관함. `down -v`는 볼륨까지 삭제
- **Docker Compose는 `.env`를 자동으로 읽고, Spring은 안 읽음** → `spring.config.import` 필요
- **Flyway**: DB 구조의 버전 관리. 실행한 파일은 체크섬이 기록되므로 수정하지 말고 V2로 추가
- **`ddl-auto=validate`**: 엔티티와 테이블이 다르면 서버 시작 단계에서 바로 실패 (fail fast)
- **Actuator health**: 직접 만든 `/health`와 달리 DB 연결 상태까지 확인. 노출은 `health`만
- **기본 생성자 `protected`**: JPA는 쓰고, 내 코드는 빈 객체를 못 만들게
- **setter 없음**: 아무 데서나 값이 바뀌는 것 방지. 바꿔야 하면 의도가 드러나는 메서드로
- **인터페이스와 레포지토리**: 메서드 이름 규칙(`existsByEmail`)만 적으면 Spring Data JPA가 구현체를 만들어 줌
- **DI**: Spring 컨테이너가 빈을 만들고 생성자에 필요한 빈을 넣어 줌
- **`@Transactional`**: Spring 쪽(`org.springframework.transaction.annotation`)으로 통일
- **`open-in-view=false`**: 요청이 끝날 때까지 DB 연결을 잡고 있지 않게

## 동시 요청 문제 (다음에 해결)
```
요청 A: existsByEmail → false
요청 B: existsByEmail → false
요청 A: save → 성공
요청 B: save → DB UNIQUE가 거절 → DataIntegrityViolationException → 500
```
- 데이터는 DB 제약 덕분에 안전하지만, 응답이 409가 아니라 500
- `exists` 검사는 빠른 1차 필터, 진짜 보장은 DB 제약

## 다음에 할 것
- [ ] 동시 요청 시 `DataIntegrityViolationException`을 409로 변환, 재현 테스트
- [ ] ApiError, GlobalExceptionHandler, MemberController, 입력 검증
- [ ] 단위 테스트 3개: 가입 성공 / 중복 409 / 잘못된 입력 400
