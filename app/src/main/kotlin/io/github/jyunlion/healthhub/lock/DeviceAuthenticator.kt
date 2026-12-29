package io.github.jyunlion.healthhub.lock

import android.app.Activity
import android.app.KeyguardManager
import android.hardware.biometrics.BiometricManager.Authenticators
import android.hardware.biometrics.BiometricPrompt
import android.os.CancellationSignal
import io.github.jyunlion.healthhub.R

interface DeviceAuthenticator {
    fun isAvailable(): Boolean

    fun authenticate(onSuccess: () -> Unit)
}

class SystemDeviceAuthenticator(private val activity: Activity) : DeviceAuthenticator {
    override fun isAvailable(): Boolean = activity.getSystemService(KeyguardManager::class.java).isDeviceSecure

    override fun authenticate(onSuccess: () -> Unit) {
        BiometricPrompt.Builder(activity)
            .setTitle(activity.getString(R.string.lock_prompt))
            .setAllowedAuthenticators(Authenticators.BIOMETRIC_STRONG or Authenticators.DEVICE_CREDENTIAL)
            .build()
            .authenticate(
                CancellationSignal(),
                activity.mainExecutor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
                },
            )
    }
}
