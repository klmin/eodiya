package com.klmin.eodiya.common.error

// 밖의 서비스가 잠시 안 됨 -> 503. reason 은 로그에만 남긴다. 이메일 주소 같은 개인정보를 넣지 않는다
class UnavailableException(message: String, val reason: String) : RuntimeException(message)
