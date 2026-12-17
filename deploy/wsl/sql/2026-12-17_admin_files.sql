-- =============================================================
-- 2026-12-17 관리자 전용 파일 보관함
--   파일 "내용"은 서버 폴더(/var/lib/boardspring/files)에, 여기에는 "정보"만 저장
--   stored_name = 디스크에 저장한 무작위 이름(UUID). 원래 이름은 original_name 에만 둔다
--     → 파일 이름으로 ../../ 같은 경로 장난을 칠 수 없음
--   API 배포 "전에" 실행 (회사 순서: SQL → API → 화면). 여러 번 실행해도 안전
-- 실행: wsl -d Ubuntu -u postgres -- psql -d boardspring -f /mnt/c/.../deploy/wsl/sql/2026-12-17_admin_files.sql
-- =============================================================
BEGIN;

CREATE TABLE IF NOT EXISTS admin_files (
    id             BIGSERIAL    PRIMARY KEY,
    original_name  VARCHAR(255) NOT NULL,
    stored_name    VARCHAR(64)  NOT NULL UNIQUE,
    content_type   VARCHAR(150),
    size           BIGINT       NOT NULL,
    memo           VARCHAR(500),
    uploader_id    BIGINT       NOT NULL REFERENCES users(id),
    created_at     TIMESTAMP(6) NOT NULL
);

ALTER TABLE admin_files OWNER TO boardspring_api;

COMMIT;
