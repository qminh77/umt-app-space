package com.example.csvc_umt.core.session

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.AtomicFile
import java.io.File
import java.io.IOException
import java.security.GeneralSecurityException
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

internal interface RefreshTokenStore {
    fun read(): String?

    fun write(value: String)

    fun clear()
}

/** A single atomic record in noBackupFilesDir. The AES key never leaves Android Keystore. */
internal class KeystoreRefreshTokens(context: Context, origin: String) : RefreshTokenStore {
    private val file = AtomicFile(File(context.noBackupFilesDir, "session.bin"))
    private val binding = origin.toByteArray(Charsets.UTF_8)
    private val alias = "csvc.refresh.v1"

    private fun key(create: Boolean): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        val existing = store.getKey(alias, null) as? SecretKey
        if (existing != null) return existing
        if (!create) throw GeneralSecurityException("Missing session key")
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore").run {
            init(
                KeyGenParameterSpec.Builder(
                        alias,
                        KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT,
                    )
                    .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                    .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                    .build()
            )
            generateKey()
        }
    }

    override fun read(): String? {
        if (!file.baseFile.exists()) return null
        return try {
            val bytes = file.readFully()
            if (bytes.size < 29) throw IOException("Invalid session record")
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.DECRYPT_MODE, key(false), GCMParameterSpec(128, bytes, 0, 12))
            cipher.updateAAD(binding)
            String(cipher.doFinal(bytes, 12, bytes.size - 12), Charsets.UTF_8)
        } catch (_: GeneralSecurityException) {
            clear()
            null
        }
    }

    override fun write(value: String) {
        try {
            val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            cipher.init(Cipher.ENCRYPT_MODE, key(true))
            cipher.updateAAD(binding)
            val record = cipher.iv + cipher.doFinal(value.toByteArray(Charsets.UTF_8))
            val output = file.startWrite()
            try {
                output.write(record)
                file.finishWrite(output)
            } catch (e: IOException) {
                file.failWrite(output)
                throw e
            }
        } catch (e: GeneralSecurityException) {
            throw IOException("Cannot secure session", e)
        }
    }

    override fun clear() {
        file.delete()
        if (file.baseFile.exists()) throw IOException("Cannot clear session")
    }
}
