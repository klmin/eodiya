package com.klmin.eodiya.member.adapter.out.http

import com.klmin.eodiya.common.config.externalRestClient
import com.klmin.eodiya.common.error.UnavailableException
import com.klmin.eodiya.common.security.InternalApiKey
import com.klmin.eodiya.member.application.port.out.AskMemberPort
import org.springframework.beans.factory.annotation.Value
import org.springframework.stereotype.Component
import org.springframework.web.client.HttpClientErrorException
import org.springframework.web.client.RestClientException
import org.springframework.web.client.body
import java.time.Duration
import java.util.UUID

@Component
internal class HttpAskMemberAdapter(@Value("\${eodiya.member-url}") memberUrl: String, key: InternalApiKey) : AskMemberPort {

    private val members = externalRestClient(connectTimeout = Duration.ofSeconds(1), readTimeout = Duration.ofSeconds(3))
        .baseUrl(memberUrl)
        .defaultHeader(InternalApiKey.HEADER, key.value)
        .build()

    override fun findNickname(id: UUID): String? = try {
        members.get().uri("/internal/members/{id}", id).retrieve().body<Name>()?.nickname
    } catch (_: HttpClientErrorException.NotFound) {
        null
    } catch (e: RestClientException) {
        throw UnavailableException("잠시 후 다시 시도해 주세요.", "member: ${e.javaClass.simpleName}")
    }

    private data class Name(val nickname: String)
}
