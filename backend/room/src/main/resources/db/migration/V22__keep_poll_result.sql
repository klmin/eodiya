-- 마친 투표의 결과를 하루 보여 준다 (ADR 0044). 비어 있으면 하고 있는 투표다
alter table polls add column closed_at timestamptz;
