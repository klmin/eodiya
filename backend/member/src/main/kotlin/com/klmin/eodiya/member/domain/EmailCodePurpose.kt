package com.klmin.eodiya.member.domain

/** 이메일로 보내는 인증 코드의 쓰임. 다른 쓰임으로 받은 코드는 통하지 않는다. */
enum class EmailCodePurpose { SIGN_UP, RESET_PASSWORD }
