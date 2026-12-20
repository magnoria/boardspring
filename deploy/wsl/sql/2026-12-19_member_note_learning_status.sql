ALTER TABLE member_notes ADD COLUMN IF NOT EXISTS learning_status VARCHAR(20) NOT NULL DEFAULT 'IN_PROGRESS';
ALTER TABLE member_notes DROP CONSTRAINT IF EXISTS ck_member_notes_learning_status;
ALTER TABLE member_notes ADD CONSTRAINT ck_member_notes_learning_status
    CHECK (learning_status IN ('IN_PROGRESS', 'REVIEWING', 'COMPLETED'));
