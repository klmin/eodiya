-- 사진을 보낸 메시지. 사진은 S3 에 있고 여기에는 이름만 둔다 (ADR 0017)
alter table chat_messages add column photo_id uuid;

-- S3 에서 지울 사진. 메시지나 방과 같은 트랜잭션에서 적고, 지워질 때까지 다시 한다.
-- 올리기 전에도 적어 두었다가 메시지가 저장되면 뺀다. 올리다 멈춰도 주인 없는 사진이 남지 않는다
create table photo_trash (
    photo_id     uuid        primary key,
    delete_after timestamptz not null
);

create index ix_photo_trash_delete_after on photo_trash (delete_after);
