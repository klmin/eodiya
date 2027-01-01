#!/usr/bin/env bash
# 서버가 잘 돌고 있는지 1분마다 CloudWatch 에 알린다. eodiya-monitor.timer 가 부른다.
# 나쁘거나 소식이 끊기면 CloudWatch 가 메일을 보낸다 (infra/aws/stack.yaml, ADR 0034)
set -uo pipefail
cd "$(dirname "$0")" || exit
HOME_DIR=${EODIYA_HOME:-/opt/eodiya}
site=$(sed -nE "s/^SITE_HOST='(.*)'$/\1/p" "$HOME_DIR/.env")

# 밖에서 오는 길 그대로 본다: DNS, 인증서, caddy, nginx, gateway, member. 로그인하지 않았다는 답(401)이면 모두 살아 있다
site_up() { [ "$(curl -s -o /dev/null -m 10 -w '%{http_code}' "https://$site/api/me")" = 401 ]; }

# 있어야 할 컨테이너가 모두 떠 있고, 건강하지 않다고 하는 것이 없다
services_up() {
  local expected actual
  expected=$(docker compose --env-file "$HOME_DIR/.env" config --services | sort) || return 1
  actual=$(docker compose --env-file "$HOME_DIR/.env" ps --format '{{.Service}} {{.State}} {{.Health}}' \
    | awk '$2 == "running" && $3 != "unhealthy" {print $1}' | sort) || return 1
  [ -n "$expected" ] && [ "$expected" = "$actual" ]
}

value_of() { if "$@"; then echo 1; else echo 0; fi; }

# 배포하거나 백업하는 동안은 잠깐 끊겨도 정상이다. 배포가 실패하면 GitHub Actions 가 알린다
if flock --nonblock "$HOME_DIR/deploy.lock" true; then
  site_value=$(value_of site_up)
  services_value=$(value_of services_up)
else
  site_value=1 services_value=1
fi
disk=$(df --output=pcent / | tail -1 | tr -dc 0-9)
backup_age=$((($(date +%s) - $(stat -c %Y "$HOME_DIR/last-backup")) / 3600))

aws cloudwatch put-metric-data --namespace eodiya --metric-data \
  "MetricName=Site,Value=$site_value" \
  "MetricName=Services,Value=$services_value" \
  "MetricName=DiskUsed,Value=$disk,Unit=Percent" \
  "MetricName=BackupAgeHours,Value=$backup_age"
