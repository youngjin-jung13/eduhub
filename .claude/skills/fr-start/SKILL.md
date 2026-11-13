---
name: fr-start
description: EduHub 기능 요구사항(FR-xx) 하나를 골라 요구사항·결정 사항·현재 코드를 확인하고, 설계 명세와 구현 계획 문서를 작성한다. 구현은 하지 않는다. 사용법 /fr-start FR-04
argument-hint: FR-xx (예: FR-04)
allowed-tools: Read, Glob, Grep, Write, Bash(git status:*), Bash(git log:*), Bash(git branch:*)
---

# fr-start: 요구사항 → 설계 명세 + 구현 계획

대상 요구사항: **$ARGUMENTS**

## 0. 입력 확인

- `$ARGUMENTS`가 `FR-` 뒤에 두 자리 숫자가 오는 형식(`FR-01`~`FR-09`)이 아니면 작업을 멈추고 올바른 사용법(`/fr-start FR-04`)을 알려 준다.
- `docs/requirements.md`에 해당 ID가 없으면 멈추고 그 사실을 알린다.

## 1. 지켜야 할 것

- **소스 코드, 설정, 마이그레이션, 테스트는 수정하지 않는다.** 이 Skill이 만드는 파일은 `docs/design/<FR-ID>.md` 하나뿐이다.
- **Git 브랜치를 만들거나 바꾸지 않는다.** 커밋하거나 푸시하지 않는다. `git`은 상태와 이력을 읽을 때만 쓴다.
- `.env`와 비밀 정보는 읽지 않는다.
- 요구사항의 기준은 `docs/requirements.md`(결정 사항 D-xx 포함)와 `CLAUDE.md`다. 문서에 없는 정책은 마음대로 정하지 말고 "미결 사항"으로 남긴다.

## 2. 요구사항 확인

1. `docs/requirements.md`에서 다음을 찾는다.
   - 대상 FR의 문장, 사용자, 우선순위, **주차**
   - 이 FR에 연결된 결정 사항(D-xx). 예: FR-05 → D-02, FR-06 → D-01, FR-08 → D-03
   - 관련된 비기능 요구사항(NFR). 특히 NFR-01(동시성), NFR-03(인증·본인 확인), NFR-04(OpenAPI), NFR-05(커버리지), NFR-07(계층·패키지)
   - 선행·연관 FR. 예: FR-04는 FR-02의 회차, FR-05·FR-06과 이어진다.
2. `CLAUDE.md`의 팀 규칙과 아키텍처 절을 다시 읽는다.
3. 대상 FR의 주차가 현재 진행 주차보다 뒤이거나 선행 FR이 아직 구현되지 않았으면, 문서 맨 위에 그 사실을 경고로 적는다.

## 3. 현재 코드 파악

- `backend/src/main/java/com/example/eduhub/` 아래 `course`, `enrollment`, `common` 패키지 구조와 `package-info.java`의 의존 규칙을 확인한다.
- 이미 있는 엔티티, Repository, Service, Controller, DTO 가운데 재사용할 것을 찾는다.
- `backend/src/main/resources/db/migration`의 마지막 Flyway 버전 번호를 확인한다 (다음 마이그레이션 번호를 정하기 위해).
- `application*.yml`에서 시간대, 프로필, open-in-view 설정을 확인한다.
- 프론트엔드(`frontend/` 또는 MFE 워크스페이스)가 있으면 관련 화면 위치도 확인한다.
- `git log --oneline -10`과 `git status`로 현재 상태를 기록한다.

## 4. 설계 명세 작성

`docs/design/<FR-ID>.md`를 아래 구조로 만든다. 같은 파일이 이미 있으면 덮어쓰지 말고 먼저 사용자에게 어떻게 할지 묻는다.

```markdown
# <FR-ID> <요구사항 한 줄 요약> — 설계 명세

- 요구사항 원문: ...
- 주차: N주차 / 우선순위: ...
- 관련 결정 사항: D-xx ...
- 관련 비기능 요구사항: NFR-xx ...
- 작성 기준 커밋: <git log 첫 줄>

## 1. 범위
- 포함 / 제외 (다른 FR로 넘기는 것과 그 FR 번호)

## 2. 도메인 모델
- 엔티티와 필드, 상태 값(enum)과 상태 전이
- 제약 조건 (유일 키, NOT NULL, 외래 키)
- Flyway 마이그레이션: 파일 이름 `V<n>__<설명>.sql`과 DDL 초안

## 3. 비즈니스 규칙
- 규칙마다 근거(FR / D-xx / NFR)를 붙인다
- 경계 조건 (정원 마지막 1자리, 중복 신청, 시간 기준 Asia/Seoul 등)

## 4. API 설계
| 메서드 | 경로 | 요청 DTO | 응답 DTO | 상태 코드 |
- 오류 응답 형식과 오류 코드
- 인증·권한 (NFR-03): 누가 호출할 수 있는지, 본인 확인 방법
- OpenAPI 노출 (NFR-04)

## 5. 계층 설계
- Controller → Service → Repository 흐름
- enrollment → course 의존은 course의 Service를 통해서만
- 트랜잭션 경계와 격리 수준

## 6. 동시성·정합성
- 경쟁 조건 시나리오와 선택한 해결 방식 (비관적 락 / 낙관적 락 / 유일 제약 등)과 이유
- H2와 PostgreSQL 동작 차이, 실제 PostgreSQL에서 검증해야 할 항목

## 7. 테스트 계획
- 단위 테스트 (Service), 슬라이스·통합 테스트 (Controller, Repository)
- 동시성 테스트 (해당하면)
- OpenAPI 노출 테스트
- 커버리지 목표 (NFR-05)

## 8. 구현 계획
작은 단계로 나누고, 단계마다 결과물 파일과 완료 조건(실행할 테스트 명령)을 적는다.
1. 마이그레이션 + 엔티티 + Repository 테스트
2. Service + 단위 테스트
3. Controller + DTO + API 테스트 + OpenAPI 테스트
4. (해당하면) 동시성 테스트
5. (해당하면) 프론트엔드 화면
6. `./gradlew spotlessApply` 후 `./gradlew test`, `./gradlew spotlessCheck`

## 9. 위험 요소와 미결 사항
- 요구사항 문서로 결정할 수 없는 질문 (담당자에게 확인할 것)
```

작성 원칙:

- 추측이 아니라 문서와 코드에서 확인한 내용을 쓴다. 확인하지 못한 것은 미결 사항으로 둔다.
- 클래스와 파일 경로는 `CLAUDE.md`의 도메인 우선 패키지 규칙(`api` / `service` / `repository` / `domain`)을 따른다.
- 엔티티를 응답으로 그대로 내보내는 설계를 하지 않는다 (DTO 사용).

## 5. 결과 보고

작업이 끝나면 사용자에게 다음을 짧게 알린다.

- 만든 파일 경로 (`docs/design/<FR-ID>.md`)
- 설계 핵심 3~5줄 (주요 엔티티, API, 동시성 처리 방식)
- 미결 사항 목록
- 다음 단계 안내: 설계를 검토·승인한 뒤 `implementer` 에이전트로 구현하고, `reviewer`와 `critical-reviewer`로 리뷰한다.
