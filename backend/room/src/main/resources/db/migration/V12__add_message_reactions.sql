-- 메시지에 한 반응. 한 사람이 메시지마다 하나다 (ADR 0026)
create table message_reactions (
    room_id   uuid        not null,
    seq       bigint      not null,
    member_id uuid        not null,
    reaction  varchar(20) not null,
    primary key (room_id, seq, member_id),
    -- 메시지는 방과 함께 지워진다
    foreign key (room_id, seq) references chat_messages (room_id, seq) on delete cascade
);

-- 방에서 반응이 바뀐 횟수. deleted_message_count 처럼 이미 읽은 화면이 이 수를 보고 다시 읽는다. 방 행을 잠그고 올린다
alter table rooms add column reaction_change_count bigint not null default 0;
