package com.klmin.eodiya.item.application.port.`in`

interface SearchItemsUseCase {
    fun search(query: SearchItemsQuery): ItemSearchResult
}
