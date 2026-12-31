package com.klmin.eodiya.poll.domain

import com.klmin.eodiya.common.error.DomainValidationException
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import java.util.UUID

class PollTest {

    @Test
    fun rejectsBadQuestionAndOptions() {
        listOf("", "\u0000 ", "가".repeat(101)).forEach { question ->
            assertThatThrownBy { open(question = question) }.isInstanceOf(DomainValidationException::class.java)
        }
        listOf(listOf("강남"), List(11) { "$it" }, listOf("강남", " "), listOf("강남", "가".repeat(51)), listOf("강남", " 강남 ")).forEach { options ->
            assertThatThrownBy { open(options = options) }.isInstanceOf(DomainValidationException::class.java)
        }
        assertThat(open(options = listOf(" 강남 ", "홍대")).options).containsExactly("강남", "홍대")
    }

    @Test
    fun rejectsChoicesThatDoNotExist() {
        val poll = open()
        poll.validate(setOf(0, 1))
        poll.validate(emptySet())
        listOf(setOf(2), setOf(0, -1)).forEach {
            assertThatThrownBy { poll.validate(it) }.isInstanceOf(DomainValidationException::class.java)
        }
    }

    @Test
    fun describesTheMostChosenFirst() {
        val poll = open(options = listOf("강남", "홍대", "잠실"))
        assertThat(poll.describeResult(listOf(setOf(1, 2), setOf(1)))).isEqualTo("🗳️ 투표를 마쳤어요: 어디서 볼까\n· 홍대 2명\n· 잠실 1명\n· 강남 0명")
    }

    private fun open(question: String = "어디서 볼까", options: List<String> = listOf("강남", "홍대")) = Poll.open(UUID.randomUUID(), UUID.randomUUID(), question, options)
}
