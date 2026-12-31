package com.klmin.eodiya.chat.adapter.out.persistence

import com.klmin.eodiya.chat.application.port.out.ReactionPort
import com.klmin.eodiya.chat.domain.Reaction
import org.springframework.data.repository.findByIdOrNull
import org.springframework.stereotype.Component
import java.util.UUID

@Component
internal class ReactionPersistenceAdapter(private val repository: ReactionJpaRepository) : ReactionPort {

    override fun findAll(roomId: UUID, seqs: Collection<Long>): Map<Long, Map<UUID, Reaction>> = repository.findAll(roomId, seqs)
        .groupBy({ it.id.seq }, { it.id.memberId to it.reaction })
        .mapValues { it.value.toMap() }

    // 방 행을 잠근 뒤에 불러, 찾고 저장하는 사이에 바뀌지 않는다
    override fun save(roomId: UUID, seq: Long, memberId: UUID, reaction: Reaction): Boolean {
        val id = ReactionId(roomId, seq, memberId)
        if (repository.findByIdOrNull(id)?.reaction == reaction) return false
        repository.save(ReactionJpaEntity(id, reaction))
        return true
    }

    override fun delete(roomId: UUID, seq: Long, memberId: UUID): Boolean {
        val found = repository.findByIdOrNull(ReactionId(roomId, seq, memberId)) ?: return false
        repository.delete(found)
        return true
    }

    override fun deleteAll(roomId: UUID, seq: Long) = repository.deleteAll(roomId, seq)
}
