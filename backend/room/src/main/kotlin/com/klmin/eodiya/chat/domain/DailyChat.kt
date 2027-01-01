package com.klmin.eodiya.chat.domain

import java.time.LocalDate

/** 하루 동안의 대화. 수만 세고 누가 어디서 무엇을 말했는지는 담지 않는다. */
data class DailyChat(val date: LocalDate, val messages: Int, val senders: Int, val rooms: Int)
