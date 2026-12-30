package com.klmin.eodiya.member.adapter.out.event

import com.klmin.eodiya.common.outbox.Outbox
import com.klmin.eodiya.member.application.port.out.PublishMemberEventPort
import com.klmin.eodiya.member.domain.Member
import org.apache.kafka.common.config.TopicConfig
import org.springframework.context.annotation.Bean
import org.springframework.context.annotation.Configuration
import org.springframework.kafka.config.TopicBuilder
import org.springframework.stereotype.Component
import java.time.Duration
import java.util.UUID

/** 형식은 events/member-saved.v1.json, events/member-withdrawn.v1.json */
@Component
internal class MemberEventAdapter(private val outbox: Outbox) : PublishMemberEventPort {

    override fun saved(member: Member) = outbox.append(CHANNEL, member.id, "member-saved.v1", MemberSaved(member.id, member.nickname))

    override fun withdrawn(memberId: UUID) = outbox.append(CHANNEL, memberId, "member-withdrawn.v1", MemberWithdrawn(memberId))

    private data class MemberSaved(val memberId: UUID, val nickname: String)

    private data class MemberWithdrawn(val memberId: UUID)

    private companion object {
        const val CHANNEL = "member"
    }
}

@Configuration(proxyBeanMethods = false)
internal class MemberTopicConfig {

    // 회원마다 마지막 이벤트만 남긴다. 사본을 두는 서비스가 언제든 처음부터 읽어 채울 수 있다.
    // 탈퇴하거나 바꾸기 전의 닉네임은, 하루가 지난 뒤 그 파티션에 다음 이벤트가 오면 지워진다 (Kafka 는 쓰는 중인 조각을 정리하지 않는다)
    @Bean
    fun memberTopic() = TopicBuilder.name("eodiya.member")
        .partitions(3)
        .compact()
        .config(TopicConfig.MAX_COMPACTION_LAG_MS_CONFIG, Duration.ofDays(1).toMillis().toString())
        .build()
}
