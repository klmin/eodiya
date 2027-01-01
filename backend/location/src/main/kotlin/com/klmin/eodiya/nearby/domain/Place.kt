package com.klmin.eodiya.nearby.domain

data class Place(
    val name: String,
    val category: String,
    val address: String,
    val location: Point,
    /** 찾은 지점에서의 거리(미터). 이름으로 찾았으면 null. */
    val distance: Int?,
    val url: String,
)

enum class PlaceCategory { FOOD, CAFE, SUBWAY }
