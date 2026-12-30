package com.klmin.eodiya.common.config

import org.springframework.http.client.JdkClientHttpRequestFactory
import org.springframework.web.client.RestClient
import java.net.http.HttpClient
import java.time.Duration

/** 밖의 서비스를 부르는 클라이언트. 상대가 느려도 요청 스레드가 묶이지 않게 시간을 제한한다. */
fun externalRestClient(connectTimeout: Duration, readTimeout: Duration): RestClient.Builder {
    val http = HttpClient.newBuilder().connectTimeout(connectTimeout).build()
    return RestClient.builder().requestFactory(JdkClientHttpRequestFactory(http).apply { setReadTimeout(readTimeout) })
}
