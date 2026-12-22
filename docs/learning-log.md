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

# 2026-12-22 | compose에 앱 추가, EC2 첫 배포

## 한 것
- `compose.yaml`에 `app` 서비스 추가 (Dockerfile로 빌드, `depends_on: service_healthy`)
- DB에 `healthcheck` 추가, DB 포트(`5432:5432`) 외부 공개 제거
- 앱의 DB 주소를 환경 변수 `SPRING_DATASOURCE_URL=jdbc:postgresql://db:5432/...`로 덮어씀
- 로컬에서 `docker compose up -d --build` → `/actuator/health` UP
- EC2 (Ubuntu 24.04, t3.small, 시드니) 생성, SSH 접속, Docker 설치, 스왑 2GB
- 서버에서 clone → `.env` 작성 (`chmod 600`) → `docker compose up -d --build`
- 외부 브라우저에서 `http://<퍼블릭IP>:8080/actuator/health` UP 확인

## 막혔던 것과 원인
| 증상 | 원인 | 해결 |
|---|---|---|
| `Bind for 0.0.0.0:8080 failed: port is already allocated` | 다른 프로젝트(틸다 과제) 컨테이너가 8080을 잡고 있음 | `docker ps`, `lsof -i :8080`으로 찾아서 `docker rm -f` |
| 앱이 `8080/tcp`로만 보이고 밖에서 접속 안 됨 | 포트 충돌로 호스트 포트 연결이 안 됨 | 위와 같음 |
| `zsh: parse error near '\n'` | 예시의 `<퍼블릭IP>`를 꺾쇠까지 입력 | 꺾쇠 빼고 IP만 |
| 서울 리전 사용 불가 | 무료 플랜 계정이 시드니 리전에 묶여 있음 | 시드니에 배포. 실서비스라면 서울 |
| `ssh ... port 22: Operation timed out` | 보안 그룹 SSH 규칙 소스가 IPv6(`::/0`)라 IPv4 접속이 막힘 | 규칙 삭제 후 IPv4 "내 IP"로 새로 추가 |

## 배운 것
- **컨테이너 안의 `localhost`는 그 컨테이너 자신.** 다른 컨테이너는 compose 서비스 이름(`db`)으로 찾는다. compose가 내부 네트워크와 이름 해석을 만들어 줌
- **`ports: "호스트:컨테이너"`는 내 맥(서버) ↔ 컨테이너 문.** 컨테이너끼리 통신할 때는 필요 없음
- **밖에서 들어올 필요가 없는 포트는 열지 않는다.** DB 포트를 열어 두면 보안 그룹 실수 하나로 인터넷에 노출됨. 확인할 때는 `docker compose exec db psql ...`
- **`healthcheck` + `depends_on: condition: service_healthy`:** DB가 "켜짐"이 아니라 "접속 가능"이 된 뒤에 앱을 띄움. 안 그러면 Flyway가 먼저 접속하다 실패
- **같은 호스트 포트는 한 번에 한 프로그램만.** 누가 쓰는지: `docker ps`, `lsof -i :포트`
- **SSH:** 내 터미널에서 원격 서버에 접속하는 암호화된 연결 (22번 포트)
- **키 페어(.pem):** 비밀번호 대신 쓰는 서버 열쇠. 개인 키는 나만 가짐, 다시 받을 수 없음, `chmod 400`, 절대 공유 금지
- **호스트 키 확인(`yes/no`):** 처음 보는 서버의 신분증을 저장할지 묻는 것. 나중에 바뀌었다는 경고는 서버 교체나 중간자 공격 신호
- **`timeout` vs `refused`:** timeout은 요청이 중간(보안 그룹, 방화벽)에서 막힘, refused는 서버까지 갔는데 그 포트에 받는 프로그램이 없음
- **IPv4 / IPv6:** 점 4개(`112.156.129.113`) / 콜론(`::/0`). 규칙도 접속하는 주소 종류에 맞춰야 함
- **포트 80 / 443 / 8080:** http 기본 / https 기본 / Spring 기본(오늘은 확인용, 나중에 Nginx가 80·443으로 받아서 넘김)
- **Docker vs Compose:** Docker는 컨테이너 하나를 돌리는 엔진, Compose는 여러 컨테이너를 `compose.yaml` 한 파일로 같이 관리하는 플러그인. 버전도 따로
- **이미지 vs 컨테이너:** 붕어빵 틀(읽기 전용 실행 패키지) vs 실제 붕어빵(실행 중인 것)
- **스왑:** 메모리가 부족할 때 디스크 일부를 보조 메모리로. 2GB 서버에서 Gradle 빌드할 때 멈춤 방지
- **`.env`는 Git에 없으니 서버에서 직접 만든다.** 서버 비밀번호는 로컬과 다르게, `chmod 600`
- **AWS 리전은 콘솔이 마지막에 쓴 곳을 기억함.** 뭔가 만들기 전에 오른쪽 위 리전부터 확인

## 면접용 한 줄
> 앱과 DB를 Docker Compose로 묶어 EC2에 배포했습니다. DB 포트는 외부에 열지 않고 컨테이너 내부 네트워크로만 연결했고, healthcheck로 DB가 준비된 뒤에 앱이 뜨게 했습니다. 배포 중 SSH가 timeout 나는 문제는 보안 그룹 규칙이 IPv6로 만들어져 IPv4 접속이 막힌 것이 원인이었고, timeout은 인증이 아니라 네트워크 단계 문제라는 점에서 원인을 좁혔습니다.

## 다음에 할 것
- [ ] 인스턴스 중지 (안 쓸 때)
- [ ] 2주차: 로그인 (세션), 내 기록만 보기 (인가)
- [ ] 불리해 보이는 약관 조항 10개 모으기
- [ ] 매일 코딩 테스트 1문제