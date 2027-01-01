package com.klmin.eodiya.member.application.service

import com.klmin.eodiya.member.application.port.`in`.CountMembersUseCase
import com.klmin.eodiya.member.application.port.out.MemberStatsPort
import com.klmin.eodiya.member.domain.DailyJoined
import com.klmin.eodiya.member.domain.MemberStats
import org.springframework.stereotype.Service
import org.springframework.transaction.annotation.Transactional
import java.time.Clock
import java.time.ZoneId

@Service
@Transactional(readOnly = true)
class MemberStatsService(private val memberStatsPort: MemberStatsPort, private val clock: Clock) : CountMembersUseCase {

    override fun count(days: Int): MemberStats {
        val today = clock.instant().atZone(SEOUL).toLocalDate()
        val counted = memberStatsPort.countJoined(today.minusDays(days - 1L), SEOUL).associateBy { it.date }
        val joined = List(days) { today.minusDays(it.toLong()) }.map { counted[it] ?: DailyJoined(it, 0) }
        return MemberStats(memberStatsPort.countMembers(), memberStatsPort.countSuspended(), joined)
    }

    private companion object {
        val SEOUL: ZoneId = ZoneId.of("Asia/Seoul")
    }
}
