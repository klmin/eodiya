-- 방 위에 걸어 둔 메시지. 방마다 하나다. 내용은 복사하지 않고 읽을 때 원래 메시지에서 가져온다 (ADR 0025)
create table room_notices (
    room_id uuid   primary key,
    seq     bigint not null,
    -- 메시지는 방과 함께 지워진다
    foreign key (room_id, seq) references chat_messages (room_id, seq) on delete cascade
);
