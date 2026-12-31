-- 지운 메시지. 내용(text)은 비우고 번호가 이어지게 행은 남긴다 (ADR 0014)
alter table chat_messages add column deleted boolean not null default false;

-- 방에서 지운 메시지의 수. 이미 읽은 화면이 이 수가 늘어난 것을 보고 다시 읽는다. 방 행을 잠그고 올린다
alter table rooms add column deleted_message_count bigint not null default 0;
