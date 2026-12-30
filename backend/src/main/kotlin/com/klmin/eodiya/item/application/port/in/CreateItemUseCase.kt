package com.klmin.eodiya.item.application.port.`in`

import com.klmin.eodiya.item.domain.Item

interface CreateItemUseCase {
    fun create(command: CreateItemCommand): Item
}
