package com.klmin.eodiya.chat.domain

import java.util.UUID

/** 같은 서버 안에 알린다. 내용은 싣지 않는다. */
data class MessageSent(val roomId: UUID)
