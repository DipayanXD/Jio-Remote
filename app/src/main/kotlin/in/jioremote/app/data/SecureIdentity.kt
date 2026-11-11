package `in`.jioremote.app.data

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import `in`.jioremote.core.IdentityProvider
import java.io.File
import java.nio.ByteBuffer
import java.security.KeyFactory
import java.security.KeyPair
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.spec.PKCS8EncodedKeySpec
import java.security.spec.X509EncodedKeySpec
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** No plaintext private key on disk; wrapping key is non-exportable in Android Keystore. */
class SecureIdentity(context: Context) : IdentityProvider {
    private val file = AtomicFile(File(context.noBackupFilesDir, "adb-identity-v1.enc"))
    private val alias = "jio-remote-identity-wrap-v1"

    @Synchronized override fun load(): KeyPair {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (file.baseFile.exists()) {
            val key = store.getKey(alias, null) as? SecretKey
                ?: error("Identity wrapping key is missing. Clear app data and authorize the new identity.")
            val encrypted = file.readFully()
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, encrypted.copyOfRange(0, 12)))
            val plain = cipher.doFinal(encrypted.copyOfRange(12, encrypted.size))
            try {
                val buffer = ByteBuffer.wrap(plain)
                val privateSize = buffer.int
                require(privateSize in 1..4096 && privateSize < buffer.remaining()) { "Invalid identity file" }
                val privateBytes = ByteArray(privateSize).also(buffer::get)
                try {
                    val publicBytes = ByteArray(buffer.remaining()).also(buffer::get)
                    val factory = KeyFactory.getInstance("RSA")
                    return KeyPair(factory.generatePublic(X509EncodedKeySpec(publicBytes)),
                        factory.generatePrivate(PKCS8EncodedKeySpec(privateBytes)))
                } finally { privateBytes.fill(0) }
            } finally { plain.fill(0) }
        }
        val key = (store.getKey(alias, null) as? SecretKey) ?: KeyGenerator
            .getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").apply {
                init(KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .setKeySize(256).build())
            }.generateKey()
        val pair = KeyPairGenerator.getInstance("RSA").apply { initialize(2048) }.generateKeyPair()
        val privateBytes = pair.private.encoded
        val publicBytes = pair.public.encoded
        val plain = ByteBuffer.allocate(4 + privateBytes.size + publicBytes.size)
            .putInt(privateBytes.size).put(privateBytes).put(publicBytes).array()
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key) }
            val encrypted = cipher.doFinal(plain)
            val output = file.startWrite()
            try { output.write(cipher.iv + encrypted); file.finishWrite(output) }
            catch (e: Exception) { file.failWrite(output); throw e }
        } finally { plain.fill(0); privateBytes.fill(0) }
        return pair
    }
}
