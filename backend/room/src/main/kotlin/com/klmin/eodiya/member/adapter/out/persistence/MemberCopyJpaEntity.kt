package com.klmin.eodiya.member.adapter.out.persistence

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.util.UUID

@Entity
@Table(name = "members")
internal class MemberCopyJpaEntity(id: UUID, nickname: String, withdrawn: Boolean) {

    @Id
    var id: UUID = id
        protected set

    @Column(nullable = false, length = 20)
    var nickname: String = nickname
        protected set

    @Column(nullable = false)
    var withdrawn: Boolean = withdrawn
        protected set
}
