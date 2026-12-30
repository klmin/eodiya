package com.klmin.eodiya.nearby.domain

data class Place(
    val name: String,
    val category: String,
    val address: String,
    val location: Point,
    /** 찾은 지점에서의 거리(미터) */
    val distance: Int,
    val url: String,
)

enum class PlaceCategory { FOOD, CAFE, SUBWAY }
