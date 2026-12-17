package com.s7rd.launcher

import android.content.Context
import android.os.Build
import android.app.Activity
import android.app.KeyguardManager
import android.content.Intent
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContracts
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_WEAK
import androidx.biometric.BiometricManager.Authenticators.DEVICE_CREDENTIAL
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity
import kotlinx.coroutines.flow.MutableStateFlow
import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * S7R-d App lock. Locked apps (and optionally S7R-d settings) ask for one of:
 * fingerprint / face (phone's own biometrics), a number PIN, or a letters password.
 * The PIN / password is stored only as a salted PBKDF2 hash on this phone.
 */
object AppLock {
    class Request(val title: String, val key: String, val method: LockMethod, val allowBio: Boolean, val onOk: () -> Unit)

    /** Shown by LauncherRoot as the S7R-d lock screen while non-null. */
    val pending = MutableStateFlow<Request?>(null)
    private val unlockedUntil = HashMap<String, Long>()
    private var fails = 0
    var lockedOutUntil = 0L
        private set

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("applock", Context.MODE_PRIVATE)

    fun hasSecret(ctx: Context, m: LockMethod) = prefs(ctx).getString("hash_${m.name}", null) != null

    fun setSecret(ctx: Context, m: LockMethod, secret: String) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        prefs(ctx).edit().putInt("len_${m.name}", secret.length).putString("salt_${m.name}", salt.toHex()).putString("hash_${m.name}", hash(secret, salt).toHex()).apply()
    }

    fun length(ctx: Context, m: LockMethod) = prefs(ctx).getInt("len_${m.name}", 0)

    fun check(ctx: Context, m: LockMethod, secret: String): Boolean {
        val p = prefs(ctx)
        val salt = p.getString("salt_${m.name}", null)?.fromHex() ?: return false
        val want = p.getString("hash_${m.name}", null)?.fromHex() ?: return false
        return MessageDigest.isEqual(want, hash(secret, salt))
    }

    private fun hash(s: String, salt: ByteArray): ByteArray =
        SecretKeyFactory.getInstance("PBKDF2WithHmacSHA1").generateSecret(PBEKeySpec(s.toCharArray(), salt, 20_000, 256)).encoded

    fun bioAvailable(ctx: Context) = BiometricManager.from(ctx).canAuthenticate(BIOMETRIC_WEAK) == BiometricManager.BIOMETRIC_SUCCESS

    /** Asks for the chosen unlock, then runs [onOk]. */
    fun authenticate(activity: FragmentActivity, title: String, key: String, onOk: () -> Unit) {
        if ((unlockedUntil[key] ?: 0) > System.currentTimeMillis()) { onOk(); return }
        val s = Settings.load(activity.getSharedPreferences("launcher", Context.MODE_PRIVATE))
        val method = if (s.lockMethod != LockMethod.Biometric && !hasSecret(activity, s.lockMethod)) LockMethod.Biometric else s.lockMethod
        val done = { unlockedUntil[key] = System.currentTimeMillis() + s.relockSec * 1000L; onOk() }
        if (method == LockMethod.Biometric) biometric(activity, title, allowDeviceCredential = true, onOk = done)
        else pending.value = Request(title, key, method, s.lockBio && bioAvailable(activity), done)
    }

    /** Called by the lock screen. Returns null on success, or an error text. */
    fun submit(ctx: Context, secret: String): String? {
        val r = pending.value ?: return null
        val now = System.currentTimeMillis()
        if (now < lockedOutUntil) return "Too many tries. Wait ${(lockedOutUntil - now) / 1000 + 1}s"
        return if (check(ctx, r.method, secret)) { fails = 0; pending.value = null; r.onOk(); null }
        else {
            fails++
            if (fails >= 5) { lockedOutUntil = now + 30_000; fails = 0; "Wrong 5 times. Locked for 30 seconds" }
            else "Wrong ${if (r.method == LockMethod.Pin) "PIN" else "password"} (${5 - fails} tries left)"
        }
    }

    fun cancel() { pending.value = null }

    /**
     * Fingerprint / face. If none is set up, or the user taps "Use phone lock", it falls back to the phone's own
     * screen lock (PIN / pattern / password), so nobody is ever locked out of their own apps or settings.
     */
    fun biometric(activity: FragmentActivity, title: String, allowDeviceCredential: Boolean = true, onOk: () -> Unit) {
        if (!bioAvailable(activity)) { deviceCredential(activity, title, onOk); return }
        val modern = Build.VERSION.SDK_INT >= 30
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle("Unlock $title").setSubtitle("S7R-d App lock · fingerprint or face")
            .setAllowedAuthenticators(if (modern) BIOMETRIC_WEAK or DEVICE_CREDENTIAL else BIOMETRIC_WEAK)
            .apply { if (!modern) setNegativeButtonText("Use phone lock") }
            .build()
        BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { onOk() }
            override fun onAuthenticationError(code: Int, msg: CharSequence) {
                if (code == BiometricPrompt.ERROR_NEGATIVE_BUTTON || code == BiometricPrompt.ERROR_LOCKOUT ||
                    code == BiometricPrompt.ERROR_LOCKOUT_PERMANENT || code == BiometricPrompt.ERROR_NO_BIOMETRICS ||
                    code == BiometricPrompt.ERROR_HW_NOT_PRESENT || code == BiometricPrompt.ERROR_HW_UNAVAILABLE)
                    deviceCredential(activity, title, onOk)
            }
        }).authenticate(info)
    }

    /** The phone's own screen lock. If the phone has no screen lock at all, there is nothing to check, so it opens. */
    fun deviceCredential(activity: FragmentActivity, title: String, onOk: () -> Unit) {
        val kg = activity.getSystemService(KeyguardManager::class.java)
        if (kg == null || !kg.isDeviceSecure) { onOk(); return }
        if (Build.VERSION.SDK_INT >= 30) {
            val info = BiometricPrompt.PromptInfo.Builder().setTitle("Unlock $title").setSubtitle("Use your phone's screen lock")
                .setAllowedAuthenticators(DEVICE_CREDENTIAL).build()
            BiometricPrompt(activity, ContextCompat.getMainExecutor(activity), object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) { onOk() }
            }).authenticate(info)
            return
        }
        @Suppress("DEPRECATION")
        val intent: Intent = kg.createConfirmDeviceCredentialIntent("Unlock $title", "S7R-d · use your phone's screen lock") ?: run { onOk(); return }
        var launcher: ActivityResultLauncher<Intent>? = null
        launcher = activity.activityResultRegistry.register("s7cred_${System.nanoTime()}", ActivityResultContracts.StartActivityForResult()) { r ->
            launcher?.unregister()
            if (r.resultCode == Activity.RESULT_OK) onOk()
        }
        launcher.launch(intent)
    }

    /** "Forgot PIN?" on the S7R-d lock screen: prove it's you with the phone's screen lock, then pick a new PIN. */
    fun recover(activity: FragmentActivity) {
        val r = pending.value ?: return
        deviceCredential(activity, r.title) {
            prefs(activity).edit().remove("hash_${r.method.name}").remove("salt_${r.method.name}").remove("len_${r.method.name}").apply()
            fails = 0; lockedOutUntil = 0; pending.value = null; r.onOk()
            Actions.toast(activity, "${r.method.label} removed. Set a new one in Settings › App lock")
        }
    }

    private fun ByteArray.toHex() = joinToString("") { "%02x".format(it) }
    private fun String.fromHex() = chunked(2).map { it.toInt(16).toByte() }.toByteArray()
}
