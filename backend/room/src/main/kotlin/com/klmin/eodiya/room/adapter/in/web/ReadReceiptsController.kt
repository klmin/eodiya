package com.klmin.eodiya.room.adapter.`in`.web

import com.klmin.eodiya.common.ratelimit.RateLimited
import com.klmin.eodiya.common.security.CurrentMemberId
import com.klmin.eodiya.room.application.port.`in`.ReadReceiptsUseCase
import io.swagger.v3.oas.annotations.media.Schema
import io.swagger.v3.oas.annotations.media.Schema.RequiredMode.REQUIRED
import jakarta.validation.Valid
import jakarta.validation.constraints.NotNull
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController
import java.util.UUID

/** 내 읽음 표시. 다른 사람이 껐는지는 알리지 않는다. */
@RestController
@RequestMapping("/api/me/read-receipts")
class ReadReceiptsController(private val readReceiptsUseCase: ReadReceiptsUseCase) {

    @GetMapping
    fun getReadReceipts(@CurrentMemberId memberId: UUID): ReadReceiptsResponse = ReadReceiptsResponse(readReceiptsUseCase.isEnabled(memberId))

    // 잠깐 켜서 남이 읽었는지만 보고 끄는 것을 되풀이하지 못하게 한다
    @RateLimited("change-read-receipts", limit = 10, periodSeconds = 3600)
    @PutMapping
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun setReadReceipts(@CurrentMemberId memberId: UUID, @Valid @RequestBody request: ReadReceiptsRequest) {
        readReceiptsUseCase.setEnabled(memberId, request.enabled!!)
    }
}

data class ReadReceiptsRequest(@field:NotNull val enabled: Boolean?)

data class ReadReceiptsResponse(@field:Schema(requiredMode = REQUIRED) val enabled: Boolean)
