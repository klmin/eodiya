package com.klmin.eodiya.chat.domain

import com.klmin.eodiya.common.error.DomainValidationException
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

    private fun send(text: String) = ChatMessage.send(UUID.randomUUID(), UUID.randomUUID(), 1, UUID.randomUUID(), text, Instant.EPOCH)
}
