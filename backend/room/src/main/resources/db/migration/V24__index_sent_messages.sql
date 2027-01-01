-- 내가 보낸 메시지를 방과 상관없이 찾는다 (ADR 0046)
create index ix_chat_messages_sender on chat_messages (sender_id, id) where not deleted;
