# AGENTS.md — boardspring 작업 이어받기 안내

Claude Code 세션(2026-12-17~19)에서 하던 일을 Codex 등 다른 에이전트가 이어받기 위한 메모다.
자세한 구축·배포 기록은 `deploy/wsl/README.md`(1~14부, 1~28장)에 있다. 먼저 그 파일의 목차를 훑어볼 것.

## 1. 꼭 지킬 규칙

- **대답은 한글로만.** 진행 안내·요약까지 전부 한글 (코드·명령·파일 이름은 예외).
- **README 를 단계별로 계속 갱신.** 새 기능을 만들면 `deploy/wsl/README.md` 에 "N부 / N장" 으로 추가한다 (무엇을, 왜, 확인한 것, 고친 파일). 노션 "boardspring WSL 서버 운영 설명서" 페이지 아래에도 같은 내용을 하위 페이지로 올려 왔다.
- **완료한 개발 작업은 노션과 배포 사이트의 관리자 학습 노트 양쪽에 지속해서 기록.** 작업을 마칠 때마다 무엇을 바꿨는지, 왜 바꿨는지, 검증·배포 결과와 남은 확인 사항을 같은 작업 기록으로 남긴다. 학습 노트의 주제는 `개발 기록`으로 쓴다. 프로젝트 소개에 공개해도 되는 작업에만 `프로젝트소개` 태그와 `## 프로젝트 소개 요약` 문단을 추가한다. 공개 API에는 그 요약의 앞 240자만 나온다. 비밀값·내부 계정·개인정보는 적지 않는다. 어느 한쪽 기록이 실패하면 성공한 곳과 미완료된 곳을 명시하고 다음 작업에서 보완한다.
- **커밋·push 는 사용자가 말할 때만.** 브랜치는 `feature/wsl-server-portfolio`. **master 에 병합하지 않는다.**
- **절대 커밋하지 않는 것:** `src/main/resources/application-local.properties`(로컬 DB 비밀번호, gitignore 됨), `uploads/`.
- **비밀값은** WSL 의 `/etc/boardspring/boardspring.env` 에만 있다. 값을 출력하거나 git·노션·채팅에 적지 않는다.
- **Vercel 은 연습 프로젝트 `boardspring-wsl` 만.** 운영 프로젝트 `boardspring`(GitHub master 자동 배포)은 건드리지 않는다.
- **서버 설정(systemd, nginx, 방화벽 등)을 바꾸기 전에는 사용자에게 묻는다.**
- **실제 데이터는 지우거나 고치지 않는다:** 공지 id 1, 관리자 계정 id 5(magnoria), 체험 계정 id 12. 활동 기록 id 49, 54, 55, 77, 78 은 사용자의 실제 기록이다.
- **시험은 임시 계정 `...@example.test` 로** 만들고, 끝나면 그 계정·글·반응·활동 기록을 모두 지운다.

## 2. 구성

- Spring Boot 3 + JPA + JWT(+ React/Vite, `src/main/reactapp`) 게시판 "magnoria 게시판".
- 서버: WSL2 Ubuntu (systemd) — `boardspring-api`(java, 계정 magnoria), PostgreSQL 18 (`postgresql@18-main`), nginx, `boardspring-tunnel`(Cloudflare quick tunnel), DB 백업 timer(매일 03:00, `/var/backups/boardspring-postgres`, 14일 보관).
- 화면: Vercel `boardspring-wsl` → `/api/*` 는 터널 주소로 rewrite (터널 주소는 재시작 때마다 바뀜, `deploy/wsl/tunnel-url.sh`).
- 권한: `GET /api/posts/**` 누구나, `/api/admin/**` 는 ROLE_ADMIN, 나머지는 로그인 필요.

## 3. 배포 순서 (회사식)

DB 가 바뀌면 SQL 먼저 → 빌드 → WSL 배포 → Vercel.

```powershell
# SQL (예)
wsl.exe -d Ubuntu -u root -- bash -c "sudo -u postgres psql -d boardspring -v ON_ERROR_STOP=1 < /mnt/c/Users/dlfkd/IdeaProjects/boardspring/deploy/wsl/sql/<파일>.sql"
# 빌드 + WSL 배포 (+ Vercel)
powershell -NoProfile -ExecutionPolicy Bypass -File deploy/wsl/deploy-all.ps1 -SkipVercel
powershell -NoProfile -ExecutionPolicy Bypass -File deploy/wsl/vercel-deploy.ps1
```

