# =============================================================
# 05. React 화면을 Vercel 연습용 프로젝트(boardspring-wsl)에 올리기
#   - 화면: Vercel  /  API·DB: 내 PC 의 WSL (Cloudflare 터널로 연결)
#   - 기존 운영 프로젝트 boardspring(master 자동 배포)은 건드리지 않음
#
#   하는 일
#   1) WSL 에서 지금 터널 주소를 읽어 옴
#   2) 저장소 "밖" 폴더(%USERPROFILE%\vercel-deploy\boardspring-wsl)에 React dist 만 복사
#   3) vercel.json 생성: /api/* → 터널 주소 로 넘기기 (rewrite)
#                        그 밖의 주소 → index.html (React 라우터용)
#   4) Vercel CLI 로 production 배포
#   5) 자체 점검: 화면은 200, 저장소 파일(build.gradle 등)은 404 여야 통과
#
#   ※ 2026-12-17 사고: 배포 폴더가 git 저장소(boardspring) 안에 있으면 Vercel CLI 가
#     저장소 "전체"를 올려 버려서, 비밀번호가 든 설정 파일까지 공개됐다 (설명서 11-8).
#     그래서 배포 폴더를 반드시 저장소 밖에 두고, 올린 뒤 직접 확인한다.
#
#   먼저: .\deploy\wsl\build.ps1   (dist 만들기)
#   처음 한 번: npx vercel@latest login   (브라우저에서 내 계정으로 로그인)
#   실행: .\deploy\wsl\vercel-deploy.ps1
#   터널 주소가 바뀌면(서비스 재시작·PC 재부팅) 이 스크립트를 다시 실행
# =============================================================
$ErrorActionPreference = 'Stop'
$repo  = Resolve-Path "$PSScriptRoot\..\.."
$dist  = "$repo\src\main\reactapp\dist"
$site  = 'https://boardspring-wsl.vercel.app'
# 폴더 이름 = Vercel 프로젝트 이름. 저장소 밖에 둔다!
$stage = "$env:USERPROFILE\vercel-deploy\boardspring-wsl"

if (-not (Test-Path "$dist\index.html")) { throw "dist 가 없습니다. 먼저 build.ps1 을 실행하세요." }

