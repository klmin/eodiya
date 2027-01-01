package com.klmin.eodiya.report.adapter.out.persistence

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Modifying
import org.springframework.data.jpa.repository.Query
import java.time.Instant
import java.util.UUID

internal interface ReportJpaRepository : JpaRepository<ReportJpaEntity, UUID> {

    @Query("select * from reports where mailed_at is null order by reported_at limit 1 for update skip locked", nativeQuery = true)
    fun findNextForUpdate(): ReportJpaEntity?

    @Modifying
    @Query("update ReportJpaEntity r set r.mailedAt = :mailedAt where r.id = :id")
    fun markMailed(id: UUID, mailedAt: Instant)

    @Modifying
    @Query("delete from ReportJpaEntity r where r.id = :id")
    fun deleteIfPresent(id: UUID)

    @Modifying
    @Query("delete from ReportJpaEntity r where r.mailedAt < :time")
    fun deleteMailedBefore(time: Instant): Int
}
