package com.klmin.eodiya.chat.application.service

import com.klmin.eodiya.chat.adapter.out.s3.NoPhotoStore
import com.klmin.eodiya.chat.application.port.`in`.SendPhotoCommand
import com.klmin.eodiya.chat.application.port.out.PhotoTrashPort
import com.klmin.eodiya.common.error.UnavailableException
import com.klmin.eodiya.testPhoto
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import org.mockito.Mockito.mock
import org.mockito.Mockito.verifyNoInteractions
import java.time.Clock
import java.util.UUID

class PhotoServiceTest {

    // 지울 것으로 적으면 저장소가 없어 영영 지우지 못하고 계속 다시 한다
    @Test
    fun leavesNothingToDiscardWithoutAStore() {
        val trash = mock(PhotoTrashPort::class.java)
        val service = PhotoService(mock(), mock(), mock(), mock(), NoPhotoStore, trash, Clock.systemUTC())

        assertThatThrownBy { service.sendPhoto(SendPhotoCommand(UUID.randomUUID(), UUID.randomUUID(), testPhoto(10, 10))) }.isInstanceOf(UnavailableException::class.java)

        assertThat(service.discardNext()).isFalse()
        verifyNoInteractions(trash)
    }
}
