package com.klmin.eodiya.poll.domain

import com.klmin.eodiya.common.error.DomainValidationException
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.Instant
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
    fun closesAtTheDeadline() {
        fun until(closesAt: Instant?) = open("어디서 볼까", listOf("강남", "홍대"), closesAt)
        listOf(NOW, NOW + Duration.ofDays(366)).forEach {
            assertThatThrownBy { until(it) }.isInstanceOf(DomainValidationException::class.java)
        }
        val poll = until(NOW.plusSeconds(60))
        assertThat(listOf(59L, 60L).map { poll.isDue(NOW.plusSeconds(it)) }).containsExactly(false, true)
        assertThat(until(null).isDue(Instant.MAX)).isFalse()
        assertThat(poll.describeResult(emptyList(), due = true)).startsWith("🗳️ 투표가 마감됐어요: 어디서 볼까\n")
    }

    @Test
    fun keepsTheResultForADay() {
        val closed = open("어디서 볼까", listOf("강남", "홍대"), NOW.plusSeconds(60)).close(NOW)
        assertThat(closed.isClosed).isTrue()
        assertThat(closed.isDue(NOW.plusSeconds(60))).isFalse()
        assertThat(listOf(Duration.ofDays(1).minusSeconds(1), Duration.ofDays(1)).map { closed.isOver(NOW + it) }).containsExactly(false, true)
        assertThat(open().isOver(Instant.MAX)).isFalse()
    }

    @Test
    fun describesTheMostChosenFirst() {
        val poll = open(options = listOf("강남", "홍대", "잠실"))
        assertThat(poll.describeResult(listOf(setOf(1, 2), setOf(1)))).isEqualTo("🗳️ 투표를 마쳤어요: 어디서 볼까\n· 홍대 2명\n· 잠실 1명\n· 강남 0명")
    }

    private fun open(question: String = "어디서 볼까", options: List<String> = listOf("강남", "홍대")) = open(question, options, closesAt = null)

    private fun open(question: String, options: List<String>, closesAt: Instant?) = Poll.open(UUID.randomUUID(), UUID.randomUUID(), question, options, UUID.randomUUID(), closesAt, NOW)

    private companion object {
        val NOW: Instant = Instant.EPOCH
    }
}
