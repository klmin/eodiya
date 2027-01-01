package com.klmin.eodiya.chat.application.port.`in`

import com.klmin.eodiya.chat.domain.DailyChat

interface CountChatUseCase {
    /** 오늘까지 최근 며칠을 최근 날부터. 대화가 없던 날은 0 이다. 날은 한국 시간으로 나눈다. */
    fun countDaily(days: Int = 14): List<DailyChat>
}
