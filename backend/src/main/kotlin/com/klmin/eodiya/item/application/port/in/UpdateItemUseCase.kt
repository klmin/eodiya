package com.klmin.eodiya.item.application.port.`in`

import com.klmin.eodiya.item.domain.Item

interface UpdateItemUseCase {
    fun update(command: UpdateItemCommand): Item
}
