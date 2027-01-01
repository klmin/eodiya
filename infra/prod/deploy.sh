#!/usr/bin/env bash
# EC2 안에서 돈다. SSM 문서 eodiya-deploy 가 새 파일을 /opt/eodiya/app 에 푼 뒤 부른다. 잠금도 그 문서가 잡는다.
#   deploy.sh <커밋 해시>
set -euo pipefail
cd "$(dirname "$0")"
VERSION=$1
ENV_FILE=/opt/eodiya/.env
export AWS_DEFAULT_REGION=${AWS_DEFAULT_REGION:?}

hash_of() { sha256sum "$1" | cut -d' ' -f1; }

echo "설정값 받기"
umask 077
{
  aws ssm get-parameters-by-path --path /eodiya/prod/ --with-decryption \
    --query 'Parameters[].[Name,Value]' --output text \
    | sed -E "s|^/eodiya/prod/([A-Z0-9_]+)\t(.*)$|\1='\2'|"
  echo "AWS_REGION=$AWS_DEFAULT_REGION"
  echo "VERSION=$VERSION"
  echo "CADDY_CONFIG_HASH=$(hash_of Caddyfile)"
  echo "DEBEZIUM_CONFIG_HASH=$(hash_of ../events/debezium.properties)"
} > "$ENV_FILE.new"
mv "$ENV_FILE.new" "$ENV_FILE"

echo "이미지 받기"
# shellcheck source=/dev/null
registry=$(. "$ENV_FILE" && echo "${IMAGE_REPOSITORY%%/*}")
aws ecr get-login-password | docker login --username AWS --password-stdin "$registry" 2> /dev/null
docker compose --env-file "$ENV_FILE" pull --quiet

echo "띄우기"
docker compose --env-file "$ENV_FILE" up -d --wait --wait-timeout 900 --remove-orphans --quiet-pull

# 첫 백업이 오기 전에 늦었다고 하지 않게, 처음 배포한 때부터 센다
[ -e /opt/eodiya/last-backup ] || touch /opt/eodiya/last-backup
install -m 644 eodiya-*.service eodiya-*.timer /etc/systemd/system/
systemctl daemon-reload
systemctl enable --now eodiya-backup.timer eodiya-monitor.timer

# 바로 앞 버전으로는 다시 받아 돌아갈 수 있으므로 쓰지 않는 이미지는 모두 지운다
docker image prune --all --force > /dev/null
echo "배포 완료: $VERSION"
