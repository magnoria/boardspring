-- 관리자가 내린 공유 노트 (API 배포 전에 실행, 여러 번 실행해도 안전)
-- blocked_at 이 있으면 주인도 다시 공유할 수 없다. 노트 내용은 그대로 남는다
ALTER TABLE member_notes ADD COLUMN IF NOT EXISTS blocked_at TIMESTAMP(6) WITH TIME ZONE;
ALTER TABLE member_notes ADD COLUMN IF NOT EXISTS block_reason VARCHAR(100);
-- 내린 때의 제목. 그 뒤 주인이 비공개로 바꾼 제목은 관리자에게 보이지 않게
ALTER TABLE member_notes ADD COLUMN IF NOT EXISTS blocked_title VARCHAR(120);
