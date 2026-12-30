package com.klmin.eodiya.block.adapter.out.persistence

import jakarta.persistence.Column
import jakarta.persistence.Embeddable
import jakarta.persistence.EmbeddedId
import jakarta.persistence.Entity
import jakarta.persistence.Table
import java.io.Serializable
import java.util.UUID

@Entity
@Table(name = "member_blocks")
internal class BlockJpaEntity(id: BlockId) {

    @EmbeddedId
    var id: BlockId = id
        protected set
}

@Embeddable
internal data class BlockId(
    @Column(name = "blocker_id") val blockerId: UUID,
    @Column(name = "blocked_id") val blockedId: UUID,
) : Serializable
