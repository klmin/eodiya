package com.klmin.eodiya.common.config

/** 방이 바뀌었다고 이 서비스의 서버끼리 알리는 Redis 채널. 내용은 방 id 뿐이다. */
const val LIVE_ROOM_CHANNEL = "eodiya:live-room"

/** 로그인이 끝났다고 알리는 채널. 내용은 로그인 id 뿐이다. */
const val LOGIN_ENDED_CHANNEL = "eodiya:login-ended"
