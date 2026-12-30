package com.klmin.eodiya.nearby.application.port.out

import com.klmin.eodiya.nearby.domain.Place
import com.klmin.eodiya.nearby.domain.PlaceCategory
import com.klmin.eodiya.nearby.domain.Point
import com.klmin.eodiya.nearby.domain.Weather

fun interface FindPlacesPort {
    /** 가까운 순서. 지금 찾을 수 없으면 null. */
    fun find(center: Point, category: PlaceCategory): List<Place>?
}

interface GetWeatherPort {
    /** 지금 가져올 수 없으면 null. */
    fun getWeather(center: Point): Weather?
}
