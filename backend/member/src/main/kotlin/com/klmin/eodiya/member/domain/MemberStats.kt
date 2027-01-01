package com.klmin.eodiya.member.domain

import java.time.LocalDate

/** 회원의 수. joined 는 그날 가입한 사람이고, 그 뒤에 탈퇴했어도 센다. */
data class MemberStats(val members: Int, val suspended: Int, val joined: List<DailyJoined>)

data class DailyJoined(val date: LocalDate, val count: Int)
