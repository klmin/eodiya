package com.klmin.eodiya.location.application.port.out

interface EndedLoginPort {
    /** 신원이 유효한 동안(1분)보다 넉넉히 기억하고, 모든 서버에 연결을 닫으라고 알린다. */
    fun end(loginIds: List<String>)

    fun isEnded(loginId: String): Boolean
}
