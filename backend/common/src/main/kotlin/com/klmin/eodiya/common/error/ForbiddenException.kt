package com.klmin.eodiya.common.error

// 권한 없음 -> 403. 도메인에서도 던질 수 있다
open class ForbiddenException(message: String) : RuntimeException(message)
