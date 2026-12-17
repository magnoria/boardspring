#!/usr/bin/env bash
# =============================================================
# 02. 서버 설정 설치 (처음 한 번, 또는 설정 파일을 고쳤을 때)
#   - API 폴더, 사이트 폴더 만들기
#   - systemd 서비스(API, 백업) 등록
#   - nginx 사이트 설정 적용
# 실행: wsl -d Ubuntu -u root -- bash /mnt/c/.../deploy/wsl/02-server-setup.sh
# =============================================================
set -euo pipefail

HERE=$(cd "$(dirname "$0")" && pwd)
APP_USER="${APP_USER:-magnoria}"
APP_HOME=/home/$APP_USER/boardspring-api
WEB_ROOT=/var/www/boardspring

# 1) 폴더 준비
install -d -o "$APP_USER" -g "$APP_USER" -m 755 "$APP_HOME"
install -d -m 755 "$WEB_ROOT"

# 2) API 서비스 등록 (파일 복사 → systemd 에 다시 읽으라고 알림 → 부팅 시 자동 실행 켜기)
install -m 644 "$HERE/boardspring-api.service" /etc/systemd/system/boardspring-api.service

# 3) 백업 스크립트 + 서비스 + 타이머 등록
install -m 755 "$HERE/boardspring-db-backup.sh"      /usr/local/bin/boardspring-db-backup.sh
install -m 644 "$HERE/boardspring-db-backup.service" /etc/systemd/system/boardspring-db-backup.service
install -m 644 "$HERE/boardspring-db-backup.timer"   /etc/systemd/system/boardspring-db-backup.timer

systemctl daemon-reload
systemctl enable boardspring-api.service
systemctl enable --now boardspring-db-backup.timer

# 4) nginx: 기본 사이트 끄고 boardspring 사이트 켜기
install -m 644 "$HERE/boardspring-nginx.conf" /etc/nginx/sites-available/boardspring
ln -sf /etc/nginx/sites-available/boardspring /etc/nginx/sites-enabled/boardspring
rm -f /etc/nginx/sites-enabled/default

# 문법 검사를 통과해야만 적용 (회사 가이드: nginx -t 먼저)
nginx -t
systemctl reload nginx

echo "서버 설정 완료"
systemctl is-enabled boardspring-api boardspring-db-backup.timer
