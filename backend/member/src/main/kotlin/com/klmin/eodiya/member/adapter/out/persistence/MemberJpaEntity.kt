package com.klmin.eodiya.member.adapter.out.persistence

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "members")
internal class MemberJpaEntity(id: UUID, issuer: String?, subject: String?, nickname: String, createdAt: Instant) {

    @Id
    var id: UUID = id
        protected set

    @Column(length = 200)
    var issuer: String? = issuer
        protected set

    @Column(length = 255)
    var subject: String? = subject
        protected set

    @Column(nullable = false, length = 20)
    var nickname: String = nickname
        protected set

    @Column(name = "created_at", nullable = false)
    var createdAt: Instant = createdAt
        protected set

    @Column(name = "withdrawn_at")
    var withdrawnAt: Instant? = null
        protected set

    fun update(issuer: String?, subject: String?, nickname: String, withdrawnAt: Instant?) {
        this.issuer = issuer
        this.subject = subject
        this.nickname = nickname
        this.withdrawnAt = withdrawnAt
    }
}
