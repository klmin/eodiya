package com.klmin.eodiya.member.adapter.out.persistence

import com.klmin.eodiya.member.application.port.out.MemberStatsPort
import com.klmin.eodiya.member.domain.DailyJoined
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Component
import java.time.LocalDate
import java.time.ZoneId

@Component
internal class MemberStatsAdapter(private val jdbcClient: JdbcClient) : MemberStatsPort {

    override fun countMembers(): Int = count("select count(*) from members where withdrawn_at is null")

    override fun countSuspended(): Int = count("select count(*) from suspensions")

    private fun count(sql: String): Int = jdbcClient.sql(sql).query(Int::class.java).single()

    override fun countJoined(from: LocalDate, zone: ZoneId): List<DailyJoined> = jdbcClient.sql(
        """
        select cast(created_at at time zone :zone as date) as date, count(*) as count from members
        where created_at >= :from group by 1
        """,
    )
        .param("zone", zone.id)
        .param("from", from.atStartOfDay(zone).toOffsetDateTime())
        .query { row, _ -> DailyJoined(row.getObject("date", LocalDate::class.java), row.getInt("count")) }
        .list()
}
