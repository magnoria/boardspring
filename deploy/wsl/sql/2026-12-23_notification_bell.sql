-- 일정 알림: 일정 하나로 여러 회원에게 알리므로 중복 방지 기준에 받는 사람을 더하고, 제목 같은 설명을 함께 저장한다
ALTER TABLE notifications ADD COLUMN IF NOT EXISTS detail VARCHAR(200);
ALTER TABLE notifications DROP CONSTRAINT IF EXISTS uk_notifications_type_source;
ALTER TABLE notifications DROP CONSTRAINT IF EXISTS uk_notifications_type_source_recipient;
ALTER TABLE notifications ADD CONSTRAINT uk_notifications_type_source_recipient UNIQUE (type, source_id, recipient_id);
