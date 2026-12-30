package com.klmin.eodiya.location.application.port.`in`

interface EndLoginsUseCase {
    /** 끝난 로그인으로 연 실시간 연결을 모두 닫는다. */
    fun end(loginIds: List<String>)

    /** 조금 전에 끝난 로그인인지. 끝나는 것과 엇갈려 새로 붙은 연결을 거른다. */
    fun isEnded(loginId: String): Boolean
}
