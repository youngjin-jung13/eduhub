# EduHub 런북

사람이 AI 없이 그대로 따라 하는 빌드·배포·롤백·핫픽스 절차다 (원칙 ②, NFR-06).
워크플로우(`.github/workflows/`)나 `scripts/`를 바꾸는 PR에서는 이 문서도 함께 고친다.

**공통 전제**
- 스테이징 PC: 이 문서는 개발 PC 한 대를 스테이징 PC로 함께 쓰는 구성을 기준으로 한다. 저장소 폴더는 `D:\claude`, 백엔드 배포 폴더(`BACKEND_ROOT`)는 `C:\eduhub-staging\backend`, 주소(`APP_URL`)는 `http://localhost:8080`이다. 다르면 GitHub `staging` 환경의 Variables와 이 문서를 함께 고친다.
- 비밀 값은 이 문서와 저장소에 없다. 위치만 적는다: GitHub → Settings → Environments → `staging` → Environment secrets.
- 명령은 모두 PowerShell 기준이다.

## 0. 증상 → 어느 절로

| 증상 | 절 |
|---|---|
| PR의 CI(`backend`, `frontend`)가 빨간불 | 1 |
| `main`에 병합했는데 스테이징이 그대로 | 2-1 (승인 대기인지 확인) |
| 배포 직후 스모크 테스트 실패, `/api/health` 오류, 로그인 불가 | 3 |
| Actions의 deploy 잡이 `Waiting for a runner…` | 2-4 |
| 스테이징 PC에서 백엔드가 아예 안 뜬다 | 7 (재부팅 뒤라면), 2-4, 그다음 3 |
| 스테이징 PC를 재부팅·로그아웃했다 | 7 |
| 로그에 `Connection to localhost:5432 refused` 또는 `password authentication failed` | 7 |
| 운영(또는 스테이징)에 급한 버그, AI를 쓸 수 없다 | 5 |

## 1. 로컬 빌드·테스트

**언제**: PR을 올리기 전, CI가 실패했을 때 같은 명령으로 재현할 때.
**누가·어디서**: 개발자, 저장소 폴더. JDK 21 (`backend/gradle.properties`의 `org.gradle.java.home`).

CI와 같은 명령이다 (`.github/workflows/ci.yml`).

```powershell
cd D:\claude\backend
.\gradlew.bat spotlessCheck test jacocoTestCoverageVerification
```

```powershell
cd D:\claude\frontend
npm ci
npm run build
```

### 확인 방법
- 백엔드: `BUILD SUCCESSFUL`. 커버리지 리포트는 `backend\build\reports\jacoco\test\html\index.html`
- 프론트: `✓ built in …`

### 실패하면

| 메시지 | 할 일 |
|---|---|
| `spotlessJavaCheck FAILED` | `.\gradlew.bat spotlessApply` 후 변경을 커밋 |
| `Rule violated for class …Service: lines covered ratio is …` | 그 서비스의 테스트를 보강한다. 기준(70%)을 낮추지 않는다 |
| `Unable to establish loopback connection` | `CLAUDE.md`의 "로컬 환경 주의"(JDK `net.properties`) |
| `npm ci` 실패 | `package-lock.json`이 `package.json`과 어긋남 → `npm install` 후 lock 파일 커밋 |

## 2. 백엔드 스테이징 배포

**언제**: `backend/**`가 바뀐 PR이 `main`에 병합되면 자동으로 시작되고, 승인을 기다린다.
**누가·어디서**: `staging` 환경의 필수 승인자, GitHub 화면. (2-3은 스테이징 PC의 PowerShell)
**걸리는 시간**: 빌드 약 3분 + 배포 약 1분

### 2-1. 파이프라인으로 배포 (기본)

1. GitHub → **Actions** → **Deploy backend** → 방금 실행된 기록을 연다
2. `build` 잡이 초록색이고 `deploy` 잡이 **Waiting** 이면 **Review deployments** → `staging` 체크 → **Approve and deploy**
3. `deploy` 잡의 마지막 단계 `Smoke test`에 `OK /api/health`, `OK /api/v1/courses`, `Current version: <커밋 SHA 12자리>`가 찍히면 끝

배포 버전은 `main` 커밋 SHA의 앞 12자리다. jar 이름은 `eduhub-<버전>.jar`다.

### 2-2. 스테이징 PC의 폴더

