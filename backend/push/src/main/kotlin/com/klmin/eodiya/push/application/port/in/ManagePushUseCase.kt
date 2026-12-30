package com.klmin.eodiya.push.application.port.`in`

import com.klmin.eodiya.push.domain.PushSubscription
import java.util.UUID

interface ManagePushUseCase {
    /** 브라우저가 구독할 때 쓰는 서버의 공개키. 푸시를 설정하지 않았으면 null. */
    fun getPublicKey(): String?

    /** 구독은 로그인에 딸린다. 로그인이 끝나면 함께 없어진다. 화면을 열 때마다 불러 기간을 늘린다. */
    fun subscribe(memberId: UUID, loginId: String, subscription: PushSubscription)

    fun unsubscribe(loginId: String)

    fun loginsEnded(memberId: UUID, loginIds: List<String>)
}
