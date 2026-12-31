package com.klmin.eodiya.chat.application.port.out

import com.klmin.eodiya.chat.domain.Photo
import java.util.UUID

/** 사진 파일을 두는 곳. 닿지 못하면 UnavailableException. */
interface PhotoStorePort {
    /** 저장소를 정하지 않았으면 false. 나머지는 부르지 않는다. */
    val enabled: Boolean

    fun save(photoId: UUID, photo: Photo)

    /** 없으면 null. */
    fun load(photoId: UUID): ByteArray?

    /** 없어도 된다. */
    fun delete(photoId: UUID)
}
