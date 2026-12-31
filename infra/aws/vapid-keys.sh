#!/usr/bin/env bash
# 웹 알림(VAPID) 키 한 쌍을 만들어 "개인키 공개키" 로 적는다. Node 없이 openssl 만 쓴다
set -euo pipefail
key=$(mktemp)
trap 'rm -f "$key"' EXIT
base64url() { base64 | tr -d '\n=' | tr '/+' '_-'; }
openssl ecparam -name prime256v1 -genkey -noout -outform DER -out "$key"
# 형식(RFC 5915)이 정해져 있어 개인키 32바이트는 7번째 뒤, 공개키 65바이트는 맨 끝에 있다
echo "$(tail -c +8 "$key" | head -c 32 | base64url) $(tail -c 65 "$key" | base64url)"
