#!/usr/bin/env bash
# 표준 입력으로 받은 웹 알림(VAPID) 개인키의 공개키를 적는다. Node 없이 openssl 만 쓴다
set -euo pipefail
private=$(tr '_-' '/+')
{
  # 공개키 없는 EC 개인키(RFC 5915, prime256v1). 32바이트의 개인키를 가운데에 끼운다
  printf '\x30\x31\x02\x01\x01\x04\x20'
  base64 -d <<< "$private="
  printf '\xa0\x0a\x06\x08\x2a\x86\x48\xce\x3d\x03\x01\x07'
} | openssl ec -inform DER -pubout -outform DER 2> /dev/null | tail -c 65 | base64 | tr -d '\n=' | tr '/+' '_-'
