package com.example.security

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import java.io.File

data class SecurityPosture(
    val isRooted: Boolean,
    val isEmulator: Boolean,
    val hasInternetPermission: Boolean,
    val keystoreActive: Boolean,
    val rootIndicators: List<String>,
    val emulatorIndicators: List<String>
) {
    fun areSensitiveFeaturesRestricted(settings: AppSettingsState): Boolean {
        val rootBlocked = isRooted && settings.restrictSensitiveOnRooted
        val envBlocked = (isEmulator || isRooted) && settings.strictEnvironmentLock
        return rootBlocked || envBlocked
    }
}

/**
 * Evaluates device integrity (root indicators, emulator heuristics) and verifies
 * zero-network manifest posture in accordance with OWASP MASVS-RESILIENCE.
 */
object DeviceSecurityChecker {

    private val suBinaryPaths = listOf(
        "/system/bin/su",
        "/system/xbin/su",
        "/sbin/su",
        "/system/app/Superuser.apk",
        "/data/local/su",
        "/data/local/bin/su",
        "/data/local/xbin/su",
        "/system/sd/xbin/su",
        "/system/bin/failsafe/su",
        "/sbin/.magisk",
        "/data/adb/magisk",
        "/system/xbin/busybox"
    )

    fun isEmulatorEnvironment(): Boolean {
        val fingerprint = Build.FINGERPRINT.orEmpty()
        val model = Build.MODEL.orEmpty()
        val manufacturer = Build.MANUFACTURER.orEmpty()
        val brand = Build.BRAND.orEmpty()
        val device = Build.DEVICE.orEmpty()
        val product = Build.PRODUCT.orEmpty()
        val hardware = Build.HARDWARE.orEmpty()

        return fingerprint.startsWith("generic") ||
            fingerprint.startsWith("unknown") ||
            model.contains("google_sdk") ||
            model.contains("Emulator") ||
            model.contains("Android SDK built for") ||
            manufacturer.contains("Genymotion", ignoreCase = true) ||
            (brand.startsWith("generic") && device.startsWith("generic")) ||
            hardware.contains("goldfish") ||
            hardware.contains("ranchu") ||
            hardware.contains("vbox86") ||
            product.contains("sdk_gphone") ||
            product.contains("emulator") ||
            product.contains("simulator")
    }

    fun evaluate(context: Context, keystoreActive: Boolean): SecurityPosture {
        val rootIndicators = mutableListOf<String>()
        if (Build.TAGS?.contains("test-keys") == true) {
            rootIndicators += "test-keys"
        }
        suBinaryPaths.forEach { path ->
            if (runCatching { File(path).exists() }.getOrDefault(false)) {
                rootIndicators += path
            }
        }

        val emulatorIndicators = mutableListOf<String>()
        val fingerprint = Build.FINGERPRINT.orEmpty()
        val model = Build.MODEL.orEmpty()
        val manufacturer = Build.MANUFACTURER.orEmpty()
        val brand = Build.BRAND.orEmpty()
        val device = Build.DEVICE.orEmpty()
        val product = Build.PRODUCT.orEmpty()
        val hardware = Build.HARDWARE.orEmpty()

        if (fingerprint.startsWith("generic") || fingerprint.startsWith("unknown")) {
            emulatorIndicators += "fingerprint:$fingerprint"
        }
        if (model.contains("google_sdk") || model.contains("Emulator") || model.contains("Android SDK built for")) {
            emulatorIndicators += "model:$model"
        }
        if (manufacturer.contains("Genymotion", ignoreCase = true)) {
            emulatorIndicators += "manufacturer:$manufacturer"
        }
        if (brand.startsWith("generic") && device.startsWith("generic")) {
            emulatorIndicators += "brand_device:$brand/$device"
        }
        if (hardware.contains("goldfish") || hardware.contains("ranchu") || hardware.contains("vbox86")) {
            emulatorIndicators += "hardware:$hardware"
        }
        if (product.contains("sdk_gphone") || product.contains("emulator") || product.contains("simulator")) {
            emulatorIndicators += "product:$product"
        }

        val hasInternet = runCatching {
            val pm = context.packageManager
            val info = pm.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS)
            info.requestedPermissions?.contains(android.Manifest.permission.INTERNET) == true
        }.getOrDefault(false)

        return SecurityPosture(
            isRooted = rootIndicators.isNotEmpty(),
            isEmulator = emulatorIndicators.isNotEmpty(),
            hasInternetPermission = hasInternet,
            keystoreActive = keystoreActive,
            rootIndicators = rootIndicators,
            emulatorIndicators = emulatorIndicators
        )
    }
}
