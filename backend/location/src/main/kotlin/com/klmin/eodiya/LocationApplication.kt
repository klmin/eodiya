package com.klmin.eodiya

import org.springframework.boot.autoconfigure.SpringBootApplication
import org.springframework.boot.runApplication
import org.springframework.boot.security.autoconfigure.UserDetailsServiceAutoConfiguration

@SpringBootApplication(exclude = [UserDetailsServiceAutoConfiguration::class])
class LocationApplication

fun main(args: Array<String>) {
    runApplication<LocationApplication>(*args)
}
