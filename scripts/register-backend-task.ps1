# scripts/register-backend-task.ps1 — 스테이징 PC에서 사람이 한 번만 실행: 백엔드를 실행할 작업 스케줄러 작업을 등록한다
# 방법 A (러너를 서비스로 실행할 때, 관리자 PowerShell):
#   powershell -ExecutionPolicy Bypass -File .\scripts\register-backend-task.ps1 -Root C:\eduhub-staging\backend -User <러너 서비스 계정>
#   PC가 켜지면 자동으로 시작하고, 죽으면 1분 뒤 다시 시작한다. 등록할 때 그 계정의 비밀번호를 묻는다.
# 방법 B (러너를 run.cmd로 띄울 때, 비밀번호 없이, 관리자 권한 불필요):
#   powershell -ExecutionPolicy Bypass -File .\scripts\register-backend-task.ps1 -Root C:\eduhub-staging\backend -Interactive
#   지금 로그인한 계정으로, 로그인해 있는 동안에만 실행된다 (로그인할 때 시작). run.cmd 러너와 같은 계정이라 멈추고 켤 수 있다.
# 배포 스크립트는 이 작업을 멈추고(Stop) 켠다(Start).
# 메시지는 영어로 쓴다 (Windows PowerShell 5.1이 BOM 없는 파일의 한글 문자열을 깨뜨릴 수 있다).
param(
    [string]$Root = (Join-Path $PSScriptRoot '..\run\backend'),
    [string]$TaskName = 'EduHubBackend',
    [string]$JavaExe = (Get-Command java.exe).Source,      # JDK 21 이상의 java.exe. PATH의 java가 21 미만이면 직접 지정한다
    [string]$SpringProfile = 'staging',
    [string]$User,                                          # 방법 A: self-hosted runner 서비스와 같은 계정
    [switch]$Interactive                                    # 방법 B: 비밀번호 없이 지금 로그인한 계정으로
)
$ErrorActionPreference = 'Stop'
if (-not $Interactive -and -not $User) { throw 'Pass -User <runner service account> (method A) or -Interactive (method B, no password)' }

# jar는 Java 21로 빌드된다. 시스템 PATH의 java가 더 낮으면(예: Java 11) 작업이 떠도 백엔드가 곧바로 죽으므로 등록 전에 막는다.
# java -version 첫 줄: 'openjdk version "21.0.13"' 또는 'java version "1.8.0_202"'(1.x는 두 번째 숫자가 주 버전)
$verLine = (cmd /c "`"$JavaExe`" -version 2>&1" | Select-Object -First 1)
if ($verLine -notmatch 'version "(\d+)(?:\.(\d+))?') { throw "Cannot read the Java version of ${JavaExe}: $verLine" }
$major = if ($Matches[1] -eq '1') { [int]$Matches[2] } else { [int]$Matches[1] }
if ($major -lt 21) {
    throw "Java $major at $JavaExe is too old (21+ needed). Pass -JavaExe <JDK 21 path>\bin\java.exe"
}
Write-Host "Java $major : $JavaExe"

$Root = (New-Item -ItemType Directory -Force -Path $Root).FullName
New-Item -ItemType Directory -Force -Path (Join-Path $Root 'releases'), (Join-Path $Root 'logs'), (Join-Path $Root 'config') | Out-Null

$argLine = "-jar `"$Root\current.jar`" --spring.profiles.active=$SpringProfile --logging.file.name=`"$Root\logs\eduhub.log`""
$action = New-ScheduledTaskAction -Execute $JavaExe -Argument $argLine -WorkingDirectory $Root
$settings = New-ScheduledTaskSettingsSet -ExecutionTimeLimit ([TimeSpan]::Zero) -MultipleInstances IgnoreNew `
    -RestartCount 3 -RestartInterval (New-TimeSpan -Minutes 1)
if ($Interactive) {
    # 비밀번호를 저장하지 않는 대신 로그인해 있는 동안에만 실행된다. 그래서 트리거도 "로그인할 때"
    $me = "$env:USERDOMAIN\$env:USERNAME"
    $trigger = New-ScheduledTaskTrigger -AtLogOn -User $me
    $principal = New-ScheduledTaskPrincipal -UserId $me -LogonType Interactive -RunLevel Limited
    Register-ScheduledTask -TaskName $TaskName -Action $action -Trigger $trigger -Settings $settings `
        -Principal $principal -Force | Out-Null
    Write-Host "Mode: interactive (no password). Runs as $me only while logged on."
} else {
    $trigger = New-ScheduledTaskTrigger -AtStartup
    $cred = Get-Credential -UserName $User -Message "Password of the account that runs the task ($User)"
    Register-ScheduledTask -TaskName $TaskName -Action $action -Trigger $trigger -Settings $settings `
        -User $cred.UserName -Password $cred.GetNetworkCredential().Password -RunLevel Limited -Force | Out-Null
}
Write-Host "Registered task '$TaskName': $JavaExe $argLine (working dir $Root)"
Write-Host "No jar yet. Deploy the first version with deploy-backend.ps1 -Jar ... (or the Deploy backend workflow)."