```text
C:\eduhub-staging\backend\
  current.jar            ← 작업 스케줄러 작업 EduHubBackend가 실행하는 jar
  current.txt            ← 지금 버전
  previous.txt           ← 직전 버전 (롤백이 이리로 간다)
  broken.txt             ← 마지막으로 실패했거나 롤백으로 내린 버전
  releases\eduhub-<버전>.jar   ← 최근 5개 (+ 현재·직전은 항상 남김)
  config\application.properties ← staging 비밀 값 (배포가 쓴다. 저장소에 없음. 열어서 공유하지 않는다)
  logs\eduhub.log        ← 백엔드 로그
  deploy-history.log     ← 언제 무엇을 배포·롤백했는지 한 줄씩
```

### 2-3. 스테이징 PC에서 직접 배포 (GitHub·러너 장애 시)

jar는 Actions 실행 기록의 **Artifacts** → `backend-jar`에서 받거나, 저장소에서 직접 만든다.

```powershell
cd D:\claude\backend
.\gradlew.bat bootJar
$ver = (git rev-parse HEAD).Substring(0, 12)
Copy-Item build\libs\eduhub-0.0.1-SNAPSHOT.jar "$env:TEMP\eduhub-$ver.jar"
cd D:\claude
.\scripts\deploy-backend.ps1 -Root C:\eduhub-staging\backend -Jar "$env:TEMP\eduhub-$ver.jar"
```

비밀 값 환경 변수 없이 실행하면 기존 `config\application.properties`를 그대로 쓴다.

### 확인 방법

```powershell
(Invoke-WebRequest -UseBasicParsing http://localhost:8080/api/health).StatusCode   # 200
Get-Content C:\eduhub-staging\backend\current.txt                                 # 배포한 버전
Get-Content C:\eduhub-staging\backend\deploy-history.log -Tail 1                  # Deployed: ...
```

### 2-4. 실패하면

| 메시지·상태 | 할 일 |
|---|---|
| deploy 잡이 `Waiting for a runner to pick up this job…` | Settings → Actions → Runners에서 러너가 **Idle**인지, 이름표 `eduhub-staging`이 있는지. Offline이면 스테이징 PC에서 `cd C:\actions-runner; .\run.cmd` (서비스로 설치한 PC는 관리자 PowerShell에서 `Get-Service actions.runner.* \| Start-Service`) |
| deploy 잡이 승인 없이 바로 실행됨 | `staging` 환경에 Required reviewers가 없다 → 설정 후 이 사실을 팀에 알린다 |
| `staging variable BACKEND_ROOT is not set` | Environments → `staging` → Variables에 `BACKEND_ROOT`, `APP_URL` 추가 |
| `… cannot be loaded because running scripts is disabled` | 관리자 PowerShell: `Set-ExecutionPolicy RemoteSigned -Scope LocalMachine` |
| `Backend did not stop …` | `Get-NetTCPConnection -LocalPort 8080 -State Listen` 으로 8080을 쓰는 프로세스 확인. 손으로 띄운 백엔드(`bootRun` 등)면 끄고 다시 |
| `FAILED: … did not answer …, restoring …` | 새 버전이 기동 실패, 이전 버전으로 자동 복구됨. 원인은 3-4의 로그 확인 |
| `Stop-ScheduledTask` 에서 `액세스가 거부되었습니다` | 작업을 러너 계정으로 등록했는지 확인 (6절 처음 설정) |
| 로그에 `UnsupportedClassVersionError` (`class file version 65.0`) | 작업이 Java 21 미만으로 jar를 실행함 → 6절 처음 설정 5의 `-JavaExe`로 다시 등록 |

## 3. 백엔드 롤백 (스테이징)

**언제**: 배포 직후 스모크 테스트 실패, `/api/health` 오류, 주요 화면 500, 로그인 불가.
문구 오류처럼 기능에 영향이 없으면 롤백하지 말고 수정 PR로 고친다.
**누가·어디서**: `staging` 승인자. 3-2 B는 스테이징 PC의 PowerShell, 저장소 폴더 `D:\claude`에서.
**걸리는 시간**: 약 2분

### 3-1. 지금 버전과 직전 버전 확인

```powershell
Get-Content C:\eduhub-staging\backend\deploy-history.log -Tail 5
Get-Content C:\eduhub-staging\backend\current.txt
Get-Content C:\eduhub-staging\backend\previous.txt
```

`previous.txt`가 없으면(이미 한 번 롤백했거나 첫 배포) → 3-3으로.

### 3-2. 직전 버전으로 되돌리기

- **A. 파이프라인으로 (기본)**: GitHub → Actions → **Deploy backend** → **Run workflow** → `rollback` ✔ → **Run workflow** → 승인
- **B. 스테이징 PC에서 직접 (GitHub·러너 장애, 승인자 부재 시)**

