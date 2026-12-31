-- 방에서 하고 있는 투표. 방마다 하나이고, 마치면 결과를 메시지로 남기고 지운다 (ADR 0030)
create table polls (
    room_id   uuid          primary key,
    -- 다시 연 투표에 앞의 투표의 표가 들어가지 않게 가른다
    id        uuid          not null unique,
    question  varchar(100)  not null,
    options   varchar(50)[] not null
);

-- 한 사람이 한 행이다. choices 는 고른 options 의 자리(0부터)
create table poll_votes (
    poll_id   uuid      not null references polls (id) on delete cascade,
    member_id uuid      not null,
    choices   integer[] not null,
    primary key (poll_id, member_id)
);
