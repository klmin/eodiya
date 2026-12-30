package com.klmin.eodiya.member.domain

data class Mail(val to: String, val subject: String, val text: String) {
    override fun toString() = "Mail(****)"
}
