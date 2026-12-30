package com.klmin.eodiya.push.adapter.out.session

import com.klmin.eodiya.push.application.port.out.PushSubscriptionPort
import com.klmin.eodiya.push.domain.PushSubscription
import org.springframework.session.FindByIndexNameSessionRepository
import org.springframework.session.Session
import org.springframework.stereotype.Component
import java.util.UUID

/**
 * 구독을 로그인 세션의 속성으로 둔다. 세션과 수명이 같아 따로 지울 일이 없다.
 * 클래스를 넣으면 모양이 바뀌었을 때 예전 세션을 읽지 못하므로 문자열로 넣는다. 세 값 모두 공백이 없다.
 */
@Component
internal class SessionPushSubscriptionAdapter(private val sessions: FindByIndexNameSessionRepository<*>) : PushSubscriptionPort {

    override fun save(loginSessionId: String, subscription: PushSubscription) = sessions.setAttribute(loginSessionId, subscription.toText())

    override fun remove(loginSessionId: String) = sessions.setAttribute(loginSessionId, null)

    override fun remove(loginSessionId: String, subscription: PushSubscription) {
        if (sessions.findById(loginSessionId)?.getAttribute<String>(ATTRIBUTE) == subscription.toText()) remove(loginSessionId)
    }

    override fun findByMember(memberId: UUID): Map<String, PushSubscription> = sessions.findByPrincipalName(memberId.toString())
        .mapNotNull { (id, session) -> session.getAttribute<String>(ATTRIBUTE)?.let { id to it.toSubscription() } }
        .toMap()

    private fun <S : Session> FindByIndexNameSessionRepository<S>.setAttribute(id: String, value: String?) {
        val session = findById(id) ?: return
        if (value == null) session.removeAttribute(ATTRIBUTE) else session.setAttribute(ATTRIBUTE, value)
        save(session)
    }

    private fun PushSubscription.toText() = "$endpoint $p256dh $auth"

    private fun String.toSubscription() = split(" ").let { (endpoint, p256dh, auth) -> PushSubscription(endpoint, p256dh, auth) }

    private companion object {
        const val ATTRIBUTE = "pushSubscription"
    }
}
