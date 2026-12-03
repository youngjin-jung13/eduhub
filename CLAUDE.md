# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## 프로젝트

EduHub: 임직원이 사내 교육과정을 조회·신청하고, 정원이 차면 대기자로 등록되는 시스템. `docs/requirements.md`에 기능 요구사항(FR-01~09), 비기능 요구사항(NFR-01~08), 결정 사항(D-xx)과 기능별 구현 주차가 정리되어 있다.

현재 상태 (2026-11-13):
- 백엔드: FR-01(과정 목록·검색 `GET /api/v1/courses`)과 FR-02(과정 상세·회차 `GET /api/v1/courses/{courseId}`)가 구현되어 있다. FR-03 이후(관리자 쓰기, 신청)와 인증은 아직 없다.
- 프론트엔드: `frontend/`에 Vite 단일 앱(과정 목록 화면 `CoursePage.tsx`, 손으로 쓴 `api.ts`)만 있다. 목표 구조(React 18 + TS, Module Federation: shell / course-mfe / enrollment-mfe, npm workspaces, MUI, Axios, OpenAPI 생성 클라이언트)로는 아직 전환하지 않았다.
- 설계 문서: `docs/design/FR-xx.md` (`/fr-start FR-xx`로 작성). 구현은 승인된 설계 문서를 기준으로 하고, 미결 사항은 임의로 정하지 않는다.

## 팀 규칙

- 요구사항은 `docs/requirements.md`를 기준으로 한다 (결정 사항 D-xx 포함). 작업 범위는 문서의 주차를 따른다.
- 백엔드 빌드·테스트: `cd backend && ./gradlew test`
- 계층 규칙: Controller → Service → Repository. Controller에서 Repository를 직접 호출하지 않는다.
- 엔티티를 API 응답으로 그대로 반환하지 않는다 (DTO 사용).
- 비밀 정보는 코드와 설정 파일에 쓰지 않는다. 환경 변수와 `.env`(커밋 금지)만 사용한다. 필요한 변수 이름은 루트 `.env.example`에 값 없이 추가한다.

## 명령어 (모두 `backend/`에서 실행)

```bash
./gradlew test --tests 'com.example.eduhub.common.api.HealthControllerTest'   # 클래스 하나
./gradlew test --tests '*HealthControllerTest.health_returnsUp'               # 메서드 하나
./gradlew spotlessApply      # 포맷 정리 (google-java-format)
./gradlew spotlessCheck      # 포맷 검사 (check/build에 포함, test에는 미포함)
./gradlew bootRun            # dev 프로필로 실행 — DB_* 환경 변수와 로컬 PostgreSQL 필요
SPRING_PROFILES_ACTIVE=local ./gradlew bootRun   # DB 설치 없이 H2 메모리 DB + 예시 데이터로 실행
```

- 커버리지 리포트: `build/reports/jacoco/test/html/index.html`. 70% 기준(NFR-05)은 3주차에 건다.
- API 문서: 실행 후 `/v3/api-docs`, `/swagger-ui.html`.
- Spring은 `.env`를 자동으로 읽지 않는다. 셸에서 export하거나 IDE 실행 설정에서 불러온다.

## 로컬 환경 주의

- JDK 21이 필요하다. 시스템 `JAVA_HOME`이 다른 버전이면 `backend/gradle.properties`(gitignore됨, PC마다 각자 작성)에 `org.gradle.java.home=<JDK 21 경로>`를 지정한다.
- Windows에서 TEMP가 8.3 짧은 경로(`~1` 포함)이면 JDK 16+의 AF_UNIX 소켓 생성이 실패한다(`Unable to establish loopback connection`). 해당 JDK의 `conf/net.properties`에 `jdk.net.unixdomain.tmpdir=<긴 이름 경로>`를 지정한다. `org.gradle.jvmargs`의 `-D`는 데몬 시작 후에 전달되므로 효과가 없다.
- 첫 빌드는 의존성 다운로드 때문에 매우 오래 걸릴 수 있다 (25분 이상 걸린 사례 있음). Gradle 명령은 백그라운드로 돌리고 중복 실행하지 않는다.
- test·local 프로필은 Docker 없이 돌도록 H2(PostgreSQL 모드)를 쓴다.

## 아키텍처

