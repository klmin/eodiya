package com.klmin.eodiya.item.application.port.`in`

import com.klmin.eodiya.item.domain.Item

interface GetItemUseCase {
    fun getItem(id: Long): Item
}
