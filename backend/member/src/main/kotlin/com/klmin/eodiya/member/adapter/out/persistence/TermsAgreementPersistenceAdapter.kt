package com.klmin.eodiya.member.adapter.out.persistence

import com.klmin.eodiya.member.application.port.out.TermsAgreementPort
import org.springframework.jdbc.core.simple.JdbcClient
import org.springframework.stereotype.Component
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

@Component
internal class TermsAgreementPersistenceAdapter(private val jdbcClient: JdbcClient) : TermsAgreementPort {

    override fun save(memberId: UUID, version: String, agreedAt: Instant) {
        jdbcClient.sql("insert into terms_agreements (member_id, version, agreed_at) values (?, ?, ?) on conflict do nothing")
            .params(memberId, version, agreedAt.atOffset(ZoneOffset.UTC))
            .update()
    }

    override fun exists(memberId: UUID, version: String): Boolean = jdbcClient.sql("select exists(select 1 from terms_agreements where member_id = ? and version = ?)")
        .params(memberId, version)
        .query(Boolean::class.java)
        .single()
}
