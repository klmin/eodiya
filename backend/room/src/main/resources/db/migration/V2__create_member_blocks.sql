-- 차단은 방과 상관없이 사람 사이에 하나다. 방을 나가도 남는다
create table member_blocks (
    blocker_id uuid not null,
    blocked_id uuid not null,
    primary key (blocker_id, blocked_id)
);
