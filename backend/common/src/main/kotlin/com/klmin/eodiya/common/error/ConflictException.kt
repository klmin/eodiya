package com.klmin.eodiya.common.error

// 지금 상태와 맞지 않는 요청(중복 가입, 정원 초과 등) -> 409
class ConflictException(message: String) : RuntimeException(message)
