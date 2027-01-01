package com.klmin.eodiya

import com.klmin.eodiya.common.security.InternalApiKey
import com.klmin.eodiya.testing.answer
import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.time.Instant
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicLong

/** location 이 room 에 기대는 것: 방에 있는 사람, 도착 메시지. */
class FakeRoomService {
    class Room {
        @Volatile
        var name = "방"
        val participants = ConcurrentHashMap<UUID, Instant>()
        val blocks = CopyOnWriteArrayList<Pair<UUID, UUID>>()
        val messages = CopyOnWriteArrayList<String>()
        val deletedMessageCount = AtomicLong()
        val reactionChangeCount = AtomicLong()

        /** 비우면 읽은 곳을 모르는 예전 room 처럼 답한다. */
        val reads = ConcurrentHashMap<UUID, LongRange>()

        /** 읽음 표시를 끈 사람. */
        val receiptsOff: MutableSet<UUID> = ConcurrentHashMap.newKeySet()

        @Volatile
        var ownerId: UUID? = null
    }

    val rooms = ConcurrentHashMap<UUID, Room>()

    /** 물을 때마다 답하기 전에 부른다. true 면 실패한다. */
    @Volatile
    var failing: () -> Boolean = { false }

    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        executor = Executors.newVirtualThreadPerTaskExecutor()
        createContext("/internal/rooms/", ::answerRoom)
        start()
    }

    val url = "http://127.0.0.1:${server.address.port}"

    fun stop() = server.stop(0)

    private fun answerRoom(exchange: HttpExchange) {
        val (roomId, what) = exchange.requestURI.path.removePrefix("/internal/rooms/").split("/")
        val room = rooms[UUID.fromString(roomId)] ?: Room()
        when {
            failing() -> exchange.answer(500, "")

            exchange.requestHeaders.getFirst(InternalApiKey.HEADER) != "local-only" -> exchange.answer(401, "")

            what == "presence" -> {
                val participants = room.participants.entries.sortedBy { it.value }.joinToString { (id, joinedAt) -> """{"memberId":"$id","joinedAt":"$joinedAt"}""" }
                val blocks = room.blocks.joinToString { (blocker, blocked) -> """{"blockerId":"$blocker","blockedId":"$blocked"}""" }
                val reads = room.reads.entries.joinToString { (id, seqs) -> """{"memberId":"$id","after":${seqs.first - 1},"upTo":${seqs.last},"off":${id in room.receiptsOff}}""" }
                val readsField = if (room.reads.isEmpty()) "" else ""","reads":[$reads]"""
                exchange.answer(200, """{"participants":[$participants],"blocks":[$blocks],"ownerId":${room.ownerId?.let { "\"$it\"" }},"roomName":"${room.name}","latestMessageSeq":${room.messages.size},"deletedMessageCount":${room.deletedMessageCount},"reactionChangeCount":${room.reactionChangeCount}$readsField}""")
            }

            else -> {
                room.messages += exchange.requestBody.readAllBytes().decodeToString()
                exchange.answer(204, null)
            }
        }
    }
}
