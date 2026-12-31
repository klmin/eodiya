package com.klmin.eodiya.chat.domain

import com.klmin.eodiya.common.error.DomainValidationException
import com.klmin.eodiya.common.error.ForbiddenException
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import java.time.Instant
import java.util.UUID

class ChatMessageTest {

    @Test
    fun trimsAndKeepsLineBreaks() {
        assertThat(send("  어디야?\n나 도착\u0000 ").text).isEqualTo("어디야?\n나 도착")
    }

    @Test
    fun rejectsEmptyAndTooLongText() {
        listOf("", " \n ", "\u0000", "가".repeat(1001)).forEach {
            assertThatThrownBy { send(it) }.isInstanceOf(DomainValidationException::class.java)
        }
        assertThat(send("가".repeat(1000)).text).hasSize(1000)
    }

    @Test
    fun onlyTheSenderDeletesAndNothingOfTheTextRemains() {
        val message = ChatMessage.send(UUID.randomUUID(), UUID.randomUUID(), 2, sender, "비밀이야기", Instant.EPOCH, replyToSeq = 1, requestId = UUID.randomUUID())
        assertThatThrownBy { message.delete(UUID.randomUUID()) }.isInstanceOf(ForbiddenException::class.java)

        val deleted = message.delete(sender)

        assertThat(deleted.deleted).isTrue()
        assertThat(deleted.text).isEmpty()
        assertThat(deleted.replyToSeq).isNull()
        assertThat(deleted.requestId).isEqualTo(message.requestId)
        assertThat(deleted.seq).isEqualTo(message.seq)
        assertThat(deleted.delete(sender)).isSameAs(deleted)
    }

    @Test
    fun findsWhoIsCalledByNickname() {
        val names = listOf("민", "민수", "강남 사는 지우", "지우", "지우", "a.com").associateBy { UUID.randomUUID() }
        fun called(text: String) = send(text).mentioned(names).map(names::getValue).sorted()

        assertThat(called("@민 어디야?")).containsExactly("민")
        // 긴 쪽이 먼저고, 말이 이어져도 된다
        assertThat(called("@민수야 @강남 사는 지우\n@민")).containsExactly("강남 사는 지우", "민", "민수")
        assertThat(called("@지우")).containsExactly("지우", "지우")
        listOf("민수 어디야", "me@a.com", "@ 민", "@모르는사람", "@").forEach { assertThat(called(it)).isEmpty() }
    }

    private val sender = UUID.randomUUID()

    private fun send(text: String) = ChatMessage.send(UUID.randomUUID(), UUID.randomUUID(), 1, sender, text, Instant.EPOCH)
}
