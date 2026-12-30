-- 참여자가 어디까지 읽었는지. 안 읽은 수 = rooms.last_message_seq - greatest(joined_seq, read_seq)
ALTER TABLE room_participants ADD COLUMN read_seq bigint NOT NULL DEFAULT 0;

-- 이미 있던 대화는 모두 읽은 것으로 본다
UPDATE room_participants p SET read_seq = r.last_message_seq FROM rooms r WHERE r.id = p.room_id;
