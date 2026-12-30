package com.klmin.eodiya

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration

// 로그인은 member 기능이 직접 한다. 기본 사용자(user)와 임의 비밀번호를 만들지 않게 뺀다
@SpringBootApplication(exclude = [UserDetailsServiceAutoConfiguration::class])
class BackendApplication

fun main(args: Array<String>) {
    runApplication<BackendApplication>(*args)
}
