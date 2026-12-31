-- 방의 약속. 방마다 하나이고, 끝나면 지운다 (ADR 0015). 장소는 사람이 쓴 글이고 좌표는 두지 않는다
create table appointments (
    room_id   uuid        primary key,
    place     varchar(50) not null,
    starts_at timestamptz not null,
    -- 곧 시작한다고 알렸거나, 알릴 때가 지난 뒤에 정했다
    reminded  boolean     not null
);

-- 알릴 것과 지울 것을 찾는다
create index ix_appointments_starts_at on appointments (starts_at);
