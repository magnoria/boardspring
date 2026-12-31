# =============================================================
# Windows(PC)에서 배포할 결과물을 만드는 스크립트
#   1) 화면 테스트, 서버 테스트 (하나라도 실패하면 멈춤)
#   2) Spring → build/libs/boardspring-0.0.1-SNAPSHOT.jar
#   3) React  → src/main/reactapp/dist/
# 실행: PowerShell 에서  .\deploy\wsl\build.ps1   (저장소 맨 위 폴더에서)
# =============================================================
$ErrorActionPreference = 'Stop'
$repo = Resolve-Path "$PSScriptRoot\..\.."

# 테스트가 하나라도 실패하면 여기서 멈춘다 → deploy-all.ps1 도 멈춰서 서버와 Vercel 은 그대로 남는다
#   몇 초면 끝나는 화면 테스트를 먼저 한다
Push-Location "$repo\src\main\reactapp"
try {
  npm install
  if ($LASTEXITCODE -ne 0) { throw "npm install 실패" }
  Write-Host "== 화면 테스트"
  npm test
  if ($LASTEXITCODE -ne 0) { throw "화면 테스트 실패. 위에서 expected(기대값)와 actual(실제값)을 찾아보세요." }
} finally { Pop-Location }

Write-Host "== 서버 테스트 (2~4분)"
Push-Location $repo
try {
  # 한 명령에 함께 적으면 Gradle 이 테스트가 끝나기 전에 jar 를 만들 수 있다
  # → 따로 실행해서, 테스트에 실패하면 jar 가 아예 없게 한다 (03-deploy.sh 만 실행해도 올라가지 않음)
  .\gradlew.bat clean test
  if ($LASTEXITCODE -ne 0) { throw "서버 테스트 실패. 결과: $repo\build\reports\tests\test\index.html" }
  Write-Host "== Spring jar 빌드"
  .\gradlew.bat bootJar
  if ($LASTEXITCODE -ne 0) { throw "Spring 빌드 실패" }
} finally { Pop-Location }

Write-Host "== React 빌드"
Push-Location "$repo\src\main\reactapp"
try {
  # --mode wsl → .env.wsl 을 읽음 (VITE_API_BASE_URL 이 빈 값)
  #   = 화면과 같은 주소(nginx)로 /api 요청을 보냄
  npm run build -- --mode wsl
  if ($LASTEXITCODE -ne 0) { throw "React 빌드 실패" }
} finally { Pop-Location }

Get-ChildItem "$repo\build\libs\*.jar" | Format-Table Name, Length
Write-Host "다음: wsl -d Ubuntu -u root -- bash $(('/mnt/' + $repo.Path.Substring(0,1).ToLower() + $repo.Path.Substring(2)).Replace('\','/'))/deploy/wsl/03-deploy.sh"
