#!/usr/bin/env bash
# 데이터베이스마다 S3 에 백업한다. 매일 eodiya-backup.timer 가 부르고, 14일이 지나면 S3 가 지운다.
# 되살리기는 infra/aws/README.md
set -euo pipefail
cd "$(dirname "$0")"
bucket=$(sed -nE "s/^OPS_BUCKET='(.*)'$/\1/p" /opt/eodiya/.env)
: "${bucket:?}"
stamp=$(date -u +%Y-%m-%dT%H%M%SZ)
file=$(mktemp)
trap 'rm -f "$file"' EXIT
for db in member room push; do
  # 바로 S3 로 흘리면 덤프가 도중에 실패해도 잘린 파일이 올라간다
  docker compose --env-file /opt/eodiya/.env exec -T postgres pg_dump -U app -Fc "$db" > "$file"
  aws s3 cp --only-show-errors "$file" "s3://$bucket/backup/$stamp/$db.dump"
done
# 오래되면 monitor.sh 가 알린다
touch /opt/eodiya/last-backup
echo "백업 완료: $stamp"
