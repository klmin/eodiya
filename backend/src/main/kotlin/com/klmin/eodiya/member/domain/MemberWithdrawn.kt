package com.klmin.eodiya.member.domain

import java.util.UUID

/** 탈퇴하는 트랜잭션 안에서 나온다. 받는 쪽의 정리가 실패하면 탈퇴도 되돌아간다. */
data class MemberWithdrawn(val memberId: UUID)
