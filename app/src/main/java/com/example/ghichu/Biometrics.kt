package com.example.ghichu

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/** Một yêu cầu xác thực đang chờ: khi thành công thì chạy [onSuccess]. */
class AuthRequest(val subtitle: String, val onSuccess: () -> Unit)

object Biometrics {
    // Vân tay (hoặc sinh trắc học khác), tự chuyển sang mã/hình/mật khẩu khóa màn hình nếu máy không có vân tay.
    private const val AUTH = BiometricManager.Authenticators.BIOMETRIC_WEAK or
        BiometricManager.Authenticators.DEVICE_CREDENTIAL

    fun available(ctx: Context): Boolean =
        BiometricManager.from(ctx).canAuthenticate(AUTH) == BiometricManager.BIOMETRIC_SUCCESS

    fun authenticate(
        activity: FragmentActivity, title: String, subtitle: String,
        onSuccess: () -> Unit, onCancel: () -> Unit
    ) {
        val prompt = BiometricPrompt(
            activity, ContextCompat.getMainExecutor(activity),
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) = onSuccess()
                override fun onAuthenticationError(errorCode: Int, errString: CharSequence) = onCancel()
            }
        )
        prompt.authenticate(
            BiometricPrompt.PromptInfo.Builder()
                .setTitle(title).setSubtitle(subtitle).setAllowedAuthenticators(AUTH).build()
        )
    }
}
