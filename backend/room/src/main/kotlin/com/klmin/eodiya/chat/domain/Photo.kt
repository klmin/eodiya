package com.klmin.eodiya.chat.domain

import com.klmin.eodiya.common.error.DomainValidationException
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.io.IOException
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam
import javax.imageio.stream.MemoryCacheImageInputStream
import javax.imageio.stream.MemoryCacheImageOutputStream

/**
 * 메시지로 보내는 사진. clean 으로만 만든다. 받은 파일을 그대로 두지 않고 그림만 새로 그려,
 * 찍은 곳 같은 딸린 정보(EXIF)나 숨긴 데이터가 저장될 길이 없다. 로그에 남지 않게 toString 을 가린다.
 */
class Photo private constructor(val jpeg: ByteArray) {

    override fun toString() = "Photo(****)"

    companion object {
        /** 받는 파일의 크기. 화면이 줄여서 보내므로 보통 1MB 도 안 된다. */
        const val MAX_BYTES = 3 * 1024 * 1024
        const val MAX_SIDE = 2048

        /** 겹쳐 그리는 횟수. 보통 10번쯤이다. 작은 파일에 수만 번을 넣어 서버를 붙잡아 두는 것을 막는다. */
        private const val MAX_SCANS = 30
        private const val QUALITY = 0.85f

        fun clean(file: ByteArray): Photo {
            if (file.size > MAX_BYTES) throw DomainValidationException("사진이 너무 큽니다.")
            val image = try {
                file.takeIf { it.countScans() <= MAX_SCANS }?.let(::read)
            } catch (_: IOException) {
                null
            } catch (_: RuntimeException) {
                // 깨진 파일에는 라이브러리가 여러 예외를 던진다
                null
            }
            return Photo(write(image ?: throw DomainValidationException("JPEG 사진만 보낼 수 있습니다.")))
        }

        // FF DA 는 겹 하나의 시작이고, 그림 데이터 안에는 나오지 않는다
        private fun ByteArray.countScans() = (1..lastIndex).count { this[it - 1] == 0xFF.toByte() && this[it] == 0xDA.toByte() }

        private fun read(file: ByteArray): BufferedImage? {
            val reader = ImageIO.getImageReadersByFormatName("jpeg").next()
            try {
                reader.setInput(MemoryCacheImageInputStream(file.inputStream()), true, true)
                // 작은 파일이 풀면 수 GB 가 되기도 한다. 풀기 전에 크기부터 본다
                if (reader.getWidth(0) > MAX_SIDE || reader.getHeight(0) > MAX_SIDE) return null
                return reader.read(0)
            } finally {
                reader.dispose()
            }
        }

        private fun write(image: BufferedImage): ByteArray {
            val bytes = ByteArrayOutputStream()
            val writer = ImageIO.getImageWritersByFormatName("jpeg").next()
            try {
                MemoryCacheImageOutputStream(bytes).use { output ->
                    writer.output = output
                    val param = writer.defaultWriteParam.apply {
                        compressionMode = ImageWriteParam.MODE_EXPLICIT
                        compressionQuality = QUALITY
                    }
                    writer.write(null, IIOImage(image, null, null), param)
                }
            } finally {
                writer.dispose()
            }
            return bytes.toByteArray()
        }
    }
}
