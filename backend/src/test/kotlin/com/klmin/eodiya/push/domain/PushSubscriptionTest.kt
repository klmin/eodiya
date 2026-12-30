package com.klmin.eodiya.push.domain

import com.klmin.eodiya.common.error.DomainValidationException
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.ValueSource
import java.util.Base64

class PushSubscriptionTest {

    @Test
    fun acceptsBrowserPushServices() {
        listOf("https://fcm.googleapis.com/fcm/send/a", "https://web.push.apple.com/a", "https://db5p.notify.windows.com/w/?token=a").forEach {
            assertThat(subscription(it).toString()).doesNotContain(it)
        }
    }

    // 서버가 요청을 보내는 주소라 내부망이나 남의 서버를 가리킬 수 없어야 한다
    @ParameterizedTest
    @ValueSource(
        strings = [
            "http://fcm.googleapis.com/a", "https://fcm.googleapis.com:8443/a", "https://fcm.googleapis.com@10.0.0.1/a", "https://user@fcm.googleapis.com/a",
            "https://169.254.169.254/latest", "https://localhost/a", "https://fcm.googleapis.com.example.com/a", "https://notify.windows.com.example.com/a", "not a url",
        ],
    )
    fun rejectsOtherAddresses(endpoint: String) {
        assertThatThrownBy { subscription(endpoint) }.isInstanceOf(DomainValidationException::class.java)
    }

    private fun subscription(endpoint: String) = PushSubscription(endpoint, bytes(65), bytes(16))

    private fun bytes(size: Int) = Base64.getUrlEncoder().withoutPadding().encodeToString(ByteArray(size))
}
