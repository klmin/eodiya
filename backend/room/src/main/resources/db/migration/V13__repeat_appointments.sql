-- 되풀이하는 약속 (ADR 0029). 한 번뿐이면 repeats 가 없다. 다음 시각은 정한 사람의 시간대로 센다
alter table appointments
    add column repeats   varchar(10),
    add column time_zone varchar(64) not null default 'Asia/Seoul';
