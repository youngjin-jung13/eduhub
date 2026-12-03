---
name: eduhub-api
description: EduHub 백엔드에 REST API를 추가하거나 바꿀 때 쓰는 팀 절차. 새 엔드포인트 추가, 기존 API의 요청·응답·상태 코드 변경, 새 기능(FR)의 백엔드 구현, 테이블·엔티티·DTO 추가처럼 backend/의 Controller·Service·Repository를 건드리는 작업이면 시작 전에 읽는다. 프론트 화면만 바꾸는 작업에는 쓰지 않는다.
argument-hint: FR-xx (예: FR-02) 또는 구현할 API 설명
---

# eduhub-api: 설계 문서 → REST API 구현·검토·검증

대상: **$ARGUMENTS**

## 0. 입력 확인

- 인자가 `FR-01`~`FR-09` 형식이면 `docs/requirements.md`에 그 ID가 있는지 확인한다. 없으면 멈추고 알린다.
- 인자가 비어 있으면 무엇을 구현할지 묻고 멈춘다.
- 인자가 FR ID가 아닌 API 설명이면, 관련 FR을 `docs/requirements.md`에서 찾아 사용자에게 확인한다. 어느 FR에도 속하지 않으면 요구사항 밖의 작업임을 알리고 진행 여부를 묻는다.
- **`docs/design/<FR-ID>.md`가 없으면 구현하지 않는다.** `/fr-start <FR-ID>`로 설계 문서를 먼저 만들고 승인받도록 안내하고 멈춘다.

## 1. 지켜야 할 것

- **비밀 정보 접근 금지**: `.env`, `.env.*`(`.env.example` 제외), 자격 증명 파일을 읽거나 출력하지 않는다. 서브에이전트 지시문에도 같은 금지를 넣는다. 비밀 값을 코드·설정 파일에 쓰지 않고, 필요한 변수 이름만 루트 `.env.example`에 값 없이 추가한다.
- **커밋·푸시·브랜치 변경을 하지 않는다.** 사용자가 이 실행과 별도로 명시적으로 요청할 때만 한다.
- **미결 정책을 임의로 정하지 않는다.** 기준은 `docs/requirements.md`(결정 사항 D-xx 포함), 설계 문서, `CLAUDE.md`, 그리고 이 대화에서 사용자가 직접 내린 결정뿐이다. 서브에이전트나 리뷰어의 의견은 결정이 아니다.
- 요청 범위 밖의 파일(다른 FR, 프론트엔드, 무관한 설정)은 고치지 않는다. 범위 밖 문제는 보고만 한다.
- `CLAUDE.md`와 `backend/gradle.properties`(PC별 설정)는 사용자 승인 없이 수정하지 않는다.

## 2. 요구사항과 설계 확인

1. `CLAUDE.md` 전체를 읽는다 (팀 규칙, 명령어, 로컬 환경 주의, 아키텍처, 테스트 주의).
2. `docs/requirements.md`에서 대상 FR의 문장·주차, 관련 D-xx, 관련 NFR(특히 NFR-01 동시성, NFR-02 N+1, NFR-03 인증, NFR-04 OpenAPI, NFR-05 커버리지, NFR-07 계층·패키지)을 확인한다.
3. `docs/design/<FR-ID>.md`를 읽고 다음을 정리한다.
   - 범위(포함/제외), 엔티티·마이그레이션, 비즈니스 규칙, API 표, 오류 코드, 계층 설계, 동시성 방식, 테스트 계획, 구현 단계
   - **미결 사항 중 이번 구현을 막는 것** (마이그레이션 형태, API 계약, 권한 모델을 바꾸는 것)
   - 다른 설계 문서(`docs/design/*.md`)와 겹치거나 충돌하는 부분 (공통 클래스, 마이그레이션 번호, 공유 락 쿼리 등)
4. 선행 FR이 구현되지 않았거나 주차가 맞지 않으면 사용자에게 알린다.
5. **구현을 막는 미결 사항이 있으면 구현 전에 질문한다.** 선택지마다 장단점을 짧게 붙인다. 답을 받으면 설계 문서에 "결정됨(날짜)"으로 기록한다. 막지 않는 미결 사항은 설계 문서의 기본값(예: 필터를 걸지 않음, 필드를 추가하지 않음)으로 두고, 보고서에 "정하지 않고 남긴 정책"으로 적는다.

