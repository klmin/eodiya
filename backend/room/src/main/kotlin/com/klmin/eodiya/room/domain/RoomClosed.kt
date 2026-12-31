package com.klmin.eodiya.room.domain

import java.util.UUID

/** 방이 없어졌다. 없애는 트랜잭션 안에서 나온다. 방에 딸린 것을 가진 기능이 받아 지운다. */
data class RoomClosed(val roomId: UUID)
