package com.dualclone.engine

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.android.apksig.ApkSigner
import java.io.File
import java.math.BigInteger
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.util.Calendar
import javax.security.auth.x500.X500Principal

/**
 * Signs a repackaged APK with a key generated on the device.
 *
 * The key is an RSA 2048 key created once in the AndroidKeyStore with a
 * self-signed certificate (valid 25 years), so the clone keeps the same
 * signature across updates and the user never has to manage a keystore file.
 * Signing uses Google's official apksig library with v1 + v2 + v3 schemes,
 * which is what Android requires for apps targeting API 30+.
 *
 * Note: the clone is signed with DualClone's key, NOT the original
 * developer's key. Apps that verify their own signature or use Play
 * Integrity / SafetyNet (for example Facebook, bKash and most banking apps)
 * may refuse to run or log in after re-signing. That is an honest,
 * unavoidable limit of APK repackaging — see the README.
 */
object SigningHelper {

    private const val ANDROID_KEYSTORE = "AndroidKeyStore"
    private const val KEY_ALIAS = "dualclone-signing-key"

    fun signApk(context: Context, inputApk: File, outputApk: File) {
        val config = getOrCreateSignerConfig()
        if (outputApk.exists()) outputApk.delete()
        val signer = ApkSigner.Builder(listOf(config))
            .setInputApk(inputApk)
            .setOutputApk(outputApk)
            .setMinSdkVersion(24)
            .setV1SigningEnabled(true)
            .setV2SigningEnabled(true)
            .setV3SigningEnabled(true)
            .build()
        signer.sign()
    }

    private fun getOrCreateSignerConfig(): ApkSigner.SignerConfig {
        val keyStore = KeyStore.getInstance(ANDROID_KEYSTORE).apply { load(null) }
        if (!keyStore.containsAlias(KEY_ALIAS)) {
            val start = Calendar.getInstance()
            val end = Calendar.getInstance().apply { add(Calendar.YEAR, 25) }
            val spec = KeyGenParameterSpec.Builder(
                KEY_ALIAS,
                KeyProperties.PURPOSE_SIGN or KeyProperties.PURPOSE_VERIFY
            )
                .setKeySize(2048)
                .setDigests(KeyProperties.DIGEST_SHA256)
                .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1)
                .setCertificateSubject(X500Principal("CN=DualClone"))
                .setCertificateSerialNumber(BigInteger.ONE)
                .setCertificateNotBefore(start.time)
                .setCertificateNotAfter(end.time)
                .build()
            KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, ANDROID_KEYSTORE)
                .apply {
                    initialize(spec)
                    generateKeyPair()
                }
        }
        val privateKey = keyStore.getKey(KEY_ALIAS, null) as PrivateKey
        val chain = keyStore.getCertificateChain(KEY_ALIAS).map { it as X509Certificate }
        return ApkSigner.SignerConfig.Builder("DualClone", privateKey, chain).build()
    }
}
