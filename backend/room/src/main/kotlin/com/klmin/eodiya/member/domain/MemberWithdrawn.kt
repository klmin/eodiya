package com.klmin.eodiya.member.domain

import java.util.UUID

/** 사본을 탈퇴로 바꾸는 트랜잭션 안에서 나온다. 받는 쪽의 정리가 실패하면 함께 되돌아가고, 이벤트를 다시 처리한다. */
data class MemberWithdrawn(val memberId: UUID)
