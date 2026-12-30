-- 로그인 하나에 구독 하나. login_id 는 세션 id 의 해시다 (신원 토큰의 sid)
create table push_subscriptions (
    login_id   varchar(64)   primary key,
    member_id  uuid          not null,
    -- 로그인이 끝나면 비운다. 줄을 잠시 남겨, 늦게 도착한 구독 요청이 끝난 로그인에 붙지 않게 한다
    endpoint   varchar(1000),
    p256dh     varchar(100),
    auth       varchar(30),
    expires_at timestamptz   not null
);

create index push_subscriptions_member_idx on push_subscriptions (member_id);
create index push_subscriptions_endpoint_idx on push_subscriptions (endpoint);
