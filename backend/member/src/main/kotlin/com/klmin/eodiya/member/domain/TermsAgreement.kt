package com.klmin.eodiya.member.domain

import java.time.Instant

/** 어느 판의 약관에 언제 동의했는지. */
data class TermsAgreement(val version: String, val agreedAt: Instant)
