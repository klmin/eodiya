-- 차단은 방과 상관없이 사람 사이에 하나다. 방을 나가도 남는다
create table member_blocks (
    blocker_id uuid not null,
    blocked_id uuid not null,
    primary key (blocker_id, blocked_id)
);

-- 누가 이 사람을 차단했는지 (알림에서 빼기, 탈퇴)
create index ix_member_blocks_blocked on member_blocks (blocked_id);
