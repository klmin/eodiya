package com.klmin.eodiya.room.adapter.out.persistence

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import java.util.UUID

internal interface ReadReceiptsOffJpaRepository : JpaRepository<ReadReceiptsOffJpaEntity, UUID> {
    @Modifying
    @Query("insert into ReadReceiptsOffJpaEntity (memberId) values (:memberId) on conflict do nothing")
    fun insertIfAbsent(memberId: UUID): Int

    @Modifying
    @Query("delete from ReadReceiptsOffJpaEntity r where r.memberId = :memberId")
    fun deleteExactly(memberId: UUID): Int
}
