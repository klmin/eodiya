package com.klmin.eodiya.item.application

import com.klmin.eodiya.common.error.NotFoundException

class ItemNotFoundException(id: Long) : NotFoundException("item not found: $id")
