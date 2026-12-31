-- 방 목록을 최근에 대화한 순서로 보여 준다. 대화가 없으면 만든 때다
alter table rooms add column last_active_at timestamptz;

update rooms r
set last_active_at = coalesce((select m.sent_at from chat_messages m where m.room_id = r.id order by m.seq desc limit 1), r.created_at);

alter table rooms alter column last_active_at set not null;
