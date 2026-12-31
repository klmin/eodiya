-- 보낸 뒤 고친 메시지 (ADR 0031). 고치기 전의 글은 남기지 않는다
alter table chat_messages add column edited boolean not null default false;
