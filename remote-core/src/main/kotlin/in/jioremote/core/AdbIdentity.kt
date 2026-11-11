package `in`.jioremote.core

import java.math.BigInteger
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.KeyPair
import java.security.interfaces.RSAPublicKey
import java.util.Base64

/** Android's 524-byte RSAPublicKey wire structure, followed by a readable client name. */
fun adbPublicKey(key: RSAPublicKey): ByteArray {
    require(key.modulus.bitLength() == 2048)
    val n = key.modulus
    val base = BigInteger.ONE.shiftLeft(32)
    val rr = BigInteger.ONE.shiftLeft(4096).mod(n)
    val buffer = ByteBuffer.allocate(524).order(ByteOrder.LITTLE_ENDIAN)
    buffer.putInt(64)
    buffer.putInt(n.mod(base).modInverse(base).negate().toInt())
    for (value in listOf(n, rr)) repeat(64) { buffer.putInt(value.shiftRight(it * 32).toInt()) }
    buffer.putInt(key.publicExponent.toInt())
    return (Base64.getEncoder().encodeToString(buffer.array()) + " JioRemote@Android\u0000").toByteArray(Charsets.UTF_8)
}

fun interface IdentityProvider { fun load(): KeyPair }
