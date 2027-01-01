-- 읽음 표시를 끈 회원 (ADR 0040). 행이 있으면 끈 것이다. 이 사람이 읽은 것은 남에게, 남이 읽은 것은 이 사람에게 보이지 않는다
create table read_receipts_off (
    member_id uuid primary key
);
