package com.klmin.eodiya.chat.adapter.out.persistence

import com.klmin.eodiya.chat.domain.Reaction
import jakarta.persistence.Column
import jakarta.persistence.Embeddable
import jakarta.persistence.EmbeddedId
import jakarta.persistence.Entity
import jakarta.persistence.EnumType
import jakarta.persistence.Enumerated
import jakarta.persistence.Table
import java.io.Serializable
import java.util.UUID

@Entity
@Table(name = "message_reactions")
internal class ReactionJpaEntity(id: ReactionId, reaction: Reaction) {

    @EmbeddedId
    var id: ReactionId = id
        protected set

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    var reaction: Reaction = reaction
        protected set
}

@Embeddable
internal data class ReactionId(
    @Column(name = "room_id") val roomId: UUID,
    @Column(name = "seq") val seq: Long,
    @Column(name = "member_id") val memberId: UUID,
) : Serializable
