package com.example.security

import android.content.Context
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.os.Debug
import com.example.BuildConfig
import java.io.File
import java.security.MessageDigest

data class SecurityReport(
    val isReleaseHardened: Boolean,
    val isKeystoreVaultActive: Boolean,
    val isHttpsEnforced: Boolean,
    val isTamperBlocked: Boolean,
    val isRootOrHookDetected: Boolean,
    val signingFingerprintShort: String
)

object AppIntegrityGuard {

    fun isReleaseTampered(context: Context): Boolean {
        if (BuildConfig.DEBUG) return false
        val debuggableFlagSet = (context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE) != 0
        val debuggerAttached = Debug.isDebuggerConnected() || Debug.waitingForDebugger()
        val hookDetected = hasHookArtifacts()
        return debuggableFlagSet || debuggerAttached || hookDetected
    }

    fun isRootedDevice(): Boolean {
        val buildTags = Build.TAGS
        if (buildTags != null && buildTags.contains("test-keys")) return true
        val suPaths = listOf(
            "/system/app/Superuser.apk",
            "/sbin/su",
            "/system/bin/su",
            "/system/xbin/su",
            "/data/local/xbin/su",
            "/data/local/bin/su",
            "/system/sd/xbin/su",
            "/system/bin/failsafe/su",
            "/data/local/su",
            "/su/bin/su"
        )
        return suPaths.any { path ->
            runCatching { File(path).exists() }.getOrDefault(false)
        }
    }

    fun hasHookArtifacts(): Boolean {
        val suspiciousFiles = listOf(
            "/data/local/tmp/frida-server",
            "/data/local/tmp/re.frida.server",
            "/system/framework/XposedBridge.jar"
        )
        if (suspiciousFiles.any { runCatching { File(it).exists() }.getOrDefault(false) }) {
            return true
        }
        return runCatching {
            File("/proc/self/maps").bufferedReader().useLines { lines ->
                lines.any { line ->
                    line.contains("frida", ignoreCase = true) ||
                        line.contains("xposed", ignoreCase = true) ||
                        line.contains("substrate", ignoreCase = true)
                }
            }
        }.getOrDefault(false)
    }

    @Suppress("DEPRECATION")
    fun getSigningSha256(context: Context): String {
        return try {
            val pm = context.packageManager
            val signatures = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                val info = pm.getPackageInfo(
                    context.packageName,
                    PackageManager.GET_SIGNING_CERTIFICATES
                )
                info.signingInfo?.apkContentsSigners
            } else {
                pm.getPackageInfo(
                    context.packageName,
                    PackageManager.GET_SIGNATURES
                ).signatures
            }
            val certBytes = signatures?.firstOrNull()?.toByteArray() ?: return "غير متاح"
            val digest = MessageDigest.getInstance("SHA-256").digest(certBytes)
            digest.joinToString(":") { "%02X".format(it) }
        } catch (_: Exception) {
            "غير متاح"
        }
    }

    fun evaluate(context: Context): SecurityReport {
        val fullSha = getSigningSha256(context)
        val shortSha = if (fullSha.length > 23) "${fullSha.take(17)}..." else fullSha
        return SecurityReport(
            isReleaseHardened = !BuildConfig.DEBUG,
            isKeystoreVaultActive = SecureVault.isKeystoreReady(),
            isHttpsEnforced = true,
            isTamperBlocked = isReleaseTampered(context),
            isRootOrHookDetected = isRootedDevice() || hasHookArtifacts(),
            signingFingerprintShort = shortSha
        )
    }
}
