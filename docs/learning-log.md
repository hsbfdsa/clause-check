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


# 2026-12-20 | 회원 가입 API, 예외 처리, 동시성 테스트

## 한 것
- `common/ApiError` (record), `common/GlobalExceptionHandler` (409, 400)
- `member/MemberJoinRequest` (record + 검증), `member/MemberController` (`POST /api/members`)
- 동시 가입 시 `DataIntegrityViolationException` → `DuplicateEmailException` → 409
- Testcontainers로 테스트용 PostgreSQL 설정
- `MemberApiTest`: 201 / 409 / 400
- `MemberConcurrencyTest`: 같은 이메일 10명 동시 가입 → 성공 1, 중복 9, 그 밖 0

## 막혔던 것과 원인
| 증상 | 원인 | 해결 |
|---|---|---|
| record 필드에 빨간 줄 | 필드를 `{ }` 안에 씀 | record 필드는 괄호 `( )` 안에, 쉼표로 구분 |
| 이메일 검사가 안 됨 | `@Valid`를 요청 상자에 붙임 | 규칙(`@Email`)은 상자에, 실행 스위치(`@Valid`)는 컨트롤러에 |
| `memberService might not have been initialized` | 컨트롤러 생성자 없음 | `final` 필드는 생성자에서 반드시 값 넣기 |
| 400 응답 모양이 다름 | `MethodArgumentNotValidException`을 안 잡음 | 핸들러에 메서드 추가 |
| 테스트 컴파일 에러 | `.andExpect(status().isCreated();` 괄호 부족 | 바깥 `andExpect(`도 닫기 |
| `class, interface, enum, or record expected` | try-catch 지우다 `}`가 하나 남음 | 중괄호는 항상 짝으로 지우기 |

## 배운 것
- **class / record / interface:** 설계도 / 고정된 값 상자 / 약속서. 엔티티는 class, 요청·응답은 record
- **`@Valid` 검사는 컨트롤러 입구에서 실패** → 서비스와 DB까지 가지 않음
- **엔티티를 응답으로 그대로 내보내지 않기:** 필요한 값만 (지금은 id)
- **`MediaType.APPLICATION_JSON`:** 본문 형식을 알려 줌. 빠지면 415
- **Testcontainers + `@ServiceConnection`:** 테스트마다 깨끗한 PostgreSQL, Flyway가 빈 DB에 V1 적용
- **`@BeforeEach` + `deleteAll()`:** 테스트끼리 데이터가 섞이지 않게. 테스트 순서는 보장되지 않음
- **일부러 테스트를 틀리게 바꿔서 실패하는지 확인하기:** 항상 통과하는 테스트는 아무것도 안 지킴
- **경쟁 상태(race condition):** "읽고 → 판단하고 → 쓰는" 사이에 다른 스레드가 끼어드는 문제. `existsByEmail → save`, `int++` 둘 다 같은 구조
- **`AtomicInteger`:** 읽기·더하기·저장을 끼어들 수 없게 한 번에
- **`ExecutorService` / `CountDownLatch`:** 스레드 풀, 동시 출발 신호와 완료 대기
- **트랜잭션:** 전부 하거나 전부 안 하거나. 커밋 전 변경은 다른 트랜잭션에 안 보임. 스레드 하나에 묶임
- **동시성 테스트에 `@Transactional`을 붙이지 않는 이유:** 다른 스레드와 트랜잭션이 공유되지 않아 결과가 꼬이고, 다른 스레드가 커밋한 데이터는 롤백되지 않음

## 동시성 실험 결과
| | try-catch 없음 | try-catch 있음 |
|---|---|---|
| `existsByEmail`에 걸린 요청 | 0명 (10명 모두 통과) | 상황에 따라 다름 |
| DB에 저장된 회원 | 1명 (UNIQUE가 막음) | 1명 |
| 사용자 응답 | 9명이 500 | 9명 모두 409 |
| 테스트 | 실패 (`duplicate` expected 9, was 0) | 통과 |

→ 동시에 오면 애플리케이션의 중복 검사는 한 명도 못 막았다. 데이터는 DB 제약이 지키고, 응답은 그 예외를 변환해서 맞춘다.

## 면접용 한 줄
> 중복 가입 검사를 애플리케이션에서 먼저 하고, 동시 요청은 DB 유니크 제약으로 막은 뒤 그 예외를 409로 변환했습니다. 10개 스레드로 동시에 가입하는 테스트를 만들어, 변환이 없으면 9건이 500으로 실패하고 변환 후에는 모두 409로 처리되는 것을 확인했습니다.

## 다음에 할 것
- [ ] AWS 예산 알림 설정
- [ ] EC2에 배포해서 외부에서 `/actuator/health` 확인
- [ ] 불리해 보이는 약관 조항 10개 모으기
