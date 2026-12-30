package com.klmin.eodiya.item.application.port.`in`

interface ListItemsUseCase {
    fun list(query: ListItemsQuery): ItemListResult
}
