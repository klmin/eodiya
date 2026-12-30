package com.klmin.eodiya.common.id

import com.github.f4b6a3.uuid.UuidCreator
import java.util.UUID

/** 앱이 저장 전에 만드는 id. UUIDv7 이라 id 순서가 만든 순서와 같다. */
fun newId(): UUID = UuidCreator.getTimeOrderedEpoch()
