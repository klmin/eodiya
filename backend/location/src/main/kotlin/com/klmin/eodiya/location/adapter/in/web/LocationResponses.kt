package com.klmin.eodiya.location.adapter.`in`.web

import com.klmin.eodiya.location.domain.LiveLocation
import com.klmin.eodiya.location.domain.LiveView
import com.klmin.eodiya.location.domain.Sharing
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED
import java.time.Instant
import java.util.UUID

data class SharingResponse(
    @field:Schema(requiredMode = REQUIRED) val roomId: UUID,
    @field:Schema(types = ["string", "null"], format = "date-time", description = "null 이면 끌 때까지") val expiresAt: Instant?,
    @field:Schema(description = "도착하면 알리려고 내가 정한 곳. 남에게는 보이지 않는다") val destination: DestinationResponse?,
) {
    companion object {
        fun from(sharing: Sharing) = SharingResponse(sharing.roomId, sharing.expiresAt, sharing.destination?.let { DestinationResponse(it.latitude, it.longitude) })
    }
}

data class DestinationResponse(
    @field:Schema(requiredMode = REQUIRED) val latitude: Double,
    @field:Schema(requiredMode = REQUIRED) val longitude: Double,
) {
    override fun toString() = "DestinationResponse(****)"
}

data class SharingListResponse(@field:Schema(requiredMode = REQUIRED) val sharings: List<SharingResponse>)

/** 보는 사람에 맞춰 거른 방의 현재 상태. WebSocket 으로도 같은 모양을 보낸다. */
data class LiveRoomResponse(
    @field:Schema(requiredMode = REQUIRED, description = "내가 이 방에서 공유 중인지") val sharing: Boolean,
    @field:Schema(types = ["string", "null"], format = "date-time") val sharingExpiresAt: Instant?,
    @field:Schema(requiredMode = REQUIRED) val roomName: String,
    @field:Schema(types = ["string", "null"], format = "uuid") val ownerId: UUID?,
    @field:Schema(requiredMode = REQUIRED, description = "방의 마지막 메시지 번호. 없으면 0") val latestMessageSeq: Long,
    @field:Schema(requiredMode = REQUIRED, description = "방에서 지운 메시지의 수. 늘어나면 읽어 둔 대화를 다시 읽는다") val deletedMessageCount: Long,
    @field:Schema(requiredMode = REQUIRED, description = "방에서 메시지의 반응이나 글이 바뀐 횟수. 늘어나면 읽어 둔 대화를 다시 읽는다") val reactionChangeCount: Long,
    @field:Schema(requiredMode = REQUIRED, description = "나를 뺀 참여자들이 대화를 읽은 곳. 누구인지는 싣지 않는다. 내가 읽음 표시를 껐으면 비어 있다") val reads: List<ReadResponse>,
    @field:Schema(requiredMode = REQUIRED) val participants: List<LiveParticipantResponse>,
) {
    companion object {
        fun from(view: LiveView) = LiveRoomResponse(
            view.sharing,
            view.sharingExpiresAt,
            view.state.name,
            view.state.ownerId,
            view.state.latestMessageSeq,
            view.state.deletedMessageCount,
            view.state.reactionChangeCount,
            view.state.reads.map { ReadResponse(it.after, it.upTo) }.sortedWith(compareBy(ReadResponse::upTo, ReadResponse::after)),
            view.participants.map { LiveParticipantResponse(it.memberId, it.sharing, it.location?.let(LocationResponse::from), it.blocked) },
        )
    }
}

data class ReadResponse(
    @field:Schema(requiredMode = REQUIRED, description = "들어온 때의 번호. 이 뒤의 메시지만 볼 수 있다") val after: Long,
    @field:Schema(requiredMode = REQUIRED, description = "이 번호까지 읽었다") val upTo: Long,
)

data class LiveParticipantResponse(
    @field:Schema(requiredMode = REQUIRED) val memberId: UUID,
    @field:Schema(requiredMode = REQUIRED) val sharing: Boolean,
    @field:Schema(description = "나와 상대가 모두 공유 중일 때만 있다") val location: LocationResponse?,
    @field:Schema(requiredMode = REQUIRED, description = "내가 차단했는지. 다른 기기에서 바꾼 것을 알아챈다") val blocked: Boolean,
)

data class LocationResponse(
    @field:Schema(requiredMode = REQUIRED) val latitude: Double,
    @field:Schema(requiredMode = REQUIRED) val longitude: Double,
    @field:Schema(requiredMode = REQUIRED) val accuracy: Double,
    @field:Schema(requiredMode = REQUIRED) val receivedAt: Instant,
    @field:Schema(requiredMode = REQUIRED, description = "이 시각이 지나면 화면에서 지운다") val expiresAt: Instant,
) {
    override fun toString() = "LocationResponse(****)"

    companion object {
        fun from(location: LiveLocation) = with(location) {
            LocationResponse(coordinate.latitude, coordinate.longitude, coordinate.accuracy, receivedAt, expiresAt)
        }
    }
}
