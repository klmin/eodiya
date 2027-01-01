package com.klmin.eodiya.report.application

import com.klmin.eodiya.common.error.NotFoundException

class ReportNotFoundException : NotFoundException("이미 처리했거나 없는 신고입니다.")
