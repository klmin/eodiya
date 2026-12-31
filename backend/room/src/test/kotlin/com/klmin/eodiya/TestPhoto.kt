package com.klmin.eodiya

import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO

/** 카메라가 만든 것처럼 EXIF 구역과 파일 끝에 secret 을 넣은 JPEG. */
fun testPhoto(width: Int, height: Int, secret: String = "secret"): ByteArray {
    val jpeg = ByteArrayOutputStream().also { ImageIO.write(BufferedImage(width, height, BufferedImage.TYPE_INT_RGB), "jpeg", it) }.toByteArray()
    val exif = "Exif\u0000\u0000$secret".toByteArray(Charsets.ISO_8859_1)
    val length = exif.size + 2
    val segment = byteArrayOf(0xFF.toByte(), 0xE1.toByte(), (length shr 8).toByte(), length.toByte()) + exif
    return jpeg.copyOfRange(0, 2) + segment + jpeg.copyOfRange(2, jpeg.size) + secret.toByteArray()
}
