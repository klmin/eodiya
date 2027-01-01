package com.klmin.eodiya.chat.adapter.out.persistence

import com.klmin.eodiya.chat.application.port.out.ChatStatsPort
import com.klmin.eodiya.chat.domain.DailyChat
import com.klmin.eodiya.common.jooq.tables.references.CHAT_MESSAGES
import org.jooq.DSLContext
import org.jooq.impl.DSL
import org.springframework.stereotype.Component
import java.time.LocalDate
import java.time.ZoneId

@Component
internal class ChatStatsAdapter(private val dsl: DSLContext) : ChatStatsPort {

    override fun countDaily(from: LocalDate, zone: ZoneId): List<DailyChat> = with(CHAT_MESSAGES) {
        val date = DSL.field("cast({0} at time zone {1} as date)", LocalDate::class.java, SENT_AT, DSL.inline(zone.id))
        val (messages, senders, rooms) = Triple(DSL.count(), DSL.countDistinct(SENDER_ID), DSL.countDistinct(ROOM_ID))
        dsl.select(date, messages, senders, rooms)
            .from(this)
            .where(SENT_AT.ge(from.atStartOfDay(zone).toOffsetDateTime()))
            .groupBy(date)
            .fetch { DailyChat(it[date], it[messages], it[senders], it[rooms]) }
    }
}
