-- 어느 판의 약관에 언제 동의했는지 (ADR 0033). 판이 바뀌면 한 줄씩 늘어난다. 탈퇴해도 남기지만, 회원 행에 누구인지 알 수 있는 것이 없다
create table terms_agreements (
    member_id uuid        not null references members (id),
    version   varchar(20) not null,
    agreed_at timestamptz not null,
    primary key (member_id, version)
);
