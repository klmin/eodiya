package com.klmin.eodiya.location.adapter.out.http

import com.klmin.eodiya.common.config.externalRestClient
import com.klmin.eodiya.common.error.UnavailableException
import com.klmin.eodiya.common.security.InternalApiKey
import com.klmin.eodiya.location.application.port.out.PresenceResult
import com.klmin.eodiya.location.application.port.out.RoomPort
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import org.springframework.web.client.RestClientException
import org.springframework.web.client.body
import java.time.Duration
import java.util.UUID

@Component
internal class HttpRoomAdapter(@Value("\${eodiya.room-url}") roomUrl: String, key: InternalApiKey) : RoomPort {

    private val rooms = externalRestClient(connectTimeout = Duration.ofSeconds(1), readTimeout = Duration.ofSeconds(3))
        .baseUrl(roomUrl)
        .defaultHeader(InternalApiKey.HEADER, key.value)
        .build()

    override fun getPresence(roomId: UUID): PresenceResult = asking {
        checkNotNull(rooms.get().uri("/internal/rooms/{roomId}/presence", roomId).retrieve().body<PresenceResult>())
    }

    override fun say(roomId: UUID, memberId: UUID, text: String) = asking {
        rooms.post().uri("/internal/rooms/{roomId}/messages", roomId).body(Message(memberId, text)).retrieve().toBodilessEntity()
        Unit
    }

    private fun <T> asking(call: () -> T): T = try {
        call()
    } catch (e: RestClientException) {
        throw UnavailableException("잠시 후 다시 시도해 주세요.", "room: ${e.javaClass.simpleName}")
    }

    private data class Message(val senderId: UUID, val text: String)
}
