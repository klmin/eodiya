package com.klmin.eodiya.push.adapter.out.webpush

import java.nio.ByteBuffer
import java.security.KeyPair
import java.security.SecureRandom
import java.security.interfaces.ECPublicKey
import javax.crypto.Cipher
import javax.crypto.KDF
import javax.crypto.KeyAgreement
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.HKDFParameterSpec
import javax.crypto.spec.SecretKeySpec

/** 구독한 브라우저만 풀 수 있게 암호화한다 (RFC 8291, RFC 8188 aes128gcm). 푸시 서비스는 내용을 볼 수 없다. */
internal object WebPushEncryption {
    private const val RECORD_SIZE = 4096
    private const val LAST_RECORD: Byte = 2
    private const val SALT_BYTES = 16
    private val random = SecureRandom()

    fun encrypt(
        text: ByteArray,
        browserKey: ByteArray,
        auth: ByteArray,
        // 메시지마다 새로 만든다. 테스트에서만 정해 준다
        serverKeys: KeyPair = P256.generate(),
        salt: ByteArray = randomSalt(),
    ): ByteArray {
        val serverKey = P256.encode(serverKeys.public as ECPublicKey)
        val sharedSecret = KeyAgreement.getInstance("ECDH").run {
            init(serverKeys.private)
            doPhase(P256.publicKey(browserKey), true)
            generateSecret()
        }
        val key = hkdf(sharedSecret, auth, "WebPush: info\u0000".toByteArray() + browserKey + serverKey, 32)
        val contentKey = hkdf(key, salt, "Content-Encoding: aes128gcm\u0000".toByteArray(), 16)
        val nonce = hkdf(key, salt, "Content-Encoding: nonce\u0000".toByteArray(), 12)
        val encrypted = Cipher.getInstance("AES/GCM/NoPadding").run {
            init(Cipher.ENCRYPT_MODE, SecretKeySpec(contentKey, "AES"), GCMParameterSpec(128, nonce))
            doFinal(text + LAST_RECORD)
        }
        val header = ByteBuffer.allocate(SALT_BYTES + Int.SIZE_BYTES + 1 + serverKey.size)
            .put(salt).putInt(RECORD_SIZE).put(serverKey.size.toByte()).put(serverKey)
        return header.array() + encrypted
    }

    private fun randomSalt(): ByteArray {
        val salt = ByteArray(SALT_BYTES)
        random.nextBytes(salt)
        return salt
    }

    private fun hkdf(secret: ByteArray, salt: ByteArray, info: ByteArray, length: Int): ByteArray = KDF.getInstance("HKDF-SHA256")
        .deriveData(HKDFParameterSpec.ofExtract().addIKM(secret).addSalt(salt).thenExpand(info, length))
}
