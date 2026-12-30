package com.klmin.eodiya.common.ratelimit

import org.springframework.boot.autoconfigure.condition.ConditionalOnBooleanProperty
import org.springframework.context.annotation.Configuration
import org.springframework.web.servlet.config.annotation.InterceptorRegistry
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer

@Configuration(proxyBeanMethods = false)
@ConditionalOnBooleanProperty("eodiya.rate-limit.enabled")
class RateLimitConfig(private val rateLimiter: RateLimiter) : WebMvcConfigurer {

    override fun addInterceptors(registry: InterceptorRegistry) {
        registry.addInterceptor(RateLimitInterceptor(rateLimiter))
    }
}