# 터널 주소 감시(tunnel-watch.ps1)가 같은 폴더를 동시에 배포하지 않게 한다 (이 창이 끝나면 저절로 풀림)
$mutex = New-Object Threading.Mutex($false, 'Local\boardspring-vercel-deploy')
try { $mine = $mutex.WaitOne([TimeSpan]::FromMinutes(5)) } catch [Threading.AbandonedMutexException] { $mine = $true }
if (-not $mine) { throw "자동 배포가 아직 끝나지 않았습니다. 잠시 뒤 다시 실행하세요." }
try {

Write-Host "== 1) 터널 주소 읽기"
# WSL 이 꺼져 있었다면 이 명령으로 켜지면서 터널도 새로 시작됨 → 새 주소가 나올 때까지 기다림
$tunnel = "$(wsl.exe -d Ubuntu -u root -- boardspring-tunnel-url --wait)".Trim()
if ($LASTEXITCODE -ne 0 -or $tunnel -notmatch '^https://(?!api\.)[a-z0-9-]+\.trycloudflare\.com$') { throw "터널 주소를 못 찾았습니다. WSL 에서 systemctl status boardspring-tunnel 확인" }
Write-Host "   $tunnel"

Write-Host "== 2) 배포 폴더 준비: $stage"
New-Item -ItemType Directory -Force $stage | Out-Null
# 안전장치: 배포 폴더가 git 저장소 안이면 중단 (저장소 전체가 올라가는 사고 방지)
#   git 은 "저장소 아님"을 stderr 로 알려 주는데, PowerShell 5.1 은 'Stop' 설정에서 이것도 오류로 멈춤
#   → 이 한 줄만 'Continue' 로 실행하고 종료 코드(0 = 저장소 안)로 판단
$ErrorActionPreference = 'Continue'
git -C $stage rev-parse --show-toplevel *> $null
$inRepo = ($LASTEXITCODE -eq 0)
$ErrorActionPreference = 'Stop'
if ($inRepo) { throw "배포 폴더가 git 저장소 안에 있습니다. 저장소 밖으로 옮기세요: $stage" }
# .vercel (어느 프로젝트에 연결됐는지 기록) 은 남기고 나머지만 새로 채움
# vercel.json 을 맨 먼저 지우고 맨 나중에 쓴다 → 중간에 멈추면 이 파일이 없어서, 감시 스크립트가 덜 채워진 폴더를 배포하지 않는다
if (Test-Path "$stage\vercel.json") { Remove-Item "$stage\vercel.json" -Force }
Get-ChildItem $stage -Force | Where-Object Name -ne '.vercel' | Remove-Item -Recurse -Force
Copy-Item "$dist\*" $stage -Recurse

Write-Host "== 3) vercel.json 작성"
$config = [ordered]@{
  rewrites = @(
    [ordered]@{ source = '/api/:path*'; destination = "$tunnel/api/:path*" },
    [ordered]@{ source = '/(.*)';       destination = '/index.html' }
  )
}
# BOM 없는 UTF-8 로 저장 (Vercel 이 읽는 JSON)
[IO.File]::WriteAllText("$stage\vercel.json", ($config | ConvertTo-Json -Depth 5), (New-Object Text.UTF8Encoding($false)))
Get-Content "$stage\vercel.json"

Write-Host "== 올릴 파일 목록 (이것만 올라가야 정상)"
Get-ChildItem $stage -Recurse -File | Where-Object FullName -notlike "*\.vercel\*" |
  ForEach-Object { '   ' + $_.FullName.Substring($stage.Length + 1) }

Write-Host "== 4) Vercel 배포 (production)"
# --cwd 로 배포 폴더 안에서 실행 → 이 폴더만 프로젝트로 인식
npx --yes vercel@latest deploy --cwd $stage --prod --yes
if ($LASTEXITCODE -ne 0) { throw "Vercel 배포 실패" }
# 감시 스크립트가 같은 주소를 또 배포하지 않게, 배포에 성공한 주소를 적어 둔다
$watch = "$env:USERPROFILE\vercel-deploy\boardspring-tunnel"
New-Item -ItemType Directory -Force $watch | Out-Null
[IO.File]::WriteAllText("$watch\deployed-url.txt", $tunnel, (New-Object Text.UTF8Encoding($false)))
Remove-Item "$watch\failures.json" -ErrorAction SilentlyContinue

Write-Host "== 5) 자체 점검"
Start-Sleep -Seconds 3
function Get-Code($path) {
  try { (Invoke-WebRequest "$site$path" -UseBasicParsing -Method Head -TimeoutSec 20).StatusCode }
  catch { if ($_.Exception.Response) { [int]$_.Exception.Response.StatusCode } else { 0 } }
}
# 주의: vercel.json 의 "/(.*) → /index.html" 때문에 없는 주소도 200 + React 화면(index.html)이 온다.
#   그래서 상태 코드가 아니라 "내용"으로 판단: React 화면(<!doctype html)이면 정상, 다른 내용이면 노출
function Test-Leak($path) {
  try { $body = (Invoke-WebRequest "$site$path" -UseBasicParsing -TimeoutSec 20).Content } catch { return $false }
  return -not ($body.TrimStart() -match '^<!doctype html')
}
$home200 = Get-Code '/'
$leak    = @('/build.gradle', '/src/main/resources/application.properties', '/deploy/wsl/README.md') |
           Where-Object { Test-Leak $_ }
Write-Host "   화면 / : $home200"
if ($home200 -eq 503) { Write-Host "   503 = 프로젝트가 일시정지(pause) 상태입니다. Vercel 대시보드에서 Resume 하세요." }
if ($leak) {
  Write-Host "   !! 저장소 파일이 공개되어 있습니다: $($leak -join ', ')" -ForegroundColor Red
  Write-Host "   !! 즉시 Vercel 대시보드 > boardspring-wsl > Settings 에서 Pause 하세요." -ForegroundColor Red
  exit 1
}
Write-Host "   저장소 파일 노출 없음 (정상)"
Write-Host "완료: $site"

} finally { $mutex.ReleaseMutex(); $mutex.Dispose() }
