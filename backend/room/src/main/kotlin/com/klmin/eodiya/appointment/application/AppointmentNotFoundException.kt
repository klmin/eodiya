package com.klmin.eodiya.appointment.application

import com.klmin.eodiya.common.error.NotFoundException

class AppointmentNotFoundException : NotFoundException("정한 약속이 없습니다.")
