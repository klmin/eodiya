package com.klmin.eodiya.push.adapter.out.webpush

import java.math.BigInteger
import java.security.AlgorithmParameters
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.security.spec.ECParameterSpec
import java.security.spec.ECPoint
import java.security.spec.ECPrivateKeySpec
import java.security.spec.ECPublicKeySpec
import java.util.Base64

/** 웹 푸시가 쓰는 P-256 키. 공개키는 0x04 뒤에 x, y 를 32바이트씩 붙인 65바이트로 주고받는다. */
internal object P256 {
    private const val COORDINATE_BYTES = 32
    private const val UNCOMPRESSED: Byte = 4
    private val parameters: ECParameterSpec = AlgorithmParameters.getInstance("EC").apply { init(ECGenParameterSpec("secp256r1")) }
        .getParameterSpec(ECParameterSpec::class.java)
    private val keyFactory = KeyFactory.getInstance("EC")

    fun generate(): KeyPair = KeyPairGenerator.getInstance("EC").apply { initialize(parameters) }.generateKeyPair()

    fun keyPair(publicKey: ByteArray, privateKey: ByteArray) = KeyPair(publicKey(publicKey), keyFactory.generatePrivate(ECPrivateKeySpec(BigInteger(1, privateKey), parameters)))

    fun publicKey(bytes: ByteArray): ECPublicKey {
        require(bytes.size == 1 + 2 * COORDINATE_BYTES && bytes[0] == UNCOMPRESSED) { "not an uncompressed P-256 public key" }
        val x = BigInteger(1, bytes.copyOfRange(1, 1 + COORDINATE_BYTES))
        val y = BigInteger(1, bytes.copyOfRange(1 + COORDINATE_BYTES, bytes.size))
        return keyFactory.generatePublic(ECPublicKeySpec(ECPoint(x, y), parameters)) as ECPublicKey
    }

    fun encode(key: ECPublicKey): ByteArray = byteArrayOf(UNCOMPRESSED) + key.w.affineX.toCoordinate() + key.w.affineY.toCoordinate()

    // BigInteger 는 앞의 0 을 빼거나 부호 바이트를 붙이므로 항상 32바이트로 맞춘다
    private fun BigInteger.toCoordinate(): ByteArray = toByteArray().takeLast(COORDINATE_BYTES).toByteArray().let { ByteArray(COORDINATE_BYTES - it.size) + it }
}

internal fun ByteArray.toBase64Url(): String = Base64.getUrlEncoder().withoutPadding().encodeToString(this)

internal fun String.fromBase64Url(): ByteArray = Base64.getUrlDecoder().decode(this)
