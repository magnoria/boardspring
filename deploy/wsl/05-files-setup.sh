#!/usr/bin/env bash
# =============================================================
# 05. 관리자 파일 보관함 준비 (한 번만, 여러 번 실행해도 안전)
#   ① 저장 폴더 /var/lib/boardspring/files  — API 계정(magnoria)만 읽기·쓰기 (700)
#      nginx 가 직접 내보내지 않음 → 반드시 API(관리자 확인)를 거쳐야 받을 수 있음
#   ② nginx 설정 다시 설치 (파일 업로드 경로만 50MB 허용)
#   ③ 백업 스크립트 다시 설치 (DB + 파일 폴더)
# 실행: wsl -d Ubuntu -u root -- bash /mnt/c/.../deploy/wsl/05-files-setup.sh
# =============================================================
set -euo pipefail

HERE=$(cd "$(dirname "$0")" && pwd)
APP_USER="${APP_USER:-magnoria}"
DIR=/var/lib/boardspring/files

echo "== ① 저장 폴더: $DIR"
install -d -o root -g root -m 755 /var/lib/boardspring
install -d -o "$APP_USER" -g "$APP_USER" -m 700 "$DIR"
ls -ld "$DIR"

echo "== ② nginx 설정"
install -m 644 "$HERE/boardspring-nginx.conf" /etc/nginx/sites-available/boardspring
nginx -t
systemctl reload nginx

echo "== ③ 백업 스크립트"
install -m 755 "$HERE/boardspring-db-backup.sh" /usr/local/bin/boardspring-db-backup.sh

echo "== 완료"