```powershell
cd D:\claude
git pull
.\scripts\deploy-backend.ps1 -Root C:\eduhub-staging\backend -Rollback
```

### 3-3. 두 단계 이상 전으로

```powershell
Get-ChildItem C:\eduhub-staging\backend\releases      # 보관된 버전 (최근 5개)
cd D:\claude
.\scripts\deploy-backend.ps1 -Root C:\eduhub-staging\backend -Version <버전>
```

파이프라인으로는 **Run workflow** → `version`에 버전(12자리) 입력.

### 확인 방법

```powershell
(Invoke-WebRequest -UseBasicParsing http://localhost:8080/api/health).StatusCode   # 200
Get-Content C:\eduhub-staging\backend\current.txt                                 # 되돌린 버전
Get-Content C:\eduhub-staging\backend\deploy-history.log -Tail 1                  # ... [rollback]
```

### 3-4. 실패하면

| 메시지 | 할 일 |
|---|---|
| `Backend did not stop …` | 2-4와 같다 |
| `… did not answer …` | `Select-String -Path C:\eduhub-staging\backend\logs\eduhub.log -Pattern ERROR -Context 0,20` 확인 → 6절의 담당자에게 연락 |
| `No previous version to roll back to` | 3-3으로 |
| 로그에 `'url' must start with "jdbc"` | `DB_URL` 시크릿이 없거나 비어 있음 → Environments → `staging` → Secrets 확인 후 다시 배포 |
| 로그에 `Could not resolve placeholder 'EDUHUB_…'` | 계정 시크릿(`EDUHUB_ADMIN_USERNAME` 등) 누락 → 추가 후 다시 배포 |

### 롤백 후 반드시

1. `main`의 문제 커밋을 **revert PR**로 되돌린다 (하지 않으면 다음 병합 때 문제 코드가 다시 배포된다)
2. 팀 채널에 한 줄 기록: 언제, 무엇을(버전), 왜 되돌렸는지

## 4. 프론트엔드

지금 프론트(`frontend/`, Vite 단일 앱)는 스테이징 자동 배포 대상이 아니다. CI에서 `npm ci`, `npm run build`만 검사한다.
로컬 확인은 백엔드를 띄운 뒤:

```powershell
cd D:\claude\frontend
npm run dev
```

**스테이징 백엔드(8080)에 화면 붙여 보기**: 개발 서버의 API 프록시 대상을 8080으로 바꿔 띄운다. Claude 앱에서는 `.claude/launch.json`의 `frontend-staging`과 같다.

```powershell
cd D:\claude\frontend
$env:EDUHUB_API_TARGET = 'http://localhost:8080'
npm run dev -- --port 3002 --strictPort
```

http://localhost:3002 → **과정 관리** 로그인은 스테이징 계정(`staging-admin`, 비밀번호는 git에서 무시되는 `D:\claude\.env.staging`). 스테이징 DB에는 예시 데이터가 없으므로 처음에는 목록이 비어 있는 것이 정상이다.

MFE 전환과 화면 폴더 배포(교재 7-3·7-4)를 하면 이 절에 배포·롤백 절차를 추가한다.

## 5. 수동 핫픽스 (AI 없이)

**언제**: 스테이징·운영에서 급한 버그가 났고, 롤백(3절)만으로 부족하거나 롤백할 수 없을 때.
**누가·어디서**: 당번 개발자, 개발 PC. 리뷰어 1명.

1. 먼저 완화: 영향이 크면 3절로 직전 버전으로 되돌린다
2. 원인 찾기: `logs\eduhub.log`의 ERROR, 최근 병합 `git log --oneline -10 main`, 의심 커밋 `git show <커밋>`
3. 브랜치와 최소 수정

```powershell
cd D:\claude
git switch main
git pull
git switch -c hotfix/<짧은-설명>
```

4. 재현 테스트를 먼저 쓰고, 최소한으로 고친 뒤 1절의 명령으로 로컬 빌드·테스트
5. 커밋·푸시하고 PR (`fix(<영역>): …`), 리뷰 1명, CI 초록 → **Squash and merge**
6. 2-1로 배포 승인 → 확인
7. 사후 정리: 포스트모템(`docs/postmortem/`), 회귀 테스트, 이 런북에서 막혔던 곳 고치기 (이 단계부터 Claude를 써도 된다)

## 6. 권한·연락처·처음 설정

