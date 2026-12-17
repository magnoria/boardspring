-- =============================================================
-- 2026-12-17 회원 관리자 승인 기능: users 표에 칸 3개 추가
--   role       : USER / ADMIN
--   status     : PENDING / APPROVED / REJECTED
--   created_at : 가입 신청 시각
--
-- 회사 가이드와 같은 순서: SQL 먼저 → API 재시작 → 화면
--   (새 API 가 새 칸을 읽으므로 DB 가 먼저 준비돼 있어야 500 오류가 안 남)
--
-- 적용 (WSL root):
--   sudo -u postgres psql -d boardspring -v ON_ERROR_STOP=1 < 이파일.sql
-- 다시 실행해도 안전 (IF NOT EXISTS)
-- =============================================================
BEGIN;

-- 1) 기존 회원은 그대로 쓸 수 있게 APPROVED 로 채워서 칸을 만든다
ALTER TABLE users ADD COLUMN IF NOT EXISTS role       varchar(20) NOT NULL DEFAULT 'USER';
ALTER TABLE users ADD COLUMN IF NOT EXISTS status     varchar(20) NOT NULL DEFAULT 'APPROVED';
ALTER TABLE users ADD COLUMN IF NOT EXISTS created_at timestamp;

-- 2) 앞으로 새로 들어오는 줄의 기본값은 PENDING (앱 코드도 PENDING 으로 넣지만, 혹시 빠져도 안전하게)
ALTER TABLE users ALTER COLUMN status SET DEFAULT 'PENDING';

-- 3) 정해진 값만 들어가게 검사 규칙 (오타 방지)
ALTER TABLE users DROP CONSTRAINT IF EXISTS users_role_check;
ALTER TABLE users ADD  CONSTRAINT users_role_check   CHECK (role   IN ('USER', 'ADMIN'));
ALTER TABLE users DROP CONSTRAINT IF EXISTS users_status_check;
ALTER TABLE users ADD  CONSTRAINT users_status_check CHECK (status IN ('PENDING', 'APPROVED', 'REJECTED'));

COMMIT;

-- 확인
SELECT id, email, role, status, created_at FROM users ORDER BY id;
