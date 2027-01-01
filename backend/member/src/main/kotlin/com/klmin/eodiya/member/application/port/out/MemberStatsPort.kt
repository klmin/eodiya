package com.klmin.eodiya.member.application.port.out

import com.klmin.eodiya.member.domain.DailyJoined
import java.time.LocalDate
import java.time.ZoneId

interface MemberStatsPort {
    /** 탈퇴하지 않은 회원. */
    fun countMembers(): Int

    /** 이용을 막은 계정. */
    fun countSuspended(): Int

    /** from 부터의 날마다 센다. 아무도 오지 않은 날은 빠진다. */
    fun countJoined(from: LocalDate, zone: ZoneId): List<DailyJoined>
}
