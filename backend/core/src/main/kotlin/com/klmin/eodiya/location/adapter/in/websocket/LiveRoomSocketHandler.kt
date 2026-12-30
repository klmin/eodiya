package com.klmin.eodiya.location.adapter.`in`.websocket

import com.klmin.eodiya.location.adapter.`in`.web.LiveRoomResponse
import com.klmin.eodiya.location.application.port.`in`.ViewLiveRoomUseCase
import com.klmin.eodiya.location.domain.LiveRoom
import org.slf4j.LoggerFactory
import org.springframework.scheduling.annotation.Scheduled
import org.springframework.security.core.Authentication
import org.springframework.session.SessionRepository
import org.springframework.stereotype.Component
import org.springframework.web.socket.CloseStatus
import org.springframework.web.socket.TextMessage
import org.springframework.web.socket.WebSocketSession
import org.springframework.web.socket.handler.ConcurrentWebSocketSessionDecorator
import org.springframework.web.socket.handler.TextWebSocketHandler
import tools.jackson.databind.json.JsonMapper
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/** 이 서버에 연결된 사람들에게 방의 현재 상태를 보낸다. 보낼 때마다 참여와 공유 여부를 새로 확인한다. */
@Component
class LiveRoomSocketHandler(
    private val viewLiveRoomUseCase: ViewLiveRoomUseCase,
    private val sessionRepository: SessionRepository<*>,
    private val jsonMapper: JsonMapper,
) : TextWebSocketHandler() {

    private class Connection(val socket: WebSocketSession, val viewerId: UUID, val loginSessionId: String)

    // 방 id -> 연결 id -> 연결. 방마다 이 맵을 잠그고 읽어서 보내므로 늦게 읽은 상태가 항상 나중에 도착한다
    private val rooms = ConcurrentHashMap<UUID, ConcurrentHashMap<String, Connection>>()

    override fun afterConnectionEstablished(session: WebSocketSession) {
        val connection = Connection(
            ConcurrentWebSocketSessionDecorator(session, SEND_TIME_LIMIT_MS, SEND_BUFFER_BYTES),
            (session.principal as Authentication).principal as UUID,
            session.attributes.getValue(LiveRoomHandshakeInterceptor.SESSION_ID) as String,
        )
        val roomId = session.roomId()
        rooms.compute(roomId) { _, connections -> (connections ?: ConcurrentHashMap()).also { it[session.id] = connection } }
        push(roomId)
    }

    override fun afterConnectionClosed(session: WebSocketSession, status: CloseStatus) {
        rooms.computeIfPresent(session.roomId()) { _, connections ->
            connections.remove(session.id)
            connections.takeIf { it.isNotEmpty() }
        }
    }

    // 바꾸는 요청은 HTTP 로만 받는다
    override fun handleTextMessage(session: WebSocketSession, message: TextMessage) = session.close(CloseStatus.NOT_ACCEPTABLE)

    fun push(roomId: UUID) {
        val connections = rooms[roomId] ?: return
        synchronized(connections) {
            val room = viewLiveRoomUseCase.snapshot(roomId)
            connections.values.forEach { it.send(room) }
        }
    }

    /**
     * 로그아웃했거나 만료된 세션의 연결을 닫고, 나머지에는 현재 상태를 다시 보낸다.
     * 공유 시간이 끝난 것과 놓친 알림이 이때 반영되고, 프록시가 조용한 연결을 끊는 것도 막는다.
     */
    @Scheduled(fixedDelay = HEARTBEAT_MS)
    fun heartbeat() {
        rooms.forEach { (roomId, connections) ->
            // 한 방에서 실패해도 나머지 방은 보낸다
            try {
                connections.values
                    .filter { sessionRepository.findById(it.loginSessionId) == null }
                    .forEach { it.quietly { socket.close(CloseStatus.POLICY_VIOLATION) } }
                push(roomId)
            } catch (e: Exception) {
                log.warn("live room heartbeat failed: roomId={}, error={}", roomId, e.javaClass.simpleName)
            }
        }
    }

    private fun Connection.send(room: LiveRoom) = quietly {
        val view = room.viewedBy(viewerId)
        if (view == null) {
            socket.close(CloseStatus.POLICY_VIOLATION)
        } else {
            socket.sendMessage(TextMessage(jsonMapper.writeValueAsString(LiveRoomResponse.from(view))))
        }
    }

    // 한 사람의 연결 문제로 다른 사람에게 보내는 일이 멈추지 않게 한다
    private fun Connection.quietly(action: Connection.() -> Unit) {
        try {
            action()
        } catch (e: Exception) {
            log.debug("live socket failed: {}", e.javaClass.simpleName)
            runCatching { socket.close(CloseStatus.SESSION_NOT_RELIABLE) }
        }
    }

    private fun WebSocketSession.roomId() = attributes.getValue(LiveRoomHandshakeInterceptor.ROOM_ID) as UUID

    private companion object {
        private val log = LoggerFactory.getLogger(LiveRoomSocketHandler::class.java)
        const val SEND_TIME_LIMIT_MS = 5_000
        const val SEND_BUFFER_BYTES = 64 * 1024
        const val HEARTBEAT_MS = 25_000L
    }
}
