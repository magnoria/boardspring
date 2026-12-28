# =============================================================
# 터널 주소 감시를 Windows 작업 스케줄러에 등록하기 (tunnel-watch.ps1)
#   등록: .\deploy\wsl\tunnel-watch-install.ps1
#   해제: .\deploy\wsl\tunnel-watch-install.ps1 -Remove
#   ※ 스크립트를 저장소 밖으로 복사해 실행한다 → 다른 git 브랜치로 바꿔도 계속 돈다.
#     tunnel-watch.ps1 을 고치면 이 스크립트를 다시 실행해야 반영된다.
# =============================================================
param([switch]$Remove)
$ErrorActionPreference = 'Stop'
$name = 'boardspring-tunnel-watch'
if ($Remove) {
  Unregister-ScheduledTask -TaskName $name -Confirm:$false -ErrorAction Stop
  Write-Host "해제했습니다: $name"
  return
}
$folder = "$env:USERPROFILE\vercel-deploy\boardspring-tunnel"
New-Item -ItemType Directory -Force $folder | Out-Null
Copy-Item "$PSScriptRoot\tunnel-watch.ps1" "$folder\tunnel-watch.ps1" -Force

# conhost --headless: 5분마다 검은 창이 깜빡이지 않게 한다
$action = New-ScheduledTaskAction -Execute "$env:SystemRoot\System32\conhost.exe" `
  -Argument "--headless powershell.exe -NoProfile -ExecutionPolicy Bypass -File `"$folder\tunnel-watch.ps1`""
$every5 = New-ScheduledTaskTrigger -Once -At (Get-Date).Date -RepetitionInterval (New-TimeSpan -Minutes 5)
$settings = New-ScheduledTaskSettingsSet -AllowStartIfOnBatteries -DontStopIfGoingOnBatteries -StartWhenAvailable `
  -MultipleInstances IgnoreNew -ExecutionTimeLimit (New-TimeSpan -Minutes 15)
$who = New-ScheduledTaskPrincipal -UserId "$env:USERDOMAIN\$env:USERNAME" -LogonType Interactive -RunLevel Limited
$text = '터널 주소가 바뀌면 boardspring-wsl 을 Vercel 에 다시 배포'
try {
  $logon = New-ScheduledTaskTrigger -AtLogOn -User "$env:USERDOMAIN\$env:USERNAME"
  Register-ScheduledTask -TaskName $name -Action $action -Trigger $logon, $every5 -Settings $settings -Principal $who -Description $text -Force -ErrorAction Stop | Out-Null
  Write-Host "등록했습니다: $name (로그인할 때와 5분마다)"
} catch {
  # 로그인 트리거는 관리자 권한이 필요한 PC 가 있다. 5분 반복만으로도 로그인 뒤 5분 안에 돈다
  Register-ScheduledTask -TaskName $name -Action $action -Trigger $every5 -Settings $settings -Principal $who -Description $text -Force -ErrorAction Stop | Out-Null
  Write-Host "등록했습니다: $name (5분마다. 로그인할 때 바로 실행하는 것은 권한이 없어 뺌)"
}
