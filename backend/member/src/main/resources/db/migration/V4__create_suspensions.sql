-- 운영자가 이용을 막은 계정 (ADR 0036). 회원이 아니라 계정을 막아, 탈퇴하고 다시 가입해도 막혀 있다
create table suspensions (
    issuer       varchar(200) not null,
    subject      varchar(255) not null,
    suspended_at timestamptz  not null,
    primary key (issuer, subject)
);
