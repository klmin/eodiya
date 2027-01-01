package com.klmin.eodiya.member.adapter.out.persistence

import com.klmin.eodiya.member.application.port.out.SuspensionPort
import com.klmin.eodiya.member.domain.Account
import com.klmin.eodiya.member.domain.SuspendedMember
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Component
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneOffset
import java.util.UUID

@Component
internal class SuspensionPersistenceAdapter(private val jdbcClient: JdbcClient) : SuspensionPort {

    override fun save(account: Account, suspendedAt: Instant) {
        jdbcClient.sql("insert into suspensions (issuer, subject, suspended_at) values (?, ?, ?) on conflict do nothing")
            .params(account.issuer, account.subject, suspendedAt.atOffset(ZoneOffset.UTC))
            .update()
    }

    override fun delete(account: Account) {
        jdbcClient.sql("delete from suspensions where issuer = ? and subject = ?").params(account.issuer, account.subject).update()
    }

    override fun exists(memberId: UUID): Boolean = jdbcClient.sql("select exists(select 1 from suspensions join members using (issuer, subject) where id = ?)")
        .param(memberId)
        .query(Boolean::class.java)
        .single()

    override fun findAll(before: UUID?, limit: Int): List<SuspendedMember> = jdbcClient.sql(
        """
        select id, nickname, suspended_at from suspensions join members using (issuer, subject)
        where cast(:before as uuid) is null or id < :before
        order by id desc limit :limit
        """,
    )
        .param("before", before)
        .param("limit", limit)
        .query { row, _ -> SuspendedMember(row.getObject("id", UUID::class.java), row.getString("nickname"), row.getObject("suspended_at", OffsetDateTime::class.java).toInstant()) }
        .list()
}
