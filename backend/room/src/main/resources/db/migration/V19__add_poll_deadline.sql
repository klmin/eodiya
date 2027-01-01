-- 투표 마감 (ADR 0039)
alter table polls
    -- 연 사람. 마감되면 이 사람의 이름으로 결과를 남긴다. 이것이 생기기 전에 연 투표에는 없고, 그런 투표는 마감도 없다
    add column opened_by uuid,
    -- 없으면 누군가 마칠 때까지 이어진다
    add column closes_at timestamptz,
    add constraint ck_polls_opened_by check (closes_at is null or opened_by is not null);

-- 마감할 것을 찾는다
create index ix_polls_closes_at on polls (closes_at);
