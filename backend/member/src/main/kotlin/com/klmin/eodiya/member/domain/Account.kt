package com.klmin.eodiya.member.domain

/** 로그인 서버의 계정. subject 는 그 서버(issuer) 안에서만 하나뿐이다. */
data class Account(val issuer: String, val subject: String)
