-- 다른 서비스에 알릴 이벤트. 넣자마자 같은 트랜잭션에서 지우므로 항상 비어 있다.
-- Debezium 이 WAL 에서 읽어 Kafka 로 보낸다 (ADR 0012). 열 이름은 Debezium 의 outbox 규칙을 따른다
create table outbox (
    id            uuid         primary key,
    aggregatetype varchar(50)  not null, -- 토픽: eodiya.<aggregatetype>
    aggregateid   varchar(100) not null, -- 키. 같은 키의 이벤트는 순서를 지킨다
    type          varchar(100) not null,
    payload       text         not null
);

-- 지우는 것은 보내지 않는다
create publication eodiya_outbox for table outbox with (publish = 'insert');
