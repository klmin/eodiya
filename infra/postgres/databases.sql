-- PostgreSQL 한 대에 서비스마다 데이터베이스를 따로 둔다 (ADR 0012). core 의 것은 POSTGRES_DB 가 만든다.
-- 볼륨이 비어 있을 때 컨테이너가 한 번 돌리고, 로컬에서는 bootRun 이 매번 돌린다. 이미 있으면 그대로 둔다
select 'create database push' where not exists (select from pg_database where datname = 'push')
\gexec
