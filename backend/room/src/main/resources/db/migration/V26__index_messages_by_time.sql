-- 최근 며칠의 메시지를 센다 (ADR 0048). 시각 순서로 쌓이는 표라 작은 brin 으로 충분하다
create index ix_chat_messages_sent_at on chat_messages using brin (sent_at);
