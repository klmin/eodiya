-- 화면이 보낼 때마다 만든 id. 응답을 받지 못해 같은 id 로 다시 보내면 새로 남기지 않는다 (ADR 0024)
alter table chat_messages add column request_id uuid;

create unique index uk_chat_messages_request on chat_messages (room_id, sender_id, request_id) where request_id is not null;