| 무엇 | 누가·어디 |
|---|---|
| `main` 병합 규칙 (Ruleset `main-protection`: PR 필수, `backend`·`frontend` 필수 체크) | 저장소 관리자, Settings → Rules → Rulesets |
| `staging` 배포 승인 | `staging` 환경의 Required reviewers |
| 스테이징 비밀 값 (`DB_URL`, `DB_USERNAME`, `DB_PASSWORD`, `EDUHUB_ADMIN_USERNAME`, `EDUHUB_ADMIN_PASSWORD`, `EDUHUB_USER_USERNAME`, `EDUHUB_USER_PASSWORD`) | 저장소 관리자, Settings → Environments → `staging` → Environment secrets |
| 스테이징 변수 (`BACKEND_ROOT`, `APP_URL`, `FRONTEND_WEB_ROOT`(프론트 배포를 만들면 사용)) | 같은 화면의 Environment variables |
| 운영 비밀 값 | 운영 비밀 저장소. 개발 PC·이 저장소에는 두지 않는다 |
| 장애 연락 | 팀 채널 (담당자 이름은 팀에서 채운다) |

**스테이징 PC 처음 설정 (한 번만, 순서대로)**

1. **승인 게이트 먼저** (GitHub 화면): Settings → Environments → `staging` → **Required reviewers**에 승인자 추가, **Deployment branches and tags**를 `main`으로 제한 → Save protection rules.
   워크플로우가 처음 돌 때 GitHub가 `staging`을 **보호 규칙 없이** 자동으로 만들기 때문에, 이것을 하기 전에 러너를 붙이면 대기 중이던 deploy 잡이 승인 없이 실행된다.
   Actions에 `Waiting for a runner`로 대기 중인 **Deploy backend** 실행이 있으면 **Cancel workflow**로 먼저 취소한다.
2. Secrets 7개와 Variables 3개 등록 (위 표)
3. 스테이징 DB: PostgreSQL 16을 설치하고 데이터 폴더를 **직접** 만든다.
   이 PC에서는 설치 프로그램(EDB)의 마지막 단계가 `The database cluster initialisation failed`(로그: `Failed to reset the ACL (C:\Program Files\PostgreSQL\16\data)`)로 실패해 서비스가 만들어지지 않았다. 프로그램 파일은 설치되므로, 권한 문제가 없는 `C:\eduhub-staging\pgdata`에 직접 만든다 (일반 PowerShell).

```powershell
winget install -e --id PostgreSQL.PostgreSQL.16 --interactive
& "C:\Program Files\PostgreSQL\16\bin\initdb.exe" -D C:\eduhub-staging\pgdata -U postgres -E UTF8 --locale=C -A scram-sha-256 -W   # postgres 관리자 비밀번호를 정한다 (메모 필수)
& "C:\Program Files\PostgreSQL\16\bin\pg_ctl.exe" -D C:\eduhub-staging\pgdata -l C:\eduhub-staging\pgdata\server.log start
& "C:\Program Files\PostgreSQL\16\bin\psql.exe" -U postgres -h localhost
```

   `postgres=#`에서 앱 전용 계정과 DB를 만든다. 첫 줄의 `''` **사이에** `D:\claude\.env.staging`의 `DB_PASSWORD=` 뒤 값을 붙여 넣는다 (psql 창은 마우스 오른쪽 클릭이 붙여넣기). GitHub Secret `DB_PASSWORD`도 **같은 값**이어야 한다. 다르면 배포 때 `password authentication failed for user "eduhub_staging"`가 나고, 그때는 같은 방법으로 `ALTER USER eduhub_staging WITH PASSWORD '';`를 실행한다.

```sql
CREATE USER eduhub_staging WITH PASSWORD '';
CREATE DATABASE eduhub_staging OWNER eduhub_staging;
```

   Secrets: `DB_URL` = `jdbc:postgresql://localhost:5432/eduhub_staging`, `DB_USERNAME` = `eduhub_staging`. 테이블은 첫 기동 때 Flyway가 만든다.
   psql 안에서는 SQL과 `\q` 같은 psql 명령만 입력한다. PowerShell 명령(`notepad` 등)을 넣으면 SQL 입력으로 쌓여 다음 SQL이 `syntax error`가 난다 → `\r`로 입력을 비운다.
4. 러너 설치: Settings → Actions → Runners → **New self-hosted runner** (Windows, x64)의 명령을 `C:\actions-runner`에서 실행. 이름표에 `eduhub-staging`.
   **이 PC는 서비스로 등록하지 않고 `run.cmd`로 띄운다** (서비스로 하면 계정 비밀번호를 Windows에 저장해야 한다). 서비스 질문에 `N`으로 답하고:

