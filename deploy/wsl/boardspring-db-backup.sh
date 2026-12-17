#!/usr/bin/env bash
# =============================================================
# DB 자동 백업 스크립트 (timer 가 매일 03:00 에 실행)
#   설치 위치: /usr/local/bin/boardspring-db-backup.sh
#   백업 위치: /var/backups/boardspring-postgres/   (14일 지난 파일은 삭제)
#   회사 서버의 caryo-db-backup 과 같은 역할
#   되살리기 예: sudo -u postgres pg_restore -d boardspring --clean <파일.dump>
# =============================================================
set -euo pipefail

DIR=/var/backups/boardspring-postgres
KEEP_DAYS=14
STAMP=$(date +%Y%m%d_%H%M)

mkdir -p "$DIR"
chown postgres:postgres "$DIR"
chmod 700 "$DIR"

# pg_dump -Fc = 압축된 PostgreSQL 전용 형식 (pg_restore 로 되살림)
sudo -u postgres pg_dump -Fc boardspring > "$DIR/boardspring_$STAMP.dump"
chmod 600 "$DIR/boardspring_$STAMP.dump"

# 오래된 백업 지우기
find "$DIR" -name 'boardspring_*.dump' -mtime +$KEEP_DAYS -delete

echo "백업 완료: $DIR/boardspring_$STAMP.dump ($(du -h "$DIR/boardspring_$STAMP.dump" | cut -f1))"
