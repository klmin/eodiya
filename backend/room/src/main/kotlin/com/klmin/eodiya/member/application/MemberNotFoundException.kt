package com.klmin.eodiya.member.application

import com.klmin.eodiya.common.error.NotFoundException

class MemberNotFoundException : NotFoundException("회원을 찾을 수 없습니다.")
