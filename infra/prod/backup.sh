#!/usr/bin/env bash
# 데이터베이스마다 S3 에 백업한다. 매일 eodiya-backup.timer 가 부르고, 14일이 지나면 S3 가 지운다.
# 올리기 전에 빈 데이터베이스에 되살려 본다. 되살릴 수 없는 백업은 없는 것과 같다 (ADR 0035). 되살리기는 restore.sh
set -euo pipefail
cd "$(dirname "$0")"
HOME_DIR=${EODIYA_HOME:-/opt/eodiya}
bucket=$(sed -nE "s/^OPS_BUCKET='(.*)'$/\1/p" "$HOME_DIR/.env")
: "${bucket:?}"
compose() { docker compose --env-file "$HOME_DIR/.env" "$@"; }

file=$(mktemp)
trial=eodiya-backup-trial
trap 'rm -f "$file"; docker rm --force --volumes "$trial" > /dev/null 2>&1 || true' EXIT

# 운영 데이터베이스에 부담과 WAL 을 더하지 않게 따로 띄우고 버린다
docker rm --force --volumes "$trial" > /dev/null 2>&1 || true
docker run --detach --name "$trial" --network none --memory 384m -e POSTGRES_USER=app -e POSTGRES_HOST_AUTH_METHOD=trust \
  "$(compose config --images postgres)" -c fsync=off > /dev/null
ready() { docker exec "$trial" pg_isready --quiet -h 127.0.0.1 -U app; }
for _ in $(seq 60); do
  if ready; then break; fi
  sleep 1
done

try_restore() {
  docker exec "$trial" createdb -U app "$1"
  docker exec -i "$trial" pg_restore -U app -d "$1" --single-transaction < "$file"
  # 표가 하나도 없는 백업도 오류 없이 되살아난다
  [ "$(docker exec "$trial" psql -U app -d "$1" -qAtc 'select count(*) > 0 from flyway_schema_history')" = t ]
}

stamp=$(date -u +%Y-%m-%dT%H%M%SZ)
for db in member room push; do
  # 바로 S3 로 흘리면 덤프가 도중에 실패해도 잘린 파일이 올라간다
  compose exec -T postgres pg_dump -U app -Fc "$db" > "$file"
  try_restore "$db"
  aws s3 cp --only-show-errors "$file" "s3://$bucket/backup/$stamp/$db.dump"
done
# 오래되면 monitor.sh 가 알린다
touch "$HOME_DIR/last-backup"
echo "백업 완료: $stamp"
