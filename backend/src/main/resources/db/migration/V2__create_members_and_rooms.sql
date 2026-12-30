-- 템플릿 샘플 테이블. 이 서비스는 쓰지 않는다
DROP TABLE items;

CREATE TABLE members (
    id            uuid PRIMARY KEY,
    email         varchar(254) NOT NULL,
    password_hash varchar(200) NOT NULL,
    nickname      varchar(20)  NOT NULL,
    created_at    timestamptz  NOT NULL,
    CONSTRAINT uk_members_email UNIQUE (email)
);

CREATE TABLE rooms (
    id          uuid PRIMARY KEY,
    name        varchar(50) NOT NULL,
    owner_id    uuid        NOT NULL REFERENCES members (id),
    invite_code varchar(32) NOT NULL,
    created_at  timestamptz NOT NULL,
    CONSTRAINT uk_rooms_invite_code UNIQUE (invite_code)
);

CREATE TABLE room_participants (
    room_id   uuid        NOT NULL REFERENCES rooms (id),
    member_id uuid        NOT NULL REFERENCES members (id),
    joined_at timestamptz NOT NULL,
    PRIMARY KEY (room_id, member_id)
);

-- 내 방 목록: member_id 로 찾고 room_id(UUIDv7 = 만든 순서) 역순으로 읽는다
CREATE INDEX ix_room_participants_member ON room_participants (member_id, room_id DESC);
