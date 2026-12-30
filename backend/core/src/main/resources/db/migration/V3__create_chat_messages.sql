-- 방의 마지막 메시지 번호와, 들어올 때의 그 번호. 참여자는 joined_seq 뒤의 메시지만 본다
ALTER TABLE rooms ADD COLUMN last_message_seq bigint NOT NULL DEFAULT 0;
ALTER TABLE room_participants ADD COLUMN joined_seq bigint NOT NULL DEFAULT 0;

-- seq 는 방 안에서 1씩 늘어나는 순서다. 방 행을 잠그고 매기므로 번호 순서와 커밋 순서가 같다 (ADR 0004)
CREATE TABLE chat_messages (
    id        uuid PRIMARY KEY,
    room_id   uuid          NOT NULL REFERENCES rooms (id) ON DELETE CASCADE,
    seq       bigint        NOT NULL,
    sender_id uuid          NOT NULL REFERENCES members (id),
    text      varchar(1000) NOT NULL,
    sent_at   timestamptz   NOT NULL,
    CONSTRAINT uk_chat_messages_room_seq UNIQUE (room_id, seq)
);
