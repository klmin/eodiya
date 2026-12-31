-- 답장한 메시지의 번호. 내용은 복사하지 않고 읽을 때 원래 메시지에서 가져온다 (ADR 0019)
alter table chat_messages add column reply_to_seq bigint;
