package com.klmin.eodiya.report.application.port.out

import com.klmin.eodiya.report.domain.Report

interface SendReportPort {
    /** 받을 곳을 정하지 않았으면 false. send 는 부르지 않는다. */
    val enabled: Boolean

    /** 보내지 못하면 UnavailableException. */
    fun send(report: Report)
}
