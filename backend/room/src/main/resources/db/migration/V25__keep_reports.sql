-- 운영자가 화면에서 처리할 때까지 신고를 둔다 (ADR 0047). 메일로 보낸 때. 비어 있으면 아직 보내지 않았다
alter table reports add column mailed_at timestamptz;
