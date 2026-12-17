# =============================================================
# Windows(PC)에서 배포할 결과물을 만드는 스크립트
#   1) Spring → build/libs/boardspring-0.0.1-SNAPSHOT.jar
#   2) React  → src/main/reactapp/dist/
# 실행: PowerShell 에서  .\deploy\wsl\build.ps1   (저장소 맨 위 폴더에서)
# =============================================================
$ErrorActionPreference = 'Stop'
$repo = Resolve-Path "$PSScriptRoot\..\.."

Write-Host "== Spring jar 빌드 (테스트 생략)"
Push-Location $repo
.\gradlew.bat clean bootJar -x test
if ($LASTEXITCODE -ne 0) { throw "Spring 빌드 실패" }
Pop-Location

Write-Host "== React 빌드"
Push-Location "$repo\src\main\reactapp"
# --mode wsl → .env.wsl 을 읽음 (VITE_API_BASE_URL 이 빈 값)
#   = 화면과 같은 주소(nginx)로 /api 요청을 보냄
npm install
if ($LASTEXITCODE -ne 0) { throw "npm install 실패" }
npm run build -- --mode wsl
if ($LASTEXITCODE -ne 0) { throw "React 빌드 실패" }
Pop-Location

Get-ChildItem "$repo\build\libs\*.jar" | Format-Table Name, Length
Write-Host "다음: wsl -d Ubuntu -u root -- bash $(('/mnt/' + $repo.Path.Substring(0,1).ToLower() + $repo.Path.Substring(2)).Replace('\','/'))/deploy/wsl/03-deploy.sh"
