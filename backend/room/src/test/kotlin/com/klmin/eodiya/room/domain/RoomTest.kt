package com.klmin.eodiya.room.domain

import com.klmin.eodiya.common.error.ConflictException
import com.klmin.eodiya.common.error.DomainValidationException
import com.klmin.eodiya.common.error.ForbiddenException
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import java.time.Instant
import java.util.UUID

class RoomTest {

    private val owner = UUID.randomUUID()
    private val friend = UUID.randomUUID()
    private val room = open()

    @Test
    fun ownerParticipatesFromTheStart() {
        assertThat(room.hasParticipant(owner)).isTrue()
    }

    @Test
    fun rejectsInvalidName() {
        assertThatThrownBy { open(name = " ") }.isInstanceOf(DomainValidationException::class.java)
        assertThatThrownBy { open(name = "a".repeat(51)) }.isInstanceOf(DomainValidationException::class.java)
    }

    @Test
    fun joiningTwiceChangesNothing() {
        val joined = room.join(friend, NOW)

        assertThat(joined.join(friend, NOW.plusSeconds(5)).participants).isEqualTo(joined.participants)
    }

    @Test
    fun fullRoomRejectsNewcomersButNotParticipants() {
        val full = (2..Room.MAX_PARTICIPANTS).fold(room.join(friend, NOW)) { r, i ->
            if (i == Room.MAX_PARTICIPANTS) r else r.join(UUID.randomUUID(), NOW)
        }

        assertThat(full.participants).hasSize(Room.MAX_PARTICIPANTS)
        assertThatThrownBy { full.join(UUID.randomUUID(), NOW) }.isInstanceOf(ConflictException::class.java)
        assertThat(full.join(friend, NOW).participants).hasSize(Room.MAX_PARTICIPANTS)
    }

    @Test
    fun ownerLeavingHandsOverToEarliestParticipant() {
        val third = UUID.randomUUID()
        val left = room.join(friend, NOW).join(third, NOW.plusSeconds(1)).leave(owner)!!

        assertThat(left.ownerId).isEqualTo(friend)
        assertThat(left.participants.map { it.memberId }).containsExactly(friend, third)
    }

    @Test
    fun ownerRemovesParticipantAndOldInviteStopsWorking() {
        val joined = room.join(friend, NOW)
        val removed = joined.remove(friend, owner)

        assertThat(removed.hasParticipant(friend)).isFalse()
        assertThat(removed.inviteCode).isNotEqualTo(joined.inviteCode)
        assertThatThrownBy { joined.remove(owner, friend) }.isInstanceOf(ForbiddenException::class.java)
        assertThatThrownBy { joined.remove(owner, owner) }.isInstanceOf(DomainValidationException::class.java)
    }

    @Test
    fun participantLeavingKeepsOwnerAndLastOneClosesTheRoom() {
        assertThat(room.join(friend, NOW).leave(friend)!!.ownerId).isEqualTo(owner)
        assertThat(room.leave(owner)).isNull()
    }

    @Test
    fun onlyOwnerCanRenewInviteCode() {
        val joined = room.join(friend, NOW)

        assertThatThrownBy { joined.renewInviteCode(friend) }.isInstanceOf(ForbiddenException::class.java)
        assertThat(joined.renewInviteCode(owner).inviteCode).isNotEqualTo(joined.inviteCode)
    }

    @Test
    fun onlyOwnerCanRename() {
        val joined = room.join(friend, NOW)

        assertThat(joined.rename(" 가족 ", owner).name).isEqualTo("가족")
        assertThatThrownBy { joined.rename("가족", friend) }.isInstanceOf(ForbiddenException::class.java)
        listOf(" ", "a".repeat(51)).forEach {
            assertThatThrownBy { joined.rename(it, owner) }.isInstanceOf(DomainValidationException::class.java)
        }
    }

    @Test
    fun ownerHandsOverToSomeoneInTheRoom() {
        val joined = room.join(friend, NOW)
        val handedOver = joined.handOver(friend, owner)

        assertThat(handedOver.ownerId).isEqualTo(friend)
        assertThat(handedOver.participants).isEqualTo(joined.participants)
        assertThatThrownBy { handedOver.rename("가족", owner) }.isInstanceOf(ForbiddenException::class.java)
        assertThatThrownBy { joined.handOver(friend, friend) }.isInstanceOf(ForbiddenException::class.java)
        assertThatThrownBy { joined.handOver(UUID.randomUUID(), owner) }.isInstanceOf(DomainValidationException::class.java)
    }

    private fun open(name: String = "강남역") = Room.open(UUID.randomUUID(), name, owner, NOW)

    private companion object {
        val NOW: Instant = Instant.parse("2026-01-01T00:00:00Z")
    }
}
