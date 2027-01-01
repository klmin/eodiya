package com.klmin.eodiya.nearby.application.port.out

import com.klmin.eodiya.nearby.domain.Place
import com.klmin.eodiya.nearby.domain.PlaceCategory
import com.klmin.eodiya.nearby.domain.Point
import com.klmin.eodiya.nearby.domain.Weather

/** 지금 찾을 수 없으면 null. */
interface FindPlacesPort {
    /** 가까운 순서. */
    fun find(center: Point, category: PlaceCategory): List<Place>?

    /** 이름으로 찾는다. 잘 맞는 순서로 몇 곳만. */
    fun search(name: String): List<Place>?
}

interface GetWeatherPort {
    /** 지금 가져올 수 없으면 null. */
    fun getWeather(center: Point): Weather?
}
