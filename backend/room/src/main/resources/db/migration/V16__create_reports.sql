-- 운영자에게 메일로 보낼 신고. 보내면 지운다. 메일이 기록이다 (ADR 0032)
create table reports (
    id                uuid          primary key,
    room_id           uuid          not null,
    reporter_id       uuid          not null,
    reporter_nickname varchar(20)   not null,
    reported_id       uuid          not null,
    reported_nickname varchar(20)   not null,
    reason            varchar(20)   not null,
    detail            varchar(500)  not null,
    reported_at       timestamptz   not null,
    -- 신고한 때의 메시지. 사람을 신고했으면 비어 있다
    message_seq       bigint,
    message_text      varchar(1000),
    message_sent_at   timestamptz,
    photo             bytea
);
