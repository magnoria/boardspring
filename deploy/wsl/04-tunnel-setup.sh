#!/usr/bin/env bash
# =============================================================
# 04. Cloudflare 빠른 터널 설치 (처음 한 번)
#   - cloudflared: 내 PC(WSL) → Cloudflare 로 "밖으로 나가는" 연결을 열어 두는 프로그램
#     인터넷의 https 요청이 이 연결을 타고 들어와 WSL 의 nginx(80)에 도착한다
#     → 공유기 포트포워딩·공인 IP·인증서 없이 https 주소가 생김
#   - 빠른 터널(trycloudflare.com): 계정 없이 사용, 대신 켤 때마다 주소가 바뀜
# 실행: wsl -d Ubuntu -u root -- bash /mnt/c/.../deploy/wsl/04-tunnel-setup.sh
# =============================================================
set -euo pipefail
HERE=$(cd "$(dirname "$0")" && pwd)

# 1) Cloudflare 공식 apt 저장소 등록 → apt 로 설치 (업데이트도 apt 로 받음)
if ! command -v cloudflared >/dev/null; then
  install -d -m 755 /usr/share/keyrings
  curl -fsSL https://pkg.cloudflare.com/cloudflare-public-v2.gpg -o /usr/share/keyrings/cloudflare-public-v2.gpg
  echo 'deb [signed-by=/usr/share/keyrings/cloudflare-public-v2.gpg] https://pkg.cloudflare.com/cloudflared any main' \
    > /etc/apt/sources.list.d/cloudflared.list
  apt-get update -qq
  apt-get install -y -qq cloudflared
fi
cloudflared --version

# 2) 터널을 서비스로 등록 (API 서비스와 같은 방식으로 관리)
install -m 644 "$HERE/boardspring-tunnel.service" /etc/systemd/system/boardspring-tunnel.service
install -m 755 "$HERE/tunnel-url.sh" /usr/local/bin/boardspring-tunnel-url
systemctl daemon-reload
systemctl enable boardspring-tunnel
systemctl restart boardspring-tunnel

# 3) 주소가 나올 때까지 기다렸다가 보여 주기
boardspring-tunnel-url --wait
