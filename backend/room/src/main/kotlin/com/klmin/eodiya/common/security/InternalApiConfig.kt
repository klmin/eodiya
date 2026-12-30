package com.klmin.eodiya.common.security

import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.core.annotation.Order
import org.springframework.security.config.annotation.web.builders.HttpSecurity
import org.springframework.security.web.SecurityFilterChain

@Configuration(proxyBeanMethods = false)
class InternalApiConfig {

    @Bean
    @Order(1)
    fun internalFilterChain(http: HttpSecurity, key: InternalApiKey, problems: SecurityProblems): SecurityFilterChain = http.internalApi("/internal/rooms/**", key, problems)
}
