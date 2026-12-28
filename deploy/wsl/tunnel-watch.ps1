# =============================================================
# 터널 주소가 바뀌면 Vercel 에 자동으로 다시 배포하기
#   Windows 작업 스케줄러가 로그인할 때와 5분마다 실행한다 (tunnel-watch-install.ps1 로 등록)
#
#   1) WSL 에서 지금 터널 주소를 읽는다 (WSL 이 꺼져 있으면 이 명령이 켠다)
#   2) 마지막으로 배포에 성공한 주소와 같으면 끝
#   3) 다르면 배포 폴더의 vercel.json 에서 터널 주소만 바꿔 배포한다
#      - 새로 빌드하지 않는다 → 만들다 만 화면이 올라가지 않는다
#   4) 배포에 성공했을 때만 주소를 기억한다 → 실패하면 다음 번에 저절로 다시 한다
#
#   기록: %USERPROFILE%\vercel-deploy\boardspring-tunnel\watch.log  (변화가 있을 때만 적음)
# =============================================================
param([string]$Root = "$env:USERPROFILE\vercel-deploy")
$ErrorActionPreference = 'Stop'
$site  = 'https://boardspring-wsl.vercel.app'
$stage = "$Root\boardspring-wsl"          # vercel-deploy.ps1 이 채워 둔 배포 폴더
$state = "$Root\boardspring-tunnel"       # 배포 폴더 밖에 둔다 (안에 두면 사이트에 올라간다)
$urlFile = "$state\deployed-url.txt"
$failFile = "$state\failures.json"
$logFile = "$state\watch.log"
$utf8 = New-Object Text.UTF8Encoding($false)
New-Item -ItemType Directory -Force $state | Out-Null

function Write-Log($text) {
  $line = "$(Get-Date -Format 'yyyy-MM-dd HH:mm:ss')  $text"
  Write-Host $line
  $old = @(if (Test-Path $logFile) { [IO.File]::ReadAllLines($logFile, $utf8) | Select-Object -Last 499 })
  [IO.File]::WriteAllLines($logFile, [string[]]($old + $line), $utf8)
}

# 배포가 실패할수록 천천히 다시 한다: 5분, 10분, 20분, 40분, 그 뒤로는 60분마다
function Save-Failure($reason) {
  $count = 1 + $(if ($failure) { [int]$failure.count } else { 0 })
  $wait = [Math]::Min(60, 5 * [Math]::Pow(2, [Math]::Min($count, 5) - 1))
  # 5분마다 도는 작업과 몇 초 어긋나 한 번 더 밀리지 않게 30초를 뺀다
  $next = (Get-Date).AddMinutes($wait).AddSeconds(-30).ToString('o')
  [IO.File]::WriteAllText($failFile, (@{ count = $count; next = $next } | ConvertTo-Json), $utf8)
  Write-Log "실패 $($count)번째: $reason (약 $($wait)분 뒤 다시)"
}

