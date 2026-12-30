package com.klmin.eodiya.common.ratelimit

/** 컨트롤러 메서드에 붙인다. 같은 사람이 periodSeconds 동안 limit 번을 넘게 부르면 429 를 준다. name 마다 따로 센다. */
@Target(AnnotationTarget.FUNCTION)
@Retention(AnnotationRetention.RUNTIME)
annotation class RateLimited(val name: String, val limit: Int, val periodSeconds: Long, val by: Caller = Caller.MEMBER) {

    enum class Caller {
        /** 로그인한 회원 */
        MEMBER,

        /** 접속한 주소. 로그인 전에 부르는 API 에 쓴다. */
        ADDRESS,
    }
}
