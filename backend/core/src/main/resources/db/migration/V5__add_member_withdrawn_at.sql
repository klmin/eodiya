-- 탈퇴한 회원. 보낸 메시지가 가리키므로 행은 남기고 이메일·비밀번호·닉네임만 지운다 (ADR 0011)
ALTER TABLE members ADD COLUMN withdrawn_at timestamptz;