- **도메인 우선 패키지** (`com.example.eduhub`): `course`(과정·회차, FR-01~03), `enrollment`(신청·대기·취소·승급·수료, FR-04~09), `common`(공통: health, OpenAPI 설정, 오류 처리, `Clock`). 각 도메인 안은 `api`(Controller, DTO) / `service` / `repository` / `domain`(엔티티)으로 나누고, 팀 규칙의 계층 순서를 따른다 (NFR-07).
- **도메인 간 의존은 `enrollment → course` 한쪽뿐**이다. enrollment는 course의 Service를 통해서만 접근하고 course의 Repository를 직접 쓰지 않는다. course가 enrollment 데이터(예: 회차 확정 인원)를 필요로 하면 course가 인터페이스(포트)를 정의하고 enrollment가 구현한다 (`course.service.SessionSeatCounter`). 규칙은 각 도메인의 `package-info.java`에 적혀 있고 `ArchitectureTest`(ArchUnit)가 검사한다.
- **스키마는 Flyway가 관리한다** (`src/main/resources/db/migration`). JPA는 `ddl-auto: validate`라서 엔티티를 추가할 때 마이그레이션도 함께 추가해야 컨텍스트가 뜬다.
  - 스키마 마이그레이션은 정수 버전 `V<n>__설명.sql`만 쓴다. 여러 기능이 병렬로 진행되면 번호는 머지 시점에 정한다.
  - 기존 테이블에 NOT NULL 컬럼을 추가할 때는 `DEFAULT` 또는 백필을 넣는다 (시드 행이 있는 test·local에서만 실패하는 것을 막기 위해).
  - 예시 데이터는 `db/seed`에 두고 local·test 프로필에서만 적용한다. 새 시드는 반복 마이그레이션 `R__seed_<이름>.sql`로 만들고, ID를 직접 넣지 않고 조회로 참조하며(`(select id from course where title = '...')`), 날짜는 시간이 지나도 의미가 바뀌지 않게 먼 과거(2020)·먼 미래(2099)로 쓴다. 영구 DB(dev·운영)에서는 `db/seed`를 켜지 않는다.
  - 자동 테스트는 `db/seed`의 데이터(과정 17건 등)를 기준으로 개수를 검사한다. 화면 데모·캡처용으로만 필요한 데이터는 `db/seed`가 아니라 `db/seed-local`(`local` 프로필 전용, `R__seed_local_*.sql`)에 넣는다. 같은 키가 있으면 건너뛰도록(`where not exists`) 작성한다. `db/seed`를 바꾸면 테스트의 기대 건수도 함께 고친다.
- **프로필**: `application.yml`(공통, 기본 프로필 dev) / `application-dev.yml`(PostgreSQL, 접속 정보는 전부 환경 변수) / `application-local.yml`(H2 + 예시 데이터 + 데모 전용 `db/seed-local`, DB 없이 데모 실행) / `application-test.yml`(H2 + 예시 데이터). 테스트 클래스는 `@ActiveProfiles("test")`를 붙인다.
- **공통 설정의 의도**
  - `open-in-view: false`: N+1 문제를 개발 중에 드러내기 위해 (NFR-02).
  - `hibernate.timezone.default_storage: NORMALIZE_UTC`: `timestamptz`를 H2·PostgreSQL 모두 UTC로 읽게 맞춘다. H2 테스트에서도 시간대 변환 누락이 드러나게 하기 위해서다.
  - `hibernate.jdbc.time_zone: Asia/Seoul`: 시간대 없는 타임스탬프 변환에만 영향을 준다. **화면 표시(`+09:00`)와 D-01 계산의 기준이 아니다.** 일시는 응답 DTO에서 Asia/Seoul로 명시 변환하고(`CourseSessionResponse.from`), "지금"은 주입한 `Clock`(`ClockConfig`, Asia/Seoul)으로 구한다. 날짜 계산은 `atZoneSameInstant(clock.getZone())` 뒤에 한다.
- **오류 응답**: `common.api.GlobalExceptionHandler`가 모든 오류를 `ProblemDetail`(RFC 9457) + `code` 속성으로 돌려준다. 업무 오류는 `BusinessException(ErrorCode)`로 던지고, 새 코드는 `common.error.ErrorCode`에 추가한다. 500 응답에는 예외 메시지를 넣지 않는다. 인증·낙관적 락·유일 제약·락 타임아웃 예외의 변환은 FR-03/FR-04에서 추가해야 한다 (클래스 Javadoc의 TODO).
- **API 계약 (NFR-04)**: 모든 API는 OpenAPI 문서에 나와야 한다. `OpenApiDocsTest`처럼 새 엔드포인트도 `/v3/api-docs`에 노출되는지 테스트한다. 프론트 클라이언트는 이 스펙에서 생성할 예정이다.

## 테스트에서 주의할 점

- H2는 락과 동시성 동작이 PostgreSQL과 다르다. NFR-01 동시성 테스트(100명이 마지막 1자리에 동시 신청)와 D-02(대기는 정원의 50%까지) 검증은 실제 PostgreSQL에서 해야 한다. 3주차 전에 테스트 DB 전략을 다시 정한다. 지금까지의 테스트는 H2로만 돌았고, FR-02의 시간대 처리·스키마 검증도 PostgreSQL에서 한 번 확인해야 한다.
- test 프로필의 DB URL은 `jdbc:h2:mem:eduhub-${random.uuid}`라서 Spring 테스트 컨텍스트마다 별도 메모리 DB를 쓴다. 같은 컨텍스트를 공유하는 테스트끼리는 DB도 공유하므로, 데이터를 쓰는 테스트는 `@Transactional`로 롤백하거나 자기 전용 데이터를 만들어 쓰고 시드 데이터를 바꾸지 않는다.
- `@DataJpaTest`에는 `@AutoConfigureTestDatabase(replace = NONE)`를 붙인다. 없으면 PostgreSQL 모드가 아닌 일반 H2로 바뀐다.
- 쿼리 수(N+1) 검사는 `CourseDetailQueryCountTest`처럼 해당 테스트에서만 `hibernate.generate_statistics`를 켠다.
