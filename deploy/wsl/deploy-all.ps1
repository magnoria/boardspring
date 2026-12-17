# =============================================================
# 한 번에 배포: 빌드 → WSL 서버(API·화면) → Vercel 화면
#   원격(Remote Control)으로 Claude 에게 "배포해줘" 할 때도 이 순서로 실행
#   SQL 이 있는 배포는 이 스크립트 "전에" SQL 을 먼저 실행할 것 (회사 순서: SQL → API → 화면)
# 실행: .\deploy\wsl\deploy-all.ps1
#       .\deploy\wsl\deploy-all.ps1 -SkipVercel   (WSL 만)
# =============================================================
param([switch]$SkipVercel)
$ErrorActionPreference = 'Stop'
$here = $PSScriptRoot
$wslHere = '/mnt/' + ($here.Substring(0,1).ToLower()) + ($here.Substring(2) -replace '\\','/')

Write-Host "==== 1/3 빌드 (jar + React)"
& "$here\build.ps1"
if ($LASTEXITCODE -and $LASTEXITCODE -ne 0) { throw "빌드 실패" }

Write-Host "==== 2/3 WSL 서버 배포"
$ErrorActionPreference = 'Continue'
wsl.exe -d Ubuntu -u root -- bash "$wslHere/03-deploy.sh"
$code = $LASTEXITCODE
$ErrorActionPreference = 'Stop'
if ($code -ne 0) { throw "WSL 배포 실패 (03-deploy.sh 종료 코드 $code)" }

if ($SkipVercel) { Write-Host "Vercel 은 건너뜀"; exit 0 }

Write-Host "==== 3/3 Vercel 화면 배포"
& "$here\vercel-deploy.ps1"
