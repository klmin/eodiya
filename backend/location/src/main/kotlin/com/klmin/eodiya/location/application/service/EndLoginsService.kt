package com.klmin.eodiya.location.application.service

import com.klmin.eodiya.location.application.port.`in`.EndLoginsUseCase
import com.klmin.eodiya.location.application.port.out.EndedLoginPort
import org.springframework.stereotype.Service

@Service
class EndLoginsService(private val endedLoginPort: EndedLoginPort) : EndLoginsUseCase {

    override fun end(loginIds: List<String>) = endedLoginPort.end(loginIds)

    override fun isEnded(loginId: String) = endedLoginPort.isEnded(loginId)
}
