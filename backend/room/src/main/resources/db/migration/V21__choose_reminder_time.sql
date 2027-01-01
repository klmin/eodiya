-- 약속을 얼마 전에 알릴지 (ADR 0043). muted 처럼 참여에 딸려 있어, 나갔다 다시 들어오면 처음 값으로 돌아간다
alter table room_participants add column reminder varchar(10) not null default 'MINUTES_30';

-- 고른 때가 사람마다 달라 여러 번 알린다. 다음에 알릴 때이고, 더 알릴 것이 없으면 비어 있다
alter table appointments add column remind_at timestamptz;
-- 이제부터 더 이른 때를 고를 수 있으므로 가장 이른 때부터 본다
update appointments set remind_at = starts_at - interval '2 hours' where not reminded;
alter table appointments drop column reminded;
create index ix_appointments_remind_at on appointments (remind_at);