- 터널 주소가 바뀌면 Windows 작업 `boardspring-tunnel-watch` 가 5분 안에 Vercel 에 저절로 다시 배포한다 (README 61장). `deploy/wsl/tunnel-watch.ps1` 을 고치면 `tunnel-watch-install.ps1` 을 다시 실행한다.
- 배포 스크립트는 WSL 에 백업(`/home/magnoria/deploy-<시각>`)을 만들고 md5 비교, API 200·사이트 200 을 확인한다.
- **Codex 주의:** `wsl.exe` 는 Windows 샌드박스 안에서 `Wsl/E_ACCESSDENIED` 로 막힌다. `~/.codex/config.toml` 을 `sandbox_mode = "danger-full-access"` 로 바꿔 두었다 (2026-12-19). 새 대화에서만 적용된다.
- **Vercel CLI 로그인이 풀려 있음 (2026-12-18~).** `vercel-deploy.ps1` 이 `No existing credentials found` 로 실패한다. 사용자가 `npx vercel@latest login` 을 한 번 해야 한다.

## 4. 지금 상태 (2026-12-19 오후)

**모두 커밋·push 됨** (`feature/wsl-server-portfolio`): 반응 버튼·인기글, 서버 상태 페이지, Codex 가 만든 기능 전부.

- Claude: 관리자 🩺 서버 상태 페이지 `/admin/status` (README 14부·28장, 노션 14부).
- Codex: 관리자 공부 노트 `/admin/study-notes`, 회원 노트 `/api/me/notes`와 공유 노트 `/api/shared-notes`(누구나 읽기), 북마크·내 활동 `/api/me/*`, 프로젝트 소개 업데이트 `/api/project-updates`(누구나), 리프레시 토큰(httpOnly 쿠키 `boardspring_refresh`, `/api/users/refresh`·`/logout`), 로그인 시도 제한(`LoginAttemptLimiter`), `statusLoader.js`.
- DB: `ddl-auto=update` 라 study_note·refresh 열은 자동 생성됨. member_notes·post_bookmarks 는 `deploy/wsl/sql/2026-12-19_*.sql`. WSL DB 에 모든 표가 있음 (확인함).
- WSL: Codex 가 12-19 14:21 배포함. 그 뒤 Claude 가 `LoginResponse.getRefreshToken()` 에 `@JsonIgnore` 를 붙임(리프레시 토큰이 응답 본문에 나가지 않게) → WSL·Vercel 모두 배포됨.

**남은 일:**
1. (완료 12-19 15:13) WSL 재배포, 로그인 응답에 refreshToken 없음·refresh 200 확인.
2. (완료 12-19) Vercel 배포, js 해시 일치·/api 200 확인. Vercel CLI 로그인 다시 됨.
3. Codex 작업(노트·북마크·리프레시 토큰 등)은 README·노션에 아직 없음 → 15부로 적기.
4. WSL DB 에 Codex 가 남긴 임시 계정 id 53, 55 가 있음 → 사용자가 남겨 두기로 함 (2026-12-29). 지우지 않는다.
5. 알려진 약점: 로그인 제한의 IP 는 `getRemoteAddr()` 라 nginx 뒤에서는 모두 127.0.0.1 로 보임. 기존 eslint 오류 3개(PostListPage 등, 이번 변경과 무관).

## 5. 시험 방법 메모

- 임시 계정: `POST /api/users/signup` → DB 에서 `status='APPROVED'`(관리자 시험이면 `role='ADMIN'`) → `POST /api/users/login` 으로 토큰.
- DB 조회: `wsl.exe -d Ubuntu -u root -- sudo -u postgres psql -d boardspring -tAc "<SQL>"`
- WSL 안 사이트: `http://localhost` (nginx → API 8080).
- 끝나면: 임시 계정의 글·댓글·반응·활동 기록·계정 삭제, 브라우저 localStorage 비우기. 자기가 만든 임시 계정만 지운다. id 5, 12, 53, 55, 75 는 지우지 않는다 (75 는 2026-12-24 에 가입한 회원).