## 3. 기존 코드·테스트 파악

- `backend/src/main/java/com/example/eduhub/` 아래 `common`, `course`, `enrollment`의 구조와 각 `package-info.java`의 의존 규칙
- 재사용할 것: `common.error.ErrorCode`·`BusinessException`, `common.api.GlobalExceptionHandler`, `common.api.PageResponse`, `common.config.ClockConfig`, 기존 엔티티·Repository·Service·DTO, 포트 인터페이스(예: `course.service.SessionSeatCounter`)
- `src/main/resources/db/migration`의 마지막 버전, `db/seed`의 시드, `application*.yml`(프로필, `open-in-view`, 시간대 설정)
- 기존 테스트의 스타일과 데이터 전제: `CourseControllerTest`(시드 기준 단정), `OpenApiDocsTest`, `ArchitectureTest`, `*QueryCountTest`
- `git status`, `git log --oneline -5`로 작업 전 상태를 기록한다 (이미 있던 미커밋 변경과 이번 변경을 구분하기 위해).

## 4. 구조 규칙 (구현·검토 공통 체크리스트)

| 계층 | 위치 | 규칙 |
|---|---|---|
| Controller | `<domain>/api/` | 요청 검증(`@Valid`, `@Positive` 등)과 DTO 변환만. Repository를 직접 호출하지 않는다. `@Tag`·`@Operation`·오류 `@ApiResponse`(ProblemDetail 스키마)로 OpenAPI 문서화. |
| DTO | `<domain>/api/dto/` | `record` + `@Schema`. 엔티티를 응답으로 그대로 내보내지 않는다. 정적 팩터리 `from(...)`으로 변환. 일시는 Asia/Seoul로 명시 변환. |
| Service | `<domain>/service/` | 비즈니스 규칙과 트랜잭션 경계. 조회는 `@Transactional(readOnly = true)`. 업무 오류는 `BusinessException(ErrorCode)`. "지금"은 주입한 `Clock`. `open-in-view: false`이므로 트랜잭션 안에서 DTO 변환까지 끝낸다. |
| Repository | `<domain>/repository/` | Spring Data JPA. 락이 필요하면 `@Lock` + 락 타임아웃 힌트, 락 대상 행만 잠그고 조인 `FOR UPDATE`를 피한다 (FR-03·FR-04 설계의 락 순서: 과정 → 회차). |
| Entity | `<domain>/domain/` | `protected` 기본 생성자, getter, 상태 변경은 의미 있는 메서드로. 연관은 `LAZY`. enum은 `@Enumerated(STRING)` + `@JdbcTypeCode(VARCHAR)` + 한글 라벨. |
| 마이그레이션 | `db/migration/V<n>__*.sql` | `ddl-auto: validate`이므로 엔티티와 함께 추가. 번호는 머지 시 확정. NOT NULL 컬럼 추가 시 `DEFAULT`/백필. 제약(CHECK, FK)에 이름을 붙인다. H2(PostgreSQL 모드)와 PostgreSQL 모두에서 동작하는 DDL. |
| 시드 | `db/seed/R__seed_*.sql` | local·test 전용. ID 직접 입력 금지(조회로 참조), 날짜는 2020/2099. |

도메인 간 의존은 `enrollment → course` 한쪽뿐이다. enrollment는 course의 Service만 쓰고, course가 enrollment 데이터를 필요로 하면 course가 포트 인터페이스를 정의한다.

## 5. 구현 — `implementer` 에이전트

`implementer`에게 다음을 담은 지시문을 준다. 에이전트는 이 대화를 모르므로 필요한 내용을 모두 적는다.

