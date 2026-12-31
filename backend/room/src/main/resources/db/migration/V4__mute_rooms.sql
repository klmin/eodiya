-- 이 방의 새 메시지 알림을 끈 사람. read_seq 처럼 참여에 딸려 있어, 나갔다 다시 들어오면 켜진 채로 시작한다
alter table room_participants add column muted boolean not null default false;
