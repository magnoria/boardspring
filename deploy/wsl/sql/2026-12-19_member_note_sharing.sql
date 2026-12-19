ALTER TABLE member_notes ADD COLUMN IF NOT EXISTS shared BOOLEAN NOT NULL DEFAULT FALSE;
CREATE INDEX IF NOT EXISTS idx_member_notes_shared_updated ON member_notes(updated_at DESC) WHERE shared = TRUE;
