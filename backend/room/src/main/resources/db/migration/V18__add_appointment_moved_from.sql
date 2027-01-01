alter table appointments
    -- 이번 것만 시각을 옮겼으면 원래 날 (ADR 0038). 다음 것은 이 날부터 센다
    add column moved_from date;
