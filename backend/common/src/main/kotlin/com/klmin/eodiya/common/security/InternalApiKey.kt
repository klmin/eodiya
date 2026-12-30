package com.klmin.eodiya.common.security

import org.springframework.beans.factory.annotation.Value
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty
import org.springframework.stereotype.Component
import java.security.MessageDigest

/**
 * 서비스가 사용자의 요청 없이 다른 서비스를 부를 때(`/internal`) 내는 열쇠. 부르는 쪽과 받는 쪽이 같은 값을 갖는다.
 * gateway 는 `/internal` 을 밖에 열지 않는다. 이것은 내부망에 들어온 다른 것이 부르는 일을 막는다.
 */
@Component
@ConditionalOnProperty("eodiya.internal-api-key")
class InternalApiKey(@Value("\${eodiya.internal-api-key}") val value: String) {
    init {
        require(value.isNotBlank()) { "INTERNAL_API_KEY 를 정해야 합니다" }
    }

    fun matches(candidate: String?): Boolean = candidate != null && MessageDigest.isEqual(candidate.toByteArray(), value.toByteArray())

    companion object {
        const val HEADER = "X-Internal-Key"
    }
}
