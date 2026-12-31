-- 되풀이하는 약속 (ADR 0029). 한 번뿐이면 repeats 가 없다. 다음 시각은 정한 사람의 시간대로 센다
alter table appointments
    add column repeats   varchar(10),
    add column time_zone varchar(64) not null default 'Asia/Seoul',
    -- 되풀이할 시각. starts_at 은 서머타임에 밀릴 수 있어 따로 둔다
    add column local_time time;
