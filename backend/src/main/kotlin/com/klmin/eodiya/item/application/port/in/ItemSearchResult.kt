package com.klmin.eodiya.item.application.port.`in`

import com.klmin.eodiya.item.domain.Item

data class ItemSearchResult(val items: List<Item>, val totalCount: Long, val page: Int, val size: Int)
