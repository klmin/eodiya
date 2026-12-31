-- 로그인은 로그인 서버(auth-service)가 맡는다 (ADR 0022). 회원은 그 서버의 계정으로 찾는다.
-- 탈퇴하면 둘 다 비운다. 같은 계정으로 다시 오면 새 회원이 된다
alter table members
    drop column email,
    drop column password_hash,
    add column issuer  varchar(200),
    add column subject varchar(255),
    add constraint uk_members_account unique (issuer, subject);
