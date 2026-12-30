package com.klmin.eodiya.push.adapter.`in`.web

import com.klmin.eodiya.common.security.Identity
import com.klmin.eodiya.push.application.port.`in`.ManagePushUseCase
import com.klmin.eodiya.push.domain.PushSubscription
import io.swagger.v3.oas.annotations.Parameter
import io.swagger.v3.oas.annotations.media.Schema
import jakarta.validation.Valid
import jakarta.validation.constraints.NotBlank
import jakarta.validation.constraints.Size
import org.springframework.http.HttpStatus
import org.springframework.web.bind.annotation.DeleteMapping
import org.springframework.web.bind.annotation.GetMapping
import org.springframework.web.bind.annotation.PutMapping
import org.springframework.web.bind.annotation.RequestBody
import org.springframework.web.bind.annotation.RequestMapping
import org.springframework.web.bind.annotation.ResponseStatus
import org.springframework.web.bind.annotation.RestController

@RestController
@RequestMapping("/api")
class PushController(private val managePushUseCase: ManagePushUseCase) {

    @GetMapping("/push/key")
    fun publicKey(): PushKeyResponse = PushKeyResponse(managePushUseCase.getPublicKey())

    /** 지금 로그인한 이 기기로 알림을 받는다. */
    @PutMapping("/me/push-subscription")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun subscribe(@Parameter(hidden = true) identity: Identity, @Valid @RequestBody request: PushSubscriptionRequest) {
        managePushUseCase.subscribe(identity.principal, identity.loginId, request.toSubscription())
    }

    @DeleteMapping("/me/push-subscription")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    fun unsubscribe(@Parameter(hidden = true) identity: Identity) {
        managePushUseCase.unsubscribe(identity.loginId)
    }
}

data class PushKeyResponse(
    @field:Schema(types = ["string", "null"], description = "null 이면 서버가 푸시를 보내지 않는다") val publicKey: String?,
)

data class PushSubscriptionRequest(
    @field:NotBlank @field:Size(max = PushSubscription.ENDPOINT_MAX_LENGTH)
    val endpoint: String?,
    @field:NotBlank @field:Size(max = 100)
    val p256dh: String?,
    @field:NotBlank @field:Size(max = 30)
    val auth: String?,
) {
    fun toSubscription() = PushSubscription(endpoint!!, p256dh!!, auth!!)

    override fun toString() = "PushSubscriptionRequest(****)"
}
