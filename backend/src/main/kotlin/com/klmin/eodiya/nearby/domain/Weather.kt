package com.klmin.eodiya.nearby.domain

/** 기온은 섭씨, rainChance 는 앞으로 몇 시간 안에 비나 눈이 올 확률(%). */
data class Weather(val condition: WeatherCondition, val temperature: Double, val feelsLike: Double, val rainChance: Int)

enum class WeatherCondition { CLEAR, CLOUDY, FOG, RAIN, SNOW, THUNDERSTORM }
