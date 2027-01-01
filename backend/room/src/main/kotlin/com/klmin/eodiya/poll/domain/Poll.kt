package com.klmin.eodiya.poll.domain

import com.klmin.eodiya.common.error.DomainValidationException
import java.time.Duration
import java.time.Instant
import java.util.UUID

/** 방에서 여럿 가운데 고르는 투표. 불변이고, 방마다 하나다. 마친 것은 새로 열 때까지 하루 동안 결과로 남는다. 한 사람이 여러 개를 골라도 된다. 생성은 open(새로 엶) / restore(저장된 것) 로만 한다. */
class Poll private constructor(
    val id: UUID,
    val roomId: UUID,
    val question: String,
    val options: List<String>,
    /** 이것을 적어 두기 전에 연 투표면 null. */
    val openedBy: UUID?,
    /** 이때 저절로 마친다. 없으면 누군가 마칠 때까지 이어진다. */
    val closesAt: Instant?,
    /** 마친 때. 하고 있으면 null. */
    val closedAt: Instant? = null,
) {
    val isClosed: Boolean get() = closedAt != null

    fun isDue(now: Instant): Boolean = !isClosed && closesAt != null && closesAt <= now

    fun close(now: Instant) = Poll(id, roomId, question, options, openedBy, closesAt, closedAt = now)

    /** 마친 것은 하루 동안만 보여 준다. */
    fun isOver(now: Instant): Boolean = closedAt != null && closedAt + KEPT_AFTER_CLOSE <= now

    /** 고른 것이 이 투표에 있는지 본다. */
    fun validate(choices: Set<Int>) {
        if (!options.indices.toSet().containsAll(choices)) throw DomainValidationException("투표에 없는 것을 골랐습니다.")
    }

    /** 방에 남길 결과. 많이 고른 것부터이고, 같으면 적은 순서다. */
    fun describeResult(votes: Collection<Set<Int>>, due: Boolean = false): String {
        val counts = options.mapIndexed { index, option -> option to votes.count { index in it } }.sortedByDescending { it.second }
        return "🗳️ 투표${if (due) "가 마감됐어요" else "를 마쳤어요"}: $question\n" + counts.joinToString("\n") { (option, count) -> "· $option ${count}명" }
    }

    companion object {
        const val QUESTION_MAX_LENGTH = 100
        const val OPTION_MAX_LENGTH = 50
        const val MIN_OPTIONS = 2
        const val MAX_OPTIONS = 10
        val KEPT_AFTER_CLOSE: Duration = Duration.ofDays(1)
        private val MAX_AHEAD: Duration = Duration.ofDays(365)

        fun open(id: UUID, roomId: UUID, question: String, options: List<String>, openedBy: UUID, closesAt: Instant?, now: Instant): Poll {
            val trimmed = options.map(::clean)
            if (trimmed.size !in MIN_OPTIONS..MAX_OPTIONS) throw DomainValidationException("고를 것은 $MIN_OPTIONS~${MAX_OPTIONS}개여야 합니다.")
            if (trimmed.any { it.length !in 1..OPTION_MAX_LENGTH }) throw DomainValidationException("고를 것은 1~${OPTION_MAX_LENGTH}자여야 합니다.")
            if (trimmed.distinct().size < trimmed.size) throw DomainValidationException("고를 것이 겹칩니다.")
            val asked = clean(question)
            if (asked.length !in 1..QUESTION_MAX_LENGTH) throw DomainValidationException("물어볼 말은 1~${QUESTION_MAX_LENGTH}자여야 합니다.")
            if (closesAt != null && (closesAt <= now || closesAt > now + MAX_AHEAD)) throw DomainValidationException("마감은 지금부터 1년 안의 시각이어야 합니다.")
            return Poll(id, roomId, asked, trimmed, openedBy, closesAt)
        }

        fun restore(id: UUID, roomId: UUID, question: String, options: List<String>, openedBy: UUID?, closesAt: Instant?, closedAt: Instant?) = Poll(id, roomId, question, options, openedBy, closesAt, closedAt)

        // PostgreSQL 은 NUL 문자를 저장하지 못한다
        private fun clean(text: String) = text.replace("\u0000", "").trim()
    }
}
