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

2026-12-23 | 로그인 마무리, /me·로그아웃, 기술 블로그 시작
한 것
회원 기능 정리: 회원가입(BCrypt) → 로그인(세션) → /me → 로그아웃
MemberResponse (응답 DTO) 추가: Member를 그대로 내보내지 않음
LoginRequiredException 추가: "로그인 안 한 상태"를 "로그인 실패"와 구분
MemberService.findMe(memberId) 추가, login을 @Transactional(readOnly = true)로 변경
MemberController에 GET /api/members/me, POST /api/members/logout 추가
velog 첫 글: "중복 확인을 했는데도 회원가입에서 500이 났다" (시리즈: clause-check 개발기)
남은 것 (다음 시작점)
[ ] GlobalExceptionHandler에 LoginRequiredException → 401 추가
[ ] 테스트: 로그인 후 /me 200, 로그인 없이 /me 401, 로그아웃 후 /me 401
[ ] 그다음: 인가 (내 기록만 보기)
[ ] EC2 안 쓸 때 중지
막혔던 것과 원인
증상	원인	해결
if (memberId = null) 컴파일 에러	=는 대입, ==가 비교. if 안에는 boolean이 와야 함	==로 수정
짧은 비밀번호 400 테스트 실패	JSON에 name이 빠져서 에러가 두 개 남	틀린 값은 하나만 두고 나머지는 정상 값
velog "제목을 입력해주세요"	제목 칸이 본문과 따로 있음. 본문 # 제목은 제목으로 안 침	위쪽 제목 칸에 입력, 본문 # 줄 삭제
배운 것
회원가입
비밀번호는 해시만 저장. 해시는 되돌릴 수 없음. DB가 털려도 원문은 안 나감
BCrypt는 salt를 섞어서 같은 비밀번호도 매번 다른 해시. 그래서 비교는 encode() 후 비교가 아니라 matches(원문, 해시)
spring-security-crypto만 넣은 이유: 전체 security 스타터는 모든 API에 로그인을 자동으로 걸어 버림. 지금 필요한 건 암호화뿐
PasswordEncoder 인터페이스로 받기: 알고리즘을 바꿔도 서비스 코드는 그대로
Flyway에 NOT NULL 컬럼 추가: 기존 행 때문에 실패하므로 DEFAULT ''로 채운 뒤 바로 DROP DEFAULT
비밀번호 최대 64자: BCrypt는 72바이트까지만 읽고, 아주 긴 입력은 계산 시간도 늘림
중복 가입 2단 방어: existsByEmail로 평소 걸러내고, 동시 요청은 DB 유니크 제약 예외를 409로 변환
로그인과 세션
HTTP는 요청끼리 서로 모름. 그래서 서버가 세션 보관함에 memberId를 넣고, 브라우저는 JSESSIONID 쿠키(번호표)를 들고 다님
실패 메시지는 하나로. 이메일 없음/비밀번호 틀림을 구분하면 가입 여부가 드러남 (계정 열거)
세션에는 id만. 객체를 넣으면 메모리를 더 쓰고, 회원 정보가 바뀌어도 세션 속 정보는 옛날 그대로
세션 키는 SessionConst 상수로. 문자열 오타를 컴파일 에러로 바꿈
로그인 요청에는 길이 검사를 안 둠. 규칙을 알려 주면 공격자에게 힌트
/me와 로그아웃
응답 DTO 분리: Member를 반환하면 passwordHash까지 JSON으로 나감
findMe가 매번 DB 조회: 이름이 바뀌어도 최신 값. 세션엔 번호가 있는데 회원이 없으면(탈퇴) 401
session.invalidate(): 세션을 통째로 폐기. 같은 쿠키로 와도 빈 세션
예외를 의미별로 나눔: InvalidLoginException(시도했는데 틀림) vs LoginRequiredException(로그인 안 함). 둘 다 401이지만 로그와 프론트 처리에서 구분 가능
HTTP 코드는 GlobalExceptionHandler 한 곳에서. 서비스는 HTTP를 몰라도 됨
심화: 파라미터로 HttpSession을 받으면 로그인 안 한 요청에도 빈 세션이 생김 → @SessionAttribute(required = false)로 바꿀 수 있음
그 밖에
RuntimeException 상속 이유: throws를 줄줄이 안 붙여도 되고 @Transactional이 자동 롤백
Optional: "없을 수 있음"을 타입으로 강제. orElseThrow로 처리를 빠뜨릴 수 없음
readOnly = true: 변경 감지를 건너뛰어 가볍고 실수로 바꾼 값이 저장되지 않음
400 테스트는 틀린 값 하나만: 여러 개가 틀리면 어떤 검증이 동작했는지 알 수 없음
블로그
서론 2~4줄 + 본론(문제 → 원인 → 해결 → 확인) + 배운 것 + 남은 고민
인사말·일반론은 빼고 틀렸던 것과 그때 반응을 솔직하게
직접 겪은 것과 찾아본 것을 구분해서 쓰기
면접용 한 줄

비밀번호는 BCrypt로 해시해 저장했고 salt 때문에 비교는 matches()로 합니다. 로그인 실패 메시지는 계정 열거를 막으려고 하나로 통일했고, 세션에는 회원 id만 넣어 매번 DB에서 최신 정보를 읽습니다. 응답에 비밀번호 해시가 나가지 않도록 응답 DTO를 따로 뒀고, 중복 가입은 사전 조회와 DB 유니크 제약 두 단계로 막아 동시 요청도 409로 응답하게 했습니다.