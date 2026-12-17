#!/usr/bin/env bash
# =============================================================
# 03. 배포 (코드를 고칠 때마다)
#   먼저 Windows 에서 build.ps1 로 jar 와 React dist 를 만든 뒤 실행
#   회사 가이드의 순서를 그대로 따름:
#     ① 서버 백업 → ② /tmp 로 올리고 md5 확인 → ③ API 교체 + 재시작 + 상태 확인
#     → ④ 화면 파일(css·js) → ⑤ index.html 마지막
#   (SQL 단계는 JPA ddl-auto=update 가 API 시작 때 대신 처리)
# 실행: wsl -d Ubuntu -u root -- bash /mnt/c/.../deploy/wsl/03-deploy.sh
# =============================================================
set -euo pipefail

HERE=$(cd "$(dirname "$0")" && pwd)
REPO=$(cd "$HERE/../.." && pwd)
APP_USER="${APP_USER:-magnoria}"
APP_HOME=/home/$APP_USER/boardspring-api
WEB_ROOT=/var/www/boardspring
STAMP=$(date +%Y%m%d_%H%M%S)
TMP=/tmp/deploy-$STAMP                         # 업로드 임시 장소
BACKUP=/home/$APP_USER/deploy-$STAMP           # 되돌리기용 백업 (사이트 폴더 밖)

JAR_SRC=$(ls "$REPO"/build/libs/*.jar | grep -v -- '-plain.jar' | head -1)
DIST_SRC="$REPO/src/main/reactapp/dist"
[ -f "$JAR_SRC" ]               || { echo "jar 가 없습니다. build.ps1 을 먼저 실행하세요."; exit 1; }
[ -f "$DIST_SRC/index.html" ]   || { echo "React dist 가 없습니다. build.ps1 을 먼저 실행하세요."; exit 1; }

echo "== ① 서버 백업: $BACKUP"
install -d -o "$APP_USER" -g "$APP_USER" "$BACKUP"
[ -f "$APP_HOME/app.jar" ] && cp -p "$APP_HOME/app.jar" "$BACKUP/"
[ -f "$WEB_ROOT/index.html" ] && cp -rp "$WEB_ROOT" "$BACKUP/web"

echo "== ② /tmp 로 올리고 md5 비교: $TMP"
mkdir -p "$TMP"
cp "$JAR_SRC" "$TMP/app.jar"
cp -r "$DIST_SRC" "$TMP/web"
SRC_MD5=$(md5sum < "$JAR_SRC" | cut -d' ' -f1)
TMP_MD5=$(md5sum < "$TMP/app.jar" | cut -d' ' -f1)
echo "   PC  : $SRC_MD5"
echo "   서버: $TMP_MD5"
[ "$SRC_MD5" = "$TMP_MD5" ] || { echo "md5 가 다릅니다. 중단합니다."; exit 1; }

echo "== ③ API 교체 + 재시작"
install -o "$APP_USER" -g "$APP_USER" -m 644 "$TMP/app.jar" "$APP_HOME/app.jar"
systemctl restart boardspring-api
# Spring 이 뜨는 데 몇 초 걸리므로 최대 60초 기다리며 확인
for i in $(seq 1 30); do
  code=$(curl -s -o /dev/null -w '%{http_code}' http://127.0.0.1:8080/api/posts || true)
  [ "$code" = "200" ] && break
  sleep 2
done
systemctl is-active boardspring-api
[ "$code" = "200" ] || { echo "API 가 응답하지 않습니다(코드 $code). 로그: journalctl -u boardspring-api -n 50"; exit 1; }
echo "   API 응답 200 OK"

echo "== ④ 화면 재료(assets 등) 복사"
rsync -a --exclude index.html "$TMP/web/" "$WEB_ROOT/"
echo "== ⑤ index.html 마지막"
cp "$TMP/web/index.html" "$WEB_ROOT/index.html"
# 폴더째 올렸으니 nginx(www-data)가 읽을 수 있게 권한 열기 (회사 가이드 4-5)
chmod -R a+rX "$WEB_ROOT"

code=$(curl -s -o /dev/null -w '%{http_code}' http://127.0.0.1/)
echo "== 완료: 사이트 http://localhost  (응답 $code)"
echo "   되돌리기 백업: $BACKUP"
