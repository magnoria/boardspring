-- =============================================================
-- 2026-12-18 게시글 반응 (👍 ❤️ 😂 😮 😢)
--   post_reactions : 한 사람은 글 하나에 반응 하나만 (UNIQUE(post_id, user_id))
--                    다른 반응을 누르면 같은 줄의 type 만 바뀜
--   글이 지워지면 반응도 같이 지워짐 (ON DELETE CASCADE)
--   API 배포 "전에" 실행 (SQL → API → 화면). 여러 번 실행해도 안전
-- =============================================================
BEGIN;

CREATE TABLE IF NOT EXISTS post_reactions (
    id          BIGSERIAL    PRIMARY KEY,
    post_id     BIGINT       NOT NULL REFERENCES posts(id) ON DELETE CASCADE,
    user_id     BIGINT       NOT NULL REFERENCES users(id),
    type        VARCHAR(10)  NOT NULL
                CONSTRAINT ck_post_reactions_type CHECK (type IN ('LIKE','LOVE','LAUGH','WOW','SAD')),
    created_at  TIMESTAMP(6) NOT NULL,
    CONSTRAINT uk_post_reactions_post_user UNIQUE (post_id, user_id)
);
-- 인기글: "최근 7일 반응" 을 시간으로 거르고 글별로 셈
CREATE INDEX IF NOT EXISTS idx_post_reactions_created ON post_reactions(created_at, post_id);
ALTER TABLE post_reactions OWNER TO boardspring_api;

COMMIT;
