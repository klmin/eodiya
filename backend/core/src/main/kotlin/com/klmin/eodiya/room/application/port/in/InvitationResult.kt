package com.klmin.eodiya.room.application.port.`in`

/** 아직 참여하지 않은 사람에게 보이는 방. 참여자가 누구인지는 넣지 않는다. */
data class InvitationResult(val roomName: String, val ownerNickname: String, val participantCount: Int)
