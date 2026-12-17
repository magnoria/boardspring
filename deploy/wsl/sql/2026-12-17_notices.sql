-- =============================================================
-- 2026-12-17 공지사항을 DB 로 (관리자가 화면에서 작성·수정)
--   전에는 NoticePage.jsx 에 글이 코드로 박혀 있었음 → 그 내용을 첫 공지로 옮김
--   API 배포 "전에" 실행 (회사 순서: SQL → API → 화면)
--   여러 번 실행해도 안전 (IF NOT EXISTS, 비어 있을 때만 첫 공지 넣기)
-- 실행: wsl -d Ubuntu -u postgres -- psql -d boardspring -f /mnt/c/.../deploy/wsl/sql/2026-12-17_notices.sql
-- =============================================================
BEGIN;

CREATE TABLE IF NOT EXISTS notices (
    id          BIGSERIAL    PRIMARY KEY,
    title       VARCHAR(200) NOT NULL,
    content     TEXT         NOT NULL,
    author_id   BIGINT       NOT NULL REFERENCES users(id),
    created_at  TIMESTAMP(6) NOT NULL,
    updated_at  TIMESTAMP(6) NOT NULL
);

-- 테이블 주인을 API 계정으로 (API 가 이 계정으로 접속해 읽고 씀)
ALTER TABLE notices OWNER TO boardspring_api;

-- 기존 공지 옮기기: 첫 번째 관리자를 작성자로
INSERT INTO notices (title, content, author_id, created_at, updated_at)
SELECT '작동방식 공지 및 안내',
       E'이 게시판은 React + Spring Boot + PostgreSQL 로 만든 포트폴리오 프로젝트입니다.\n\n'
       || E'[작동 방식]\n프론트엔드는 Vercel, 백엔드는 개인 컴퓨터(WSL 서버)로 배포되어 있습니다.\n\n'
       || E'[프로젝트 링크]\n🚀 GitHub 저장소: https://github.com/magnoria/boardspring',
       u.id, now(), now()
FROM (SELECT id FROM users WHERE role = 'ADMIN' ORDER BY id LIMIT 1) u
WHERE NOT EXISTS (SELECT 1 FROM notices);

COMMIT;

SELECT id, title, author_id, created_at FROM notices ORDER BY id;
