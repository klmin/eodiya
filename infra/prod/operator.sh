#!/usr/bin/env bash
# 운영자가 신고를 처리한다. 서버에서 sudo 로 돌린다 (ADR 0036).
#   operator.sh delete-message <방 id> <메시지 번호>   메시지의 내용을 모두에게서 지운다. 되돌릴 수 없다
#   operator.sh suspend <회원 id>                      이용을 막고 모든 기기에서 로그아웃시킨다
#   operator.sh lift <회원 id>                         막은 것을 푼다
set -euo pipefail
cd "$(dirname "$0")"
ENV_FILE=${EODIYA_HOME:-/opt/eodiya}/.env

usage() { sed -n '3,5s/^# *//p' "$0" >&2; exit 2; }
uuid() { [[ $1 =~ ^[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}$ ]] || usage; }

# 밖에도 호스트에도 열지 않은 포트라 컨테이너의 주소로 부른다. 키는 ps 에 보이지 않게 표준 입력으로 준다
call() {
  local method=$1 service=$2 port=$3 path=$4 container address key
  container=$(docker compose --env-file "$ENV_FILE" ps -q "$service")
  address=$(docker inspect --format '{{range .NetworkSettings.Networks}}{{println .IPAddress}}{{end}}' "$container" | head -1)
  key=$(sed -nE "s/^INTERNAL_API_KEY='(.*)'$/\1/p" "$ENV_FILE")
  curl --silent --show-error --fail-with-body --noproxy '*' --max-time 30 --request "$method" --header @- "http://$address:$port$path" <<< "X-Internal-Key: $key"
  echo "완료"
}

case "${1:-} $#" in
  "delete-message 3") uuid "$2"; [[ $3 =~ ^[0-9]+$ ]] || usage; call DELETE room 8120 "/internal/rooms/$2/messages/$3" ;;
  "suspend 2") uuid "$2"; call PUT member 8090 "/internal/members/$2/suspension" ;;
  "lift 2") uuid "$2"; call DELETE member 8090 "/internal/members/$2/suspension" ;;
  *) usage ;;
esac
