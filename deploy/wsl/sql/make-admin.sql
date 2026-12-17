-- =============================================================
-- 첫 관리자 지정 (화면에는 관리자를 만드는 기능이 없음 — 일부러)
--   관리자를 만들 수 있는 권한 자체가 관리자에게만 있어야 하므로,
--   맨 처음 한 명은 서버에 접속할 수 있는 사람이 DB 에서 직접 지정한다.
--
-- 사용 (WSL root): 이메일만 바꿔서
--   sudo -u postgres psql -d boardspring -v ON_ERROR_STOP=1 -v email="'내이메일@example.com'" < make-admin.sql
-- 지정 후에는 "다시 로그인" 해야 새 토큰에 ADMIN 이 들어간다
-- =============================================================
UPDATE users SET role = 'ADMIN', status = 'APPROVED' WHERE email = :email;

SELECT id, email, role, status FROM users WHERE email = :email;
