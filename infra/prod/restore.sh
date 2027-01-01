#!/usr/bin/env bash
# S3 의 백업으로 되살린다. 지금 있는 데이터를 덮어쓴다. 서버에서 sudo 로 돌린다.
#   restore.sh <백업한 때> [데이터베이스...]     예) restore.sh 2027-01-01T190000Z
# 데이터베이스를 적지 않으면 셋 다 되살린다. 덮어쓰기 전에 지금 것도 백업하므로, 잘못 골랐으면 그것으로 돌아간다 (ADR 0035)
# 지금 것이 망가져 백업되지 않으면 SKIP_BACKUP=1 을 준다. 그러면 지금 것은 사라진다
set -euo pipefail
cd "$(dirname "$0")"
HOME_DIR=${EODIYA_HOME:-/opt/eodiya}
STAMP=${1:?"쓰는 법: restore.sh <백업한 때> [데이터베이스...]"}
shift
databases=("$@")
[ $# -gt 0 ] || databases=(member room push)
value() { sed -nE "s/^$1='?([^']*)'?$/\1/p" "$HOME_DIR/.env"; }
AWS_DEFAULT_REGION=$(value AWS_REGION)
export AWS_DEFAULT_REGION
bucket=$(value OPS_BUCKET)
: "${bucket:?}"
compose() { docker compose --env-file "$HOME_DIR/.env" "$@"; }

# 배포나 매일 하는 백업과 겹치지 않는다
exec 9> "$HOME_DIR/deploy.lock"
flock 9

files=$(mktemp -d)
trap 'rm -rf "$files"' EXIT
echo "백업 받기: $STAMP"
for db in "${databases[@]}"; do
  aws s3 cp --only-show-errors "s3://$bucket/backup/$STAMP/$db.dump" "$files/$db.dump"
  # 바로 흘려 넣으면 읽다가 실패해도 앞부분만 들어간 채 끝난다
  compose exec -T postgres pg_restore -f - < "$files/$db.dump" > "$files/$db.sql"
done

services=("${databases[@]}")
for db in "${databases[@]}"; do
  [ "$db" = push ] || services+=("debezium-$db")
done
echo "멈추기: ${services[*]}"
# 도중에 실패해도 다시 띄운다. 데이터베이스마다 한 트랜잭션이라 다 바뀌거나 그대로다
trap 'rm -rf "$files"; compose start "${services[@]}"' EXIT
compose stop "${services[@]}"

if [ "${SKIP_BACKUP:-}" != 1 ]; then
  echo "지금 것을 백업하기"
  bash backup.sh 9>&- || { echo "지금 것을 백업하지 못해 멈춥니다. 버려도 되면 SKIP_BACKUP=1 을 주고 다시 돌립니다" >&2; exit 1; }
fi

for db in "${databases[@]}"; do
  echo "되살리기: $db"
  # 백업한 뒤에 생긴 표까지 지운다. 남기면 서비스가 뜰 때 같은 표를 다시 만들다 실패한다
  {
    echo 'drop publication if exists eodiya_outbox; drop schema public cascade; create schema public authorization pg_database_owner;'
    cat "$files/$db.sql"
  } | compose exec -T postgres psql -U app -d "$db" --quiet --output /dev/null --single-transaction -v ON_ERROR_STOP=1
done

trap 'rm -rf "$files"' EXIT
compose up -d --wait --wait-timeout 300
echo "되살리기 완료: ${databases[*]}"
