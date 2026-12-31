-- 약속에 가는지에 대한 답. 약속이 없어지면 함께 없어지고, 바뀌면 지우고 다시 묻는다 (ADR 0018)
create table appointment_answers (
    room_id   uuid    not null references appointments (room_id) on delete cascade,
    member_id uuid    not null,
    going     boolean not null,
    primary key (room_id, member_id)
);
