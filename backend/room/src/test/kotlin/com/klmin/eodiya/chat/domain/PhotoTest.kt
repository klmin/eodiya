package com.klmin.eodiya.chat.domain

import com.klmin.eodiya.common.error.DomainValidationException
import com.klmin.eodiya.testPhoto
import org.assertj.core.api.Assertions.assertThat
import org.assertj.core.api.Assertions.assertThatThrownBy
import org.junit.jupiter.api.Test
import javax.imageio.ImageIO

class PhotoTest {

    // 찍은 곳은 EXIF 에, 편집한 흔적은 다른 구역이나 파일 끝에 붙어 온다
    @Test
    fun keepsOnlyThePicture() {
        val file = testPhoto(40, 30, secret = "GPS 37.4979")
        assertThat(String(file, Charsets.ISO_8859_1)).contains("Exif", "GPS 37.4979")

        val jpeg = Photo.clean(file).jpeg

        assertThat(String(jpeg, Charsets.ISO_8859_1)).doesNotContain("Exif", "GPS", "37.4979")
        with(ImageIO.read(jpeg.inputStream())) { assertThat(width to height).isEqualTo(40 to 30) }
    }

    @Test
    fun rejectsWhatIsNotAReasonablePhoto() {
        val photo = testPhoto(10, 10)
        listOf(
            ByteArray(0),
            "<svg onload=alert(1)>".toByteArray(),
            photo.copyOf(photo.size / 3),
            testPhoto(Photo.MAX_SIDE + 1, 1),
            photo + ByteArray(100) { if (it % 2 == 0) 0xFF.toByte() else 0xDA.toByte() },
            ByteArray(Photo.MAX_BYTES + 1),
        ).forEach { assertThatThrownBy { Photo.clean(it) }.isInstanceOf(DomainValidationException::class.java) }
    }
}
