-- 회원은 member 서비스의 것이다. 여기에는 화면에 보일 이름의 사본만 두고 이벤트로 맞춘다 (ADR 0012)
create table members (
    id        uuid        primary key,
    nickname  varchar(20) not null,
    -- 탈퇴는 되돌아가지 않는다. 늦게 온 이벤트가 이름을 되살리지 못하게 행을 남긴다
    withdrawn boolean     not null default false
);

create table rooms (
    id               uuid        primary key,
    name             varchar(50) not null,
    owner_id         uuid        not null,
    invite_code      varchar(32) not null,
    -- 방의 마지막 메시지 번호. 방 행을 잠그고 매기므로 번호 순서와 커밋 순서가 같다 (ADR 0004)
    last_message_seq bigint      not null default 0,
    created_at       timestamptz not null,
    constraint uk_rooms_invite_code unique (invite_code)
);

create table room_participants (
    room_id    uuid        not null references rooms (id),
    member_id  uuid        not null,
    joined_at  timestamptz not null,
    -- 들어올 때의 마지막 메시지 번호. 참여자는 이 뒤의 메시지만 본다
    joined_seq bigint      not null default 0,
    -- 어디까지 읽었는지. 안 읽은 수 = rooms.last_message_seq - greatest(joined_seq, read_seq)
    read_seq   bigint      not null default 0,
    primary key (room_id, member_id)
);

-- 내 방 목록: member_id 로 찾고 room_id(UUIDv7 = 만든 순서) 역순으로 읽는다
create index ix_room_participants_member on room_participants (member_id, room_id desc);

create table chat_messages (
    id        uuid          primary key,
    room_id   uuid          not null references rooms (id) on delete cascade,
    seq       bigint        not null,
    sender_id uuid          not null,
    text      varchar(1000) not null,
    sent_at   timestamptz   not null,
    constraint uk_chat_messages_room_seq unique (room_id, seq)
);

-- 다른 서비스에 알릴 이벤트. 넣자마자 같은 트랜잭션에서 지우므로 항상 비어 있다.
-- Debezium 이 WAL 에서 읽어 Kafka 로 보낸다 (ADR 0012). 열 이름은 Debezium 의 outbox 규칙을 따른다
create table outbox (
    id            uuid         primary key,
    aggregatetype varchar(50)  not null, -- 토픽: eodiya.<aggregatetype>
    aggregateid   varchar(100) not null, -- 키. 같은 키의 이벤트는 순서를 지킨다
    type          varchar(100) not null,
    payload       text         not null
);

-- 지우는 것은 보내지 않는다
create publication eodiya_outbox for table outbox with (publish = 'insert');
