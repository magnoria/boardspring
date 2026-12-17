#!/usr/bin/env bash
# =============================================================
# 01. DB 준비 (처음 한 번만 실행)
#   - DB 이름: boardspring
#   - API 전용 DB 계정: boardspring_api  (회사의 caryo_api 와 같은 역할)
#   - 비밀번호·JWT 비밀키는 무작위로 만들어 /etc/boardspring/boardspring.env 에만 저장
#     (git 에는 절대 올라가지 않음)
# 실행: wsl -d Ubuntu -u root -- bash /mnt/c/.../deploy/wsl/01-db-setup.sh
# =============================================================
set -euo pipefail

APP_USER="${APP_USER:-magnoria}"       # API 를 실행할 리눅스 계정
ENV_DIR=/etc/boardspring
ENV_FILE=$ENV_DIR/boardspring.env

if [ -f "$ENV_FILE" ]; then
  echo "이미 $ENV_FILE 이 있습니다. 비밀번호를 새로 만들지 않고 끝냅니다."
  exit 0
fi

# 1) 무작위 비밀번호·비밀키 만들기 (화면에 출력하지 않음)
DB_PASS=$(openssl rand -hex 24)
JWT_SECRET=$(openssl rand -hex 48)

# 2) DB 계정과 DB 만들기 (postgres 관리자 계정으로 실행)
sudo -u postgres psql -v ON_ERROR_STOP=1 <<SQL
CREATE ROLE boardspring_api LOGIN PASSWORD '${DB_PASS}';
CREATE DATABASE boardspring OWNER boardspring_api ENCODING 'UTF8';
SQL

# 3) 비밀값 파일 만들기: root 와 APP_USER 그룹만 읽을 수 있게 (640)
mkdir -p "$ENV_DIR"
cat > "$ENV_FILE" <<ENV
SPRING_PROFILES_ACTIVE=prod
DB_URL=jdbc:postgresql://127.0.0.1:5432/boardspring
DB_USERNAME=boardspring_api
DB_PASSWORD=${DB_PASS}
JWT_SECRET=${JWT_SECRET}
ENV
chown root:"$APP_USER" "$ENV_FILE"
chmod 640 "$ENV_FILE"

echo "완료: DB boardspring / 계정 boardspring_api / 비밀값 파일 $ENV_FILE"
ls -l "$ENV_FILE"
