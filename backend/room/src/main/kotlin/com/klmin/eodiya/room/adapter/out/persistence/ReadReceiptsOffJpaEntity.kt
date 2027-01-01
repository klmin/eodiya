package com.klmin.eodiya.room.adapter.out.persistence

import jakarta.persistence.Column
import jakarta.persistence.Entity
import jakarta.persistence.Id
import jakarta.persistence.Table
import java.util.UUID

@Entity
@Table(name = "read_receipts_off")
internal class ReadReceiptsOffJpaEntity(memberId: UUID) {

    @Id
    @Column(name = "member_id")
    var memberId: UUID = memberId
        protected set
}
