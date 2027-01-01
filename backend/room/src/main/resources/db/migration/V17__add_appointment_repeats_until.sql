alter table appointments
    -- 되풀이하는 마지막 날 (ADR 0037). 정한 사람의 시간대로 센다. 없으면 취소할 때까지 이어진다
    add column repeats_until date;
