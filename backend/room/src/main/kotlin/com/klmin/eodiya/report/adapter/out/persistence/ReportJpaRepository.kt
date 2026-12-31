package com.klmin.eodiya.report.adapter.out.persistence

import org.springframework.data.jpa.repository.JpaRepository
import org.springframework.data.jpa.repository.Query
import java.util.UUID

internal interface ReportJpaRepository : JpaRepository<ReportJpaEntity, UUID> {

    @Query("select * from reports order by reported_at limit 1 for update skip locked", nativeQuery = true)
    fun findNextForUpdate(): ReportJpaEntity?
}
