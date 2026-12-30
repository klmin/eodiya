package com.klmin.eodiya.item.application.port.out

import com.klmin.eodiya.item.domain.Item

interface SaveItemPort {
    fun save(item: Item): Item
}