```powershell
cd C:\actions-runner
.\run.cmd          # "Listening for Jobs"가 나오면 준비. 이 창을 닫거나 로그아웃하면 러너도 멈춘다 → 배포 전에 다시 띄운다
```

5. 실행 정책과 작업 등록

```powershell
Get-ExecutionPolicy -Scope LocalMachine      # RemoteSigned가 아니면 다음 줄
Set-ExecutionPolicy -ExecutionPolicy RemoteSigned -Scope LocalMachine
```

**`-JavaExe`에 JDK 21의 java.exe를 지정한다.** jar는 Java 21로 빌드되는데, 이 PC의 시스템 PATH에 있는 `java`는 Java 11(Zulu 11)이다. 지정하지 않으면 스크립트가 `Java 11 … is too old`로 등록을 멈춘다.

러너를 `run.cmd`로 띄우는 이 PC는 `-Interactive`로 등록한다 (비밀번호 없음, 관리자 권한 불필요, 로그인해 있는 동안만 실행):

```powershell
cd D:\claude
powershell -ExecutionPolicy Bypass -File .\scripts\register-backend-task.ps1 -Root C:\eduhub-staging\backend -Interactive -JavaExe "C:\Users\GSOL-PC-031\.jdks\jdk-21.0.13+9\bin\java.exe"
Get-ScheduledTask -TaskName EduHubBackend | Select-Object TaskName, State      # Ready
```

러너를 서비스로 띄우는 PC라면 `-Interactive` 대신 `-User <러너 서비스 계정>`으로 등록한다 (관리자 PowerShell, 그 계정의 비밀번호 입력). 이때 서비스 계정이 `C:\Users\GSOL-PC-031\.jdks\...`를 읽을 수 없으면 백엔드가 뜨지 않으므로, JDK 21을 **모든 사용자용**(예: `C:\Program Files\...`)으로 설치하고 그 경로로 등록한다.

6. 확인: Actions → **Runner check** → **Run workflow**. `2.` 단계에 `task java: Java 21 at …`가 나오면 준비 끝

## 7. 스테이징 PC 재부팅·로그아웃 뒤 다시 띄우기

**언제**: 스테이징 PC를 다시 켰거나 로그아웃했다. 이 PC는 비밀번호를 Windows에 저장하지 않는 방식이라 아래 셋이 **로그인해 있는 동안만** 돈다.
**누가·어디서**: 스테이징 PC에 로그인한 사람, 일반 PowerShell (관리자 아님)
**걸리는 시간**: 약 1분

| 무엇 | 재부팅 뒤 | 다시 띄우는 법 |
|---|---|---|
| PostgreSQL (`C:\eduhub-staging\pgdata`) | 꺼짐 | 7-1 |
| 러너 `staging-01` (`run.cmd`) | 꺼짐 | 7-2 |
| 백엔드 (작업 `EduHubBackend`) | 로그인할 때 자동 시작. 단 DB보다 먼저 뜨면 기동 실패 | 7-3 |

### 7-1. PostgreSQL

```powershell
& "C:\Program Files\PostgreSQL\16\bin\pg_ctl.exe" -D C:\eduhub-staging\pgdata -l C:\eduhub-staging\pgdata\server.log start
& "C:\Program Files\PostgreSQL\16\bin\pg_ctl.exe" -D C:\eduhub-staging\pgdata status     # server is running
```

### 7-2. 러너 (새 PowerShell 창, 닫지 않는다)

```powershell
cd C:\actions-runner
.\run.cmd          # "Listening for Jobs"
```

### 7-3. 백엔드

```powershell
Start-ScheduledTask -TaskName EduHubBackend
(Invoke-WebRequest -UseBasicParsing http://localhost:8080/api/health).StatusCode   # 200 (기동에 10~20초)
```

### 실패하면

| 메시지 | 할 일 |
|---|---|
| `pg_ctl: 다른 서버가 가동 중인 것 같음` / `another server might be running` | 이미 떠 있다. `status`로 확인 |
| 백엔드 로그(`C:\eduhub-staging\backend\logs\eduhub.log`)에 `Connection to localhost:5432 refused` | 7-1을 먼저 하고 7-3을 다시 |
| `password authentication failed for user "eduhub_staging"` | DB 계정 비밀번호와 GitHub `DB_PASSWORD`가 다르다 → 6절 처음 설정 3의 `ALTER USER` |
| postgres 관리자 비밀번호를 잊었다 | 스테이징 데이터가 필요 없으면: `pg_ctl … stop` → `Remove-Item -Recurse -Force C:\eduhub-staging\pgdata` → 6절 처음 설정 3을 처음부터 (등록한 데이터는 사라진다) |
