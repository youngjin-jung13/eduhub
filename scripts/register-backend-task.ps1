# scripts/register-backend-task.ps1 — 스테이징 PC에서 사람이 한 번만 실행: 백엔드를 실행할 작업 스케줄러 작업을 등록한다
# 관리자 PowerShell에서:
#   powershell -ExecutionPolicy Bypass -File .\scripts\register-backend-task.ps1 -Root C:\eduhub-staging\backend -User <러너 서비스 계정>
# PC가 켜지면 자동으로 시작하고, 죽으면 1분 뒤 다시 시작한다. 배포 스크립트는 이 작업을 멈추고(Stop) 켠다(Start).
# 메시지는 영어로 쓴다 (Windows PowerShell 5.1이 BOM 없는 파일의 한글 문자열을 깨뜨릴 수 있다).
param(
    [string]$Root = (Join-Path $PSScriptRoot '..\run\backend'),
    [string]$TaskName = 'EduHubBackend',
    [string]$JavaExe = (Get-Command java.exe).Source,      # JDK 21 이상의 java.exe
    [string]$SpringProfile = 'staging',
    [Parameter(Mandatory = $true)][string]$User             # self-hosted runner 서비스와 같은 계정을 권장
)
$ErrorActionPreference = 'Stop'
$Root = (New-Item -ItemType Directory -Force -Path $Root).FullName
New-Item -ItemType Directory -Force -Path (Join-Path $Root 'releases'), (Join-Path $Root 'logs'), (Join-Path $Root 'config') | Out-Null

$argLine = "-jar `"$Root\current.jar`" --spring.profiles.active=$SpringProfile --logging.file.name=`"$Root\logs\eduhub.log`""
$action = New-ScheduledTaskAction -Execute $JavaExe -Argument $argLine -WorkingDirectory $Root
$trigger = New-ScheduledTaskTrigger -AtStartup
$settings = New-ScheduledTaskSettingsSet -ExecutionTimeLimit ([TimeSpan]::Zero) -MultipleInstances IgnoreNew `
    -RestartCount 3 -RestartInterval (New-TimeSpan -Minutes 1)
$cred = Get-Credential -UserName $User -Message "Password of the account that runs the task ($User)"
Register-ScheduledTask -TaskName $TaskName -Action $action -Trigger $trigger -Settings $settings `
    -User $cred.UserName -Password $cred.GetNetworkCredential().Password -RunLevel Limited -Force | Out-Null
Write-Host "Registered task '$TaskName': $JavaExe $argLine (working dir $Root)"
Write-Host "No jar yet. Deploy the first version with deploy-backend.ps1 -Jar ... (or the Deploy backend workflow)."
