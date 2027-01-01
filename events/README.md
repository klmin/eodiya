# 이벤트

서비스끼리 Kafka 로 주고받는 이벤트의 형식. 파일 하나가 이벤트 하나의 예시이고, 보내는 쪽과 받는 쪽의 테스트가 같은 파일을 읽는다.
규칙과 이유는 [ADR 0012](../docs/adr/0012-service-split.md).

| 이벤트 | 토픽 | 키 | 보내는 쪽 | 받는 쪽 | 언제 |
|---|---|---|---|---|---|
| [`message-sent.v1`](message-sent.v1.json) | `eodiya.chat` (1시간 보관) | 방 id | chat | push, location | 메시지가 저장됐다. `recipientIds` 는 그 순간의 참여자에서 보낸 사람, 보낸 사람을 차단한 사람, 이 방의 알림을 끈 사람을 뺀 것, `mentionedIds` 는 메시지에서 `@닉네임` 으로 부른 사람(알림을 껐어도 들어 있고, 보낸 사람을 차단했으면 없다. 없으면 빈 것으로 본다), `preview` 는 앞 100자 |
| [`message-deleted.v1`](message-deleted.v1.json) | `eodiya.chat` | 방 id | chat | location | 보낸 사람이 메시지를 지웠다. 열려 있는 화면이 다시 읽게 한다. 이미 지운 것을 다시 지우면 알리지 않는다 |
| [`messages-read.v1`](messages-read.v1.json) | `eodiya.chat` | 방 id | chat | location | 참여자가 새로 읽었다. 열려 있는 화면의 읽은 수를 바꾼다. 누가 어디까지 읽었는지는 싣지 않는다. 이미 읽은 곳을 다시 읽은 것은 알리지 않는다 |
| [`reactions-changed.v1`](reactions-changed.v1.json) | `eodiya.chat` | 방 id | chat | location | 이미 있던 메시지의 반응이나 글이 바뀌었다. 열려 있는 화면이 다시 읽게 한다. 누가 무엇을 바꿨는지는 싣지 않는다 |
| [`appointment-soon.v1`](appointment-soon.v1.json) | `eodiya.appointment` (1시간 보관) | 방 id | appointment | push | 약속이 다가온다. 시작 2시간, 1시간, 30분, 10분 전마다 그때를 고른 사람이 있으면 알리고, 시각을 바꾸면 다시 알린다. `recipientIds` 는 그때를 고른 참여자에서 이 방의 알림을 끈 사람과 못 간다고 답한 사람을 뺀 것, `place` 는 사람이 쓴 글이다 |
| [`login-ended.v1`](login-ended.v1.json) | `eodiya.login` (7일 보관) | 회원 id | member | push, location | 로그아웃(로그인 서버나 다른 서비스에서 한 것도), 탈퇴, 같은 브라우저에서 다시 로그인, 로그인한 지 7일로 로그인이 끝난다. 그냥 오래 쓰지 않아 끝난 것은 알리지 않는다. `loginIds` 는 신원 토큰의 `sid` 와 같은 값 |
| [`member-saved.v1`](member-saved.v1.json) | `eodiya.member` (회원마다 마지막 것만) | 회원 id | member | room | 가입했거나 닉네임을 바꿨다. 이름의 사본을 맞춘다 |
| [`member-withdrawn.v1`](member-withdrawn.v1.json) | `eodiya.member` | 회원 id | member | room | 탈퇴했다. 모든 방에서 나가고 이름을 지운다. 이 뒤로 그 회원의 이벤트는 없다 |
| [`participant-joined.v1`](participant-joined.v1.json) | `eodiya.room` (7일 보관) | 방 id | room | location | 방에 새로 들어왔다. 이미 있는 사람이 링크를 다시 누른 것은 알리지 않는다 |
| [`participants-left.v1`](participants-left.v1.json) | `eodiya.room` | 방 id | room | location | 나감, 내보냄, 방 삭제, 탈퇴로 방에서 빠졌다. 방이 없어지면 모두가 들어간다. `joinedAt` 은 끝난 참여가 언제 시작한 것인지. 다시 들어온 뒤의 것과 가린다 |
| [`room-renamed.v1`](room-renamed.v1.json) | `eodiya.room` | 방 id | room | location | 방장이 이름을 바꿨다. 열려 있는 화면에 바로 보이게 한다. 이름은 싣지 않는다 |
| [`room-owner-changed.v1`](room-owner-changed.v1.json) | `eodiya.room` | 방 id | room | location | 방장이 다른 사람에게 넘겼다. 새 방장의 열린 화면에 할 수 있는 일이 바로 보이게 한다. 누구인지는 싣지 않는다. 방장이 나가서 바뀐 것은 `participants-left` 로 안다 |
| [`visibility-changed.v1`](visibility-changed.v1.json) | `eodiya.room` | 방 id | room | location | 같은 방의 누가 누구를 차단했거나 풀었다. 열려 있는 화면을 다시 계산한다. 누구인지는 싣지 않는다 |

- 헤더: `id`(이벤트 id), `eventType`(`message-sent.v1`)
- 보내기: 데이터를 바꾸는 트랜잭션에서 `Outbox.append` 를 부른다. 토픽은 보내는 쪽이 `NewTopic` Bean 으로 만든다. 자동으로 생기지 않는다
- 받기: 모르는 `eventType` 과 모르는 필드는 무시한다. 같은 이벤트가 두 번 와도 괜찮아야 한다
- 바꾸기: 필드는 더하기만 한다. 뜻이 바뀌면 `v2` 를 새로 만든다
- 좌표는 싣지 않는다. 내용을 로그에 남기지 않는다
