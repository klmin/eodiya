package com.klmin.eodiya.location.adapter.`in`.websocket

import com.klmin.eodiya.common.config.LIVE_ROOM_CHANNEL
import com.klmin.eodiya.common.config.LOGIN_ENDED_CHANNEL
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.data.redis.connection.RedisConnectionFactory
import org.springframework.data.redis.listener.ChannelTopic
import org.springframework.data.redis.listener.RedisMessageListenerContainer
import org.springframework.scheduling.annotation.EnableScheduling
import org.springframework.web.socket.config.annotation.EnableWebSocket
import org.springframework.web.socket.config.annotation.WebSocketConfigurer
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry
import java.util.UUID

/**
 * WebSocket 은 서버가 방의 현재 상태를 밀어 주는 데만 쓴다. 바꾸는 요청은 모두 HTTP 다 (ADR 0003).
 * 허용 Origin 을 따로 적지 않으면 같은 출처만 받는다. 다른 사이트가 사용자의 쿠키로 연결하는 것을 막는다.
 */
@Configuration(proxyBeanMethods = false)
@EnableWebSocket
@EnableScheduling
class LiveRoomSocketConfig(private val handler: LiveRoomSocketHandler) : WebSocketConfigurer {

    override fun registerWebSocketHandlers(registry: WebSocketHandlerRegistry) {
        registry.addHandler(handler, "/api/ws/rooms/{roomId}").addInterceptors(LiveRoomHandshakeInterceptor())
    }

    @Bean
    fun liveRoomListener(connectionFactory: RedisConnectionFactory) = RedisMessageListenerContainer().apply {
        setConnectionFactory(connectionFactory)
        addMessageListener({ message, _ -> handler.push(UUID.fromString(String(message.body))) }, ChannelTopic(LIVE_ROOM_CHANNEL))
        addMessageListener({ message, _ -> handler.closeLogin(String(message.body)) }, ChannelTopic(LOGIN_ENDED_CHANNEL))
    }
}
