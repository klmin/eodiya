package com.klmin.eodiya.chat.adapter.out.s3

import com.klmin.eodiya.chat.application.port.out.PhotoStorePort
import com.klmin.eodiya.chat.domain.Photo
import com.klmin.eodiya.common.error.UnavailableException
import org.springframework.http.MediaType
import software.amazon.awssdk.awscore.exception.AwsServiceException
import software.amazon.awssdk.core.exception.SdkException
import software.amazon.awssdk.core.sync.RequestBody
import software.amazon.awssdk.services.s3.S3Client
import software.amazon.awssdk.services.s3.model.NoSuchKeyException
import java.util.UUID

internal class S3PhotoStoreAdapter(private val client: S3Client, private val bucket: String) : PhotoStorePort {

    override val enabled = true

    override fun save(photoId: UUID, photo: Photo) {
        request { client.putObject({ it.bucket(bucket).key(photoId.key).contentType(MediaType.IMAGE_JPEG_VALUE) }, RequestBody.fromBytes(photo.jpeg)) }
    }

    override fun load(photoId: UUID): ByteArray? = request {
        try {
            client.getObjectAsBytes { it.bucket(bucket).key(photoId.key) }.asByteArray()
        } catch (_: NoSuchKeyException) {
            null
        }
    }

    override fun delete(photoId: UUID) {
        request { client.deleteObject { it.bucket(bucket).key(photoId.key) } }
    }

    private val UUID.key get() = "photos/$this"

    private fun <T> request(call: () -> T): T = try {
        call()
    } catch (e: SdkException) {
        throw UnavailableException("지금은 사진을 쓸 수 없습니다. 잠시 후 다시 시도해 주세요.", "s3 ${(e as? AwsServiceException)?.awsErrorDetails()?.errorCode() ?: e.javaClass.simpleName}")
    }
}

/** 버킷을 정하지 않았을 때. 사진만 안 되고 나머지는 그대로다. */
internal object NoPhotoStore : PhotoStorePort {
    override val enabled = false

    override fun save(photoId: UUID, photo: Photo) = unavailable()

    override fun load(photoId: UUID) = unavailable()

    override fun delete(photoId: UUID) = unavailable()

    private fun unavailable(): Nothing = throw UnavailableException("사진을 쓸 수 없습니다.", "photo bucket is not set")
}
