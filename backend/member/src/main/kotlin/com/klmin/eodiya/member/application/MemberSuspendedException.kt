package com.klmin.eodiya.member.application

import com.klmin.eodiya.common.error.ForbiddenException

class MemberSuspendedException : ForbiddenException("이용이 제한된 계정입니다.")
