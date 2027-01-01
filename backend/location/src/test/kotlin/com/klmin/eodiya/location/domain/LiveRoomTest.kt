package com.klmin.eodiya.location.domain

import com.klmin.eodiya.common.error.DomainValidationException
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.util.UUID

class LiveRoomTest {

    private val now = Instant.parse("2026-12-30T10:00:00Z")
    private val joinedAt = now - Duration.ofHours(1)
    private val roomId = UUID.randomUUID()
    private val me = UUID.randomUUID()
    private val friend = UUID.randomUUID()

    @Test
    fun locationIsVisibleOnlyWhenBothShare() {
        assertThat(friendLocation(meSharing = true, friendSharing = true)).isNotNull()
        assertThat(friendLocation(meSharing = false, friendSharing = true)).isNull()
        assertThat(friendLocation(meSharing = true, friendSharing = false)).isNull()
    }

    @Test
    fun viewerWhoDoesNotShareStillSeesWhoShares() {
        val view = room(participant(me, sharing = false), participant(friend, sharing = true)).viewedBy(me)!!

        assertThat(view.sharing).isFalse()
        assertThat(view.participants.single { it.memberId == friend }.sharing).isTrue()
        assertThat(view.participants).allMatch { it.location == null }
    }

    // 나갔다 다시 들어왔는데 나감 이벤트가 아직 처리되지 않은 사이
    @Test
    fun sharingFromAnEarlierVisitDoesNotCount() {
        val back = participant(friend, sharing = true, joinedAt = joinedAt + Duration.ofMinutes(1))

        assertThat(room(participant(me, sharing = true), back).viewedBy(me)!!.participants.last())
            .isEqualTo(VisibleParticipant(friend, sharing = false, location = null))
        assertThat(room(participant(me, sharing = true), back).viewedBy(friend)!!)
            .satisfies({ view -> assertThat(view.sharing).isFalse() }, { view -> assertThat(view.participants).allMatch { it.location == null } })
    }

    @Test
    fun blockingHidesLocationsBothWaysAndOnlyBetweenTheTwo() {
        val other = UUID.randomUUID()
        val everyone = listOf(me, friend, other).map { participant(it, sharing = true) }
        fun seenBy(viewer: UUID, block: Block) = LiveRoom(everyone, listOf(block), RoomState("방", 0, 0, null), now).viewedBy(viewer)!!.participants.filter { it.location != null }.map { it.memberId }

        listOf(Block(me, friend), Block(friend, me)).forEach { block ->
            assertThat(seenBy(me, block)).containsExactly(me, other)
            assertThat(seenBy(friend, block)).containsExactly(friend, other)
            assertThat(seenBy(other, block)).containsExactly(me, friend, other)
        }
    }

    @Test
    fun onlyTheBlockerIsToldAboutTheBlock() {
        val room = LiveRoom(listOf(me, friend).map { participant(it, sharing = true) }, listOf(Block(me, friend)), RoomState("방", 0, 0, null), now)

        assertThat(room.viewedBy(me)!!.participants.map { it.blocked }).containsExactly(false, true)
        assertThat(room.viewedBy(friend)!!.participants.map { it.blocked }).containsExactly(false, false)
    }

    @Test
    fun whoeverTurnsOffReceiptsSeesNobodyElses() {
        val other = UUID.randomUUID()
        val reads = listOf(MessageRead(me, 0, 0, off = true), MessageRead(friend, 0, 2), MessageRead(other, 0, 1))
        val room = LiveRoom(listOf(me, friend, other).map { participant(it, sharing = false) }, emptyList(), RoomState("방", 2, 0, null, reads), now)
        fun seenBy(viewer: UUID) = room.viewedBy(viewer)!!.state.reads.map { it.memberId }

        assertThat(seenBy(me)).isEmpty()
        assertThat(seenBy(friend)).containsExactly(me, other)
    }

    @Test
    fun outsiderSeesNothing() {
        assertThat(room(participant(me, sharing = true)).viewedBy(UUID.randomUUID())).isNull()
    }

    @Test
    fun expiredSharingAndExpiredLocationAreHidden() {
        val over = participant(friend, sharing = true, sharingUntil = now)
        assertThat(room(participant(me, sharing = true), over).viewedBy(me)!!.participants.last())
            .isEqualTo(VisibleParticipant(friend, sharing = false, location = null))

        val stale = participant(friend, sharing = true, receivedAt = now - LiveLocation.MAX_AGE)
        assertThat(room(participant(me, sharing = true), stale).viewedBy(me)!!.participants.last().location).isNull()
    }

    @Test
    fun locationExpiresNoLaterThanEitherSharing() {
        val soon = now + Duration.ofSeconds(30)
        val viewerEndsSoon = room(participant(me, true, sharingUntil = soon), participant(friend, true))
        val friendEndsSoon = room(participant(me, true), participant(friend, true, sharingUntil = soon))

        listOf(viewerEndsSoon, friendEndsSoon).forEach {
            assertThat(it.viewedBy(me)!!.participants.last().location!!.expiresAt).isEqualTo(soon)
        }
    }

    @Test
    fun sharingPeriodEndsAtLocalMidnight() {
        // 서울은 19시라 5시간 뒤가 자정이다
        assertThat(SharingPeriod.TODAY.expiresAt(now, ZoneId.of("Asia/Seoul"))).isEqualTo(Instant.parse("2026-12-30T15:00:00Z"))
        assertThat(SharingPeriod.ONE_HOUR.expiresAt(now, ZoneId.of("UTC"))).isEqualTo(now + Duration.ofHours(1))
        assertThat(SharingPeriod.UNTIL_OFF.expiresAt(now, ZoneId.of("UTC"))).isNull()
    }

    @Test
    fun coordinateIsValidatedAndNeverPrinted() {
        listOf(Triple(91.0, 0.0, 1.0), Triple(0.0, -181.0, 1.0), Triple(Double.NaN, 0.0, 1.0), Triple(0.0, 0.0, -1.0)).forEach { (lat, lng, acc) ->
            assertThatThrownBy { Coordinate(lat, lng, acc) }.isInstanceOf(DomainValidationException::class.java)
        }
        assertThat(participant(me, sharing = true).toString()).doesNotContain("37.4979", "127.0276")
    }

    private fun friendLocation(meSharing: Boolean, friendSharing: Boolean) = room(participant(me, meSharing), participant(friend, friendSharing)).viewedBy(me)!!.participants.last().location

    private fun room(vararg participants: LiveParticipant) = LiveRoom(participants.toList(), emptyList(), RoomState("방", 0, 0, null), now)

    private fun participant(id: UUID, sharing: Boolean, sharingUntil: Instant? = null, receivedAt: Instant = now, joinedAt: Instant = this.joinedAt) = LiveParticipant(
        Participant(id, joinedAt),
        if (sharing) Sharing(roomId, id, this.joinedAt, sharingUntil) else null,
        LiveLocation(Coordinate(37.4979, 127.0276, 10.0), receivedAt, receivedAt + LiveLocation.MAX_AGE),
    )
}
