package com.klmin.eodiya.member.adapter.out.persistence

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.time.Instant
import java.util.UUID

@Entity
@Table(name = "members")
internal class MemberJpaEntity(id: UUID, email: String, passwordHash: String, nickname: String, createdAt: Instant) {

    @Id
    var id: UUID = id
        protected set

    @Column(nullable = false, length = 254)
    var email: String = email
        protected set

    @Column(name = "password_hash", nullable = false, length = 200)
    var passwordHash: String = passwordHash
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

    fun update(email: String, passwordHash: String, nickname: String, withdrawnAt: Instant?) {
        this.email = email
        this.passwordHash = passwordHash
        this.nickname = nickname
        this.withdrawnAt = withdrawnAt
    }
}
