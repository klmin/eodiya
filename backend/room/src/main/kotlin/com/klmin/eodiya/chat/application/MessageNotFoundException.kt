package com.klmin.eodiya.chat.application

import com.klmin.eodiya.common.error.NotFoundException

class MessageNotFoundException : NotFoundException("메시지를 찾을 수 없습니다.")
