#!/usr/bin/env bash
# =============================================================
# 06. 휴대폰 푸시 알림에 쓸 키 한 쌍을 만들어 서버 설정 파일에 넣기 (한 번만, root 로)
#   실행: wsl -d Ubuntu -u root -- bash /mnt/c/.../deploy/wsl/06-push-setup.sh
#   그 뒤: systemctl restart boardspring-api  (배포하면 저절로 다시 켜짐)
#   이미 있으면 아무것도 하지 않는다. 키를 바꾸면 모든 기기가 알림을 다시 켜야 하기 때문
#   키 값은 화면에 출력하지 않는다
# =============================================================
set -euo pipefail
umask 077
ENV_FILE="${1:-/etc/boardspring/boardspring.env}"
[ -f "$ENV_FILE" ] || { echo "설정 파일이 없습니다: $ENV_FILE"; exit 1; }
if grep -q '^PUSH_PRIVATE_KEY=' "$ENV_FILE"; then echo "푸시 키가 이미 있습니다. 그대로 둡니다."; exit 0; fi

DER="$(mktemp)"; trap 'rm -f "$DER"' EXIT
openssl ecparam -name prime256v1 -genkey -noout -outform DER -out "$DER"
# DER 안에서 개인 키는 8번째부터 32바이트, 공개 키는 맨 끝 65바이트
b64() { basenc --base64url -w0 | tr -d '='; }
PRIVATE="$(tail -c +8 "$DER" | head -c 32 | b64)"
PUBLIC="$(tail -c 65 "$DER" | b64)"
[ "${#PRIVATE}" = 43 ] && [ "${#PUBLIC}" = 87 ] || { echo "키를 만들지 못했습니다."; exit 1; }
# 마지막 줄에 줄바꿈이 없어도 앞 설정과 붙지 않게 한 줄 띄우고 덧붙인다 (권한과 주인은 그대로)
printf '\nPUSH_PUBLIC_KEY=%s\nPUSH_PRIVATE_KEY=%s\n' "$PUBLIC" "$PRIVATE" >> "$ENV_FILE"
echo "푸시 키를 넣었습니다: $ENV_FILE"