# 직접 하는 배포(vercel-deploy.ps1)와 겹치지 않게 한다
$mutex = New-Object Threading.Mutex($false, 'Local\boardspring-vercel-deploy')
$mine = $false
try {
  try { $mine = $mutex.WaitOne(0) } catch [Threading.AbandonedMutexException] { $mine = $true }
  if (-not $mine) { exit 0 }

  $failure = $null
  if (Test-Path $failFile) {
    try { $failure = [IO.File]::ReadAllText($failFile) | ConvertFrom-Json } catch { $failure = $null }
  }
  if ($failure -and (Get-Date) -lt [datetime]$failure.next) { exit 0 }

  # 프로그램이 stderr 에 글을 쓰면 'Stop' 에서는 오류로 멈추므로 잠시 바꾸고 종료 코드로 판단한다
  $ErrorActionPreference = 'Continue'
  $now = "$(wsl.exe -d Ubuntu -u root -- boardspring-tunnel-url --wait)".Trim()
  $code = $LASTEXITCODE
  $ErrorActionPreference = 'Stop'
  # 터널을 만들지 못하면 로그에 Cloudflare 자체 주소(api.trycloudflare.com)가 남는다. 우리 주소가 아니므로 거절한다
  if ($code -ne 0 -or $now -notmatch '^https://(?!api\.)[a-z0-9-]+\.trycloudflare\.com$') {
    # 읽기는 부담이 없으므로 간격을 늘리지 않고 5분마다 다시 읽는다. 기록은 처음 한 번만 적는다
    if (-not $failure -or -not $failure.unread) { Write-Log '터널 주소를 읽지 못함. 5분마다 다시 읽음' }
    $count = if ($failure) { [int]$failure.count } else { 0 }
    [IO.File]::WriteAllText($failFile, (@{ count = $count; next = (Get-Date).ToString('o'); unread = $true } | ConvertTo-Json), $utf8)
    exit 1
  }

  $last = if (Test-Path $urlFile) { [IO.File]::ReadAllText($urlFile).Trim() } else { '' }
  if ($now -eq $last) {
    if ($failure) { Remove-Item $failFile; Write-Log '터널 주소를 다시 읽음. 배포된 주소와 같음' }
    exit 0
  }

  if (-not (Test-Path "$stage\index.html") -or -not (Test-Path "$stage\vercel.json") -or -not (Test-Path "$stage\.vercel\project.json")) {
    Save-Failure '배포 폴더가 비어 있음. vercel-deploy.ps1 을 먼저 실행해야 함'; exit 1
  }
  $config = [IO.File]::ReadAllText("$stage\vercel.json") | ConvertFrom-Json
  $rule = @($config.rewrites | Where-Object { $_.source -eq '/api/:path*' })
  if ($rule.Count -ne 1) { Save-Failure 'vercel.json 에서 /api 규칙을 찾지 못함'; exit 1 }
  $rule[0].destination = "$now/api/:path*"
  [IO.File]::WriteAllText("$stage\vercel.json", ($config | ConvertTo-Json -Depth 5), $utf8)

  Write-Log "주소가 바뀜: $(if ($last) { $last } else { '(기록 없음)' }) -> $now. 배포 시작"
  $ErrorActionPreference = 'Continue'
  $output = npx.cmd --yes vercel@latest deploy --cwd $stage --prod --yes 2>&1 | ForEach-Object { "$_" }
  $code = $LASTEXITCODE
  $ErrorActionPreference = 'Stop'
  if ($code -ne 0) {
    $why = if ("$output" -match 'credentials|log ?in|token') { 'Vercel 로그인이 풀린 것 같음. npx vercel@latest login 을 실행해야 함' } else { "Vercel 배포 실패 (종료 코드 $code)" }
    Save-Failure $why; exit 1
  }
  [IO.File]::WriteAllText($urlFile, $now, $utf8)      # 성공한 뒤에만 기억한다
  if (Test-Path $failFile) { Remove-Item $failFile }

  # 사이트를 거쳐 우리 API 까지 닿는지 확인한다. 새 주소가 퍼지는 동안은 됐다 안 됐다 하므로
  # 한 번 200 이 아니라 20번 연속 200 이어야 완료로 본다 (최대 90번, 약 3~4분)
  $status = 0; $good = 0; $bad = 0
  for ($i = 0; $i -lt 90 -and $good -lt 20; $i++) {
    if ($i) { Start-Sleep -Seconds 2 }
    try { $status = [int](Invoke-WebRequest "$site/api/notices" -UseBasicParsing -TimeoutSec 10).StatusCode }
    catch { $status = if ($_.Exception.Response) { [int]$_.Exception.Response.StatusCode } else { 0 } }
    if ($status -eq 200) { $good++ } else { $good = 0; $bad++; $why = $status }
  }
  if ($good -ge 20) { Write-Log "배포 완료. 사이트의 API 가 20번 연속 200 (그 전 실패 $($bad)번)" }
  else { Write-Log "배포는 됐지만 사이트의 API 가 불안정함 (실패 $($bad)번, 마지막 오류 $why). 계속되면 WSL 의 서비스를 확인해야 함" }
} catch {
  Save-Failure "예상하지 못한 오류: $($_.Exception.Message)"; exit 1
} finally {
  if ($mine) { $mutex.ReleaseMutex() }
  $mutex.Dispose()
}
