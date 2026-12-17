#!/usr/bin/env bash
# =============================================================
# 지금 켜져 있는 빠른 터널 주소를 로그에서 찾아 출력
#   설치 위치: /usr/local/bin/boardspring-tunnel-url
#   cloudflared 는 시작할 때 로그에 https://xxxx.trycloudflare.com 을 한 번 적는다
#   --wait : 주소가 나올 때까지 최대 60초 기다림
# =============================================================
set -uo pipefail

find_url() {
  # 이번에 서비스가 켜진 시각 이후의 로그만 본다 (예전 주소를 잘못 고르지 않도록)
  since=$(systemctl show -p ActiveEnterTimestamp --value boardspring-tunnel)
  [ -n "$since" ] || return 1
  journalctl -u boardspring-tunnel --since "$since" --no-pager -o cat 2>/dev/null \
    | grep -o 'https://[a-z0-9-]*\.trycloudflare\.com' | tail -1
}

url=$(find_url)
if [ -z "$url" ] && [ "${1:-}" = "--wait" ]; then
  for i in $(seq 1 30); do sleep 2; url=$(find_url); [ -n "$url" ] && break; done
fi

if [ -z "$url" ]; then
  echo "터널 주소를 찾지 못했습니다. 상태: systemctl status boardspring-tunnel" >&2
  exit 1
fi
echo "$url"
