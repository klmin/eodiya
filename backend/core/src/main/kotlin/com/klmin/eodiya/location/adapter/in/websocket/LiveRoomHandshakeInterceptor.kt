package com.klmin.eodiya.location.adapter.`in`.websocket

import org.springframework.http.HttpStatus
import org.springframework.http.server.ServerHttpRequest
import org.springframework.http.server.ServerHttpResponse
import org.springframework.http.server.ServletServerHttpRequest
import org.springframework.web.servlet.HandlerMapping
import org.springframework.web.socket.WebSocketHandler
import org.springframework.web.socket.server.HandshakeInterceptor
import java.util.UUID

/** 연결 주소의 방 id 와 로그인 세션 id 를 연결에 붙인다. 로그인 여부는 앞의 Spring Security 가 이미 확인했다. */
internal class LiveRoomHandshakeInterceptor : HandshakeInterceptor {

    override fun beforeHandshake(
        request: ServerHttpRequest,
        response: ServerHttpResponse,
        wsHandler: WebSocketHandler,
        attributes: MutableMap<String, Any>,
    ): Boolean {
        val servletRequest = (request as ServletServerHttpRequest).servletRequest
        val variables = servletRequest.getAttribute(HandlerMapping.URI_TEMPLATE_VARIABLES_ATTRIBUTE) as Map<*, *>
        val roomId = runCatching { UUID.fromString(variables["roomId"].toString()) }.getOrNull()
        val sessionId = servletRequest.getSession(false)?.id
        if (roomId == null || sessionId == null) {
            response.setStatusCode(HttpStatus.BAD_REQUEST)
            return false
        }
        attributes[ROOM_ID] = roomId
        attributes[SESSION_ID] = sessionId
        return true
    }

    override fun afterHandshake(request: ServerHttpRequest, response: ServerHttpResponse, wsHandler: WebSocketHandler, exception: Exception?) = Unit

    companion object {
        const val ROOM_ID = "roomId"
        const val SESSION_ID = "loginSessionId"
    }
}
