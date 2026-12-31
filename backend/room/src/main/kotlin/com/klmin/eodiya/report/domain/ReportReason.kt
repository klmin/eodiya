package com.klmin.eodiya.report.domain

enum class ReportReason(val label: String) {
    ABUSE("욕설·괴롭힘"),
    STALKING("스토킹·협박"),
    SEXUAL("음란물·성희롱"),
    SPAM("광고·도배"),
    OTHER("기타"),
}
