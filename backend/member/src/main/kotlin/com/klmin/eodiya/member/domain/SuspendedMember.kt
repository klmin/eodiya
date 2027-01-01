package com.klmin.eodiya.member.domain

import java.time.Instant
import java.util.UUID

/** 운영자가 이용을 막은 회원. */
data class SuspendedMember(val memberId: UUID, val nickname: String, val suspendedAt: Instant)
