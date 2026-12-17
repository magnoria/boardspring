-- =============================================================
-- 2026-12-18 댓글 + 활동 기록
--   comments      : 게시글 댓글. 글이 지워지면 댓글도 같이 지워짐 (ON DELETE CASCADE)
--   activity_logs : 누가·언제·무엇을 했는지 (회원 활동 USER / 관리자 활동 ADMIN)
--                   actor_name 은 그 시점 이름을 복사해 둠 (나중에 이름이 바뀌어도 기록은 그대로)
--   API 배포 "전에" 실행 (회사 순서: SQL → API → 화면). 여러 번 실행해도 안전
-- 실행: wsl -d Ubuntu -u root -- bash -c "sudo -u postgres psql -d boardspring -v ON_ERROR_STOP=1 < /mnt/c/.../deploy/wsl/sql/2026-12-18_comments_activity_logs.sql"
-- =============================================================
BEGIN;

CREATE TABLE IF NOT EXISTS comments (
    id          BIGSERIAL     PRIMARY KEY,
    post_id     BIGINT        NOT NULL REFERENCES posts(id) ON DELETE CASCADE,
    user_id     BIGINT        NOT NULL REFERENCES users(id),
    content     VARCHAR(1000) NOT NULL,
    created_at  TIMESTAMP(6)  NOT NULL,
    updated_at  TIMESTAMP(6)  NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_comments_post ON comments(post_id, id);
ALTER TABLE comments OWNER TO boardspring_api;

CREATE TABLE IF NOT EXISTS activity_logs (
    id           BIGSERIAL    PRIMARY KEY,
    category     VARCHAR(10)  NOT NULL,          -- USER / ADMIN
    action       VARCHAR(40)  NOT NULL,          -- LOGIN, POST_CREATE, USER_APPROVE ...
    actor_id     BIGINT,                         -- 로그인 실패처럼 누군지 모를 때는 비어 있음
    actor_name   VARCHAR(100),
    target_type  VARCHAR(20),                    -- POST, COMMENT, USER, NOTICE, FILE
    target_id    BIGINT,
    detail       VARCHAR(500),
    ip           VARCHAR(64),
    created_at   TIMESTAMP(6) NOT NULL
);
CREATE INDEX IF NOT EXISTS idx_activity_category ON activity_logs(category, id DESC);
CREATE INDEX IF NOT EXISTS idx_activity_actor    ON activity_logs(actor_id, id DESC);
ALTER TABLE activity_logs OWNER TO boardspring_api;

COMMIT;
