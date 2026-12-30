package com.klmin.eodiya.room.application

import com.klmin.eodiya.common.error.NotFoundException

// 참여자가 아닌 사람에게도 같은 응답을 준다. 방이 있는지조차 알려 주지 않는다
class RoomNotFoundException : NotFoundException("방을 찾을 수 없습니다.")
