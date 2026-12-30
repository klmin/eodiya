package com.klmin.eodiya.push.domain

import com.klmin.eodiya.common.error.DomainValidationException
import java.net.URI
import java.util.Base64

/**
 * 브라우저가 만든 푸시 구독. 주소를 아는 것만으로 알림을 보낼 수 있으므로 toString 을 가린다.
 * p256dh 와 auth 는 내용을 그 브라우저만 풀 수 있게 암호화하는 키다.
 */
data class PushSubscription(val endpoint: String, val p256dh: String, val auth: String) {
    init {
        val valid = isPushService(endpoint) && decodedSize(p256dh) == PUBLIC_KEY_BYTES && decodedSize(auth) == AUTH_BYTES
        if (!valid) throw DomainValidationException("지원하지 않는 푸시 구독입니다.")
    }

    override fun toString() = "PushSubscription(****)"

    companion object {
        const val ENDPOINT_MAX_LENGTH = 1000
        private const val PUBLIC_KEY_BYTES = 65
        private const val AUTH_BYTES = 16

        // 서버가 이 주소로 요청을 보낸다. 아무 주소나 받으면 내부망을 두드리는 데 쓰일 수 있어 브라우저의 푸시 서비스만 받는다
        private val HOSTS = setOf("fcm.googleapis.com", "updates.push.services.mozilla.com", "web.push.apple.com")
        private const val WINDOWS_HOST_SUFFIX = ".notify.windows.com"

        private fun isPushService(endpoint: String): Boolean {
            if (endpoint.length > ENDPOINT_MAX_LENGTH) return false
            val uri = runCatching { URI(endpoint) }.getOrNull() ?: return false
            val host = uri.host ?: return false
            return uri.scheme == "https" && uri.port == -1 && uri.userInfo == null && (host in HOSTS || host.endsWith(WINDOWS_HOST_SUFFIX))
        }

        private fun decodedSize(value: String): Int? = runCatching { Base64.getUrlDecoder().decode(value).size }.getOrNull()
    }
}
