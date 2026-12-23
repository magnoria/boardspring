-- 글 목록의 날짜·조회수, 댓글의 답글
-- 배포한 뒤 한 번 더 실행한다: 배포하는 동안 옛 서버로 쓴 글의 날짜까지 채운다 (여러 번 실행해도 안전)
ALTER TABLE posts ADD COLUMN IF NOT EXISTS created_at TIMESTAMP(6);
ALTER TABLE posts ADD COLUMN IF NOT EXISTS view_count BIGINT NOT NULL DEFAULT 0;
-- 예전 글에는 쓴 날짜가 없으므로 활동 기록에서 찾아 채운다 (기록도 없으면 비워 둠)
UPDATE posts p SET created_at = (
    SELECT min(a.created_at) FROM activity_logs a
    WHERE a.action = 'POST_CREATE' AND a.target_type = 'POST' AND a.target_id = p.id)
WHERE p.created_at IS NULL;

ALTER TABLE comments ADD COLUMN IF NOT EXISTS parent_id BIGINT REFERENCES comments(id);
ALTER TABLE comments ADD COLUMN IF NOT EXISTS deleted BOOLEAN NOT NULL DEFAULT FALSE;
CREATE INDEX IF NOT EXISTS idx_comments_parent ON comments(parent_id);
