#!/usr/bin/env bash
# 루트 compose 스택에서 이벤트가 끝까지 갔는지 본다: outbox -> Debezium -> Kafka -> room, push, location.
# 메시지를 한 번이라도 보낸 뒤(E2E 뒤)에 돌린다
set -euo pipefail
for _ in $(seq 30); do
  offsets=$(docker compose exec -T kafka /opt/kafka/bin/kafka-consumer-groups.sh --bootstrap-server localhost:19092 --describe --group room --group push --group push-login --group push-appointment --group location --group location-chat --group location-login 2>/dev/null || true)
  # 열: GROUP TOPIC PARTITION CURRENT-OFFSET LOG-END-OFFSET LAG ...
  read -r sent lag <<< "$(awk '$2 ~ /^eodiya\./ { sent += $5; lag += $6 } END { print sent + 0, lag + 0 }' <<< "$offsets")"
  if [ "$sent" -gt 0 ] && [ "$lag" -eq 0 ]; then
    echo "이벤트 ${sent}개가 모두 처리됨"
    exit 0
  fi
  sleep 2
done
echo "이벤트가 끝까지 가지 않았습니다"
echo "$offsets"
exit 1
