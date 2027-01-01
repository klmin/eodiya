-- 방의 사진만 최근 것부터 찾는다 (ADR 0045)
create index ix_chat_messages_photos on chat_messages (room_id, seq) where photo_id is not null;
