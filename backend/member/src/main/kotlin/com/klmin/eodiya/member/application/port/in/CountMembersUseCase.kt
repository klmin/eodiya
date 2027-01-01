package com.klmin.eodiya.member.application.port.`in`

import com.klmin.eodiya.member.domain.MemberStats

interface CountMembersUseCase {
    /** 가입한 수는 오늘까지 최근 며칠을 최근 날부터. 아무도 오지 않은 날은 0 이다. 날은 한국 시간으로 나눈다. */
    fun count(days: Int = 14): MemberStats
}
