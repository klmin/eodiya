package com.klmin.eodiya.push.application.port.`in`

import com.klmin.eodiya.push.domain.PushSubscription

interface ManagePushUseCase {
    /** 브라우저가 구독할 때 쓰는 서버의 공개키. 푸시를 설정하지 않았으면 null. */
    fun getPublicKey(): String?

    /** 구독은 로그인 세션에 딸린다. 로그아웃, 만료, 비밀번호 변경으로 세션이 없어지면 함께 없어진다. */
    fun subscribe(loginSessionId: String, subscription: PushSubscription)

    fun unsubscribe(loginSessionId: String)
}