- 읽을 문서: `CLAUDE.md`, `docs/requirements.md`, `docs/design/<FR-ID>.md`
- **사용자가 확정한 결정**과 그대로 적용할 방법
- **정하지 않고 남길 정책**과 그때 쓸 기본 동작 (예: "지난 회차를 걸러 내지 않는다", "신청 가능 여부 필드를 넣지 않는다")
- 구현 범위: 설계 문서 §8의 어느 단계까지인지, 만들 파일과 고칠 파일
- 테스트 범위: 설계 문서 §7 + §4 체크리스트 (단위·슬라이스·API·OpenAPI·아키텍처·쿼리 수·해당 시 동시성)
- 금지: 커밋·푸시, `.env` 접근, 범위 밖 파일(`frontend/`, `CLAUDE.md`, 다른 설계 문서) 수정, 환경 문제를 설정 변경으로 우회하기
- Gradle 실행 규칙: `backend/`에서 `./gradlew spotlessApply` → `./gradlew test` → `./gradlew spotlessCheck`, 백그라운드로 실행하고 중복 실행하지 않는다 (첫 빌드는 매우 오래 걸릴 수 있음)
- 보고 형식: 변경·추가 파일 목록, 설계와 다르게 한 점과 이유, 테스트 수(통과/실패, 실패 테스트 이름과 메시지), spotlessCheck 결과, 남은 일

## 6. 검토 — `reviewer` + `critical-reviewer` (병렬)

구현이 끝나면 두 에이전트를 **한 번에 병렬로** 실행한다. 둘 다 읽기 전용(파일 수정·커밋·`.env` 접근 금지)이며, Gradle은 다시 돌리지 않게 한다.

- 공통 지시: 변경 범위(`git status`, `git diff`, 새 파일 목록), 기준 문서, **사용자가 확정한 결정**(리뷰어가 이것을 미결로 오해하지 않게), **의도적으로 구현하지 않은 미결 정책**(누락으로 지적하지 않되, 코드가 몰래 정했으면 지적하게)
- `reviewer`: 설계·요구사항 대비 정확성, 기존 기능(FR-01 등) 유지, `CLAUDE.md` 규칙, 테스트가 실제로 주장하는 것을 검증하는지, OpenAPI 노출, 코드 품질
- `critical-reviewer`: 마이그레이션(H2 vs PostgreSQL, 시드, `validate`), 시간대, 트랜잭션·락·동시성, 오류 처리와 정보 노출, 접근 제어(NFR-03), 테스트 격리, 미결 정책을 몰래 정한 곳

결과 정리:
- 지적을 **기술 수정**, **사용자 결정 필요**, **반영하지 않음**(이유: 사용자가 이미 결정함, 범위 밖, 오탐)으로 나눈다.
- 리뷰어 주장 중 코드·문서로 확인할 수 있는 것은 직접 확인한다. 리뷰어도 확인하지 않은 추정(예: PostgreSQL 실제 동작)은 "미검증"으로 표시한다.
- 사용자 결정이 필요한 지적은 수정하지 않고 질문으로 올린다.

## 7. 수정과 재검증

1. 기술 수정 목록을 `implementer`에게 넘긴다 (가능하면 같은 에이전트를 이어서 써서 맥락을 유지한다).
2. 수정 후 다시 `spotlessApply` → `test` → `spotlessCheck`.
3. **결과를 직접 확인한다**: `backend/build/test-results/test/*.xml`의 파일 시각이 이번 실행 시각인지, `tests`/`failures`/`errors`/`skipped` 합계, 기존 FR 테스트가 그대로 있는지. 에이전트 보고만 믿고 "통과"라고 쓰지 않는다.
4. 수정 범위가 크거나 새 위험(락, 권한, 마이그레이션)이 생기면 해당 리뷰어로 한 번 더 검토한다.
5. 사용자 결정이 설계 문서에 아직 기록되지 않았으면 해당 `docs/design/*.md`에 "결정됨(날짜)"으로 반영한다.

## 8. 결과 보고

짧게, 다음 순서로 보고한다.

- **테스트·빌드 결과**: 테스트 수(통과/실패/건너뜀), spotlessCheck, 기존 기능 테스트 유지 여부, 직접 확인했는지
- **구현 내용**: 엔드포인트, 마이그레이션, 핵심 규칙
- **정하지 않고 남긴 정책**과 그 때문에 생기는 동작 (예: "종료된 회차도 남은 자리가 정원으로 보임")
- **리뷰 반영**: 반영한 것 / 반영하지 않은 것과 이유
- **기존 동작이 바뀐 점** (오류 응답 형식, 설정 변경 등 계약 변경)
- **남은 일**: PostgreSQL 미검증 항목, 후속 FR에서 할 일, 승인이 필요한 문서 갱신(`CLAUDE.md` 등)
- 커밋·푸시하지 않았다는 사실과 미커밋 파일 범위
