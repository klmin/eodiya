package com.klmin.eodiya.location.adapter.`in`.web

import com.klmin.eodiya.location.application.port.`in`.StartSharingCommand
import com.klmin.eodiya.location.domain.Coordinate
import com.klmin.eodiya.location.domain.Destination
import com.klmin.eodiya.location.domain.SharingPeriod
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.NotNull
import jakarta.validation.constraints.Size
import java.util.UUID

data class StartSharingRequest(
    @field:NotNull val period: SharingPeriod?,
    @field:NotBlank @field:Size(max = 64) val timeZone: String?,
) {
    fun toCommand(roomId: UUID, memberId: UUID) = StartSharingCommand(roomId, memberId, period!!, timeZone!!)
}

data class UpdateLocationRequest(
    @field:NotNull val latitude: Double?,
    @field:NotNull val longitude: Double?,
    @field:NotNull val accuracy: Double?,
) {
    fun toCoordinate() = Coordinate(latitude!!, longitude!!, accuracy!!)

    override fun toString() = "UpdateLocationRequest(****)"
}

data class DestinationRequest(
    @field:NotNull val latitude: Double?,
    @field:NotNull val longitude: Double?,
) {
    fun toDestination(deviceId: String) = Destination(latitude!!, longitude!!, deviceId)

    override fun toString() = "DestinationRequest(****)"
}
