package com.klmin.eodiya.member.adapter.out.persistence

import org.springframework.data.jpa.repository.JpaRepository
import java.util.UUID

internal interface MemberJpaRepository : JpaRepository<MemberJpaEntity, UUID> {
    fun findByEmail(email: String): MemberJpaEntity?
}
