package com.klmin.eodiya.member.adapter.out.persistence

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import java.util.UUID

internal interface MemberCopyJpaRepository : JpaRepository<MemberCopyJpaEntity, UUID> {
    @Modifying
    @Query(
        """
        insert into MemberCopyJpaEntity as m (id, nickname, withdrawn) values (:id, :nickname, false)
        on conflict (id) do update set nickname = excluded.nickname where m.withdrawn = false
        """,
    )
    fun saveUnlessWithdrawn(id: UUID, nickname: String)

    @Modifying
    @Query("insert into MemberCopyJpaEntity (id, nickname, withdrawn) values (:id, :nickname, false) on conflict (id) do nothing")
    fun saveIfAbsent(id: UUID, nickname: String)

    @Modifying
    @Query(
        """
        insert into MemberCopyJpaEntity (id, nickname, withdrawn) values (:id, :nickname, true)
        on conflict (id) do update set nickname = excluded.nickname, withdrawn = true
        """,
    )
    fun saveWithdrawn(id: UUID, nickname: String)
}
