package com.macroflow.core.system

import android.Manifest
import android.accessibilityservice.AccessibilityServiceInfo
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import android.view.inputmethod.InputMethodManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.macroflow.core.model.CHATGPT_PACKAGE_NAME
import com.macroflow.core.model.SystemPermissionSnapshot
import com.macroflow.core.model.TargetApplication

data class InstalledTargetApp(
    val target: TargetApplication,
    val isInstalled: Boolean,
    val icon: Drawable?
)

class AndroidSystemInspector(private val context: Context) {

    fun inspect(targetPackageName: String): SystemPermissionSnapshot {
        return SystemPermissionSnapshot(
            isTargetAppInstalled = isPackageInstalled(targetPackageName),
            isAccessibilityServiceEnabled = isOurAccessibilityEnabled(),
            isCustomKeyboardEnabled = isOurImeEnabled(),
            isCustomKeyboardSelected = isOurImeSelected(),
            areNotificationsAllowed = areNotificationsAllowed()
        )
    }

    fun isPackageInstalled(packageName: String): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                context.packageManager.getPackageInfo(
                    packageName,
                    PackageManager.PackageInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                context.packageManager.getPackageInfo(packageName, 0)
            }
            true
        } catch (_: PackageManager.NameNotFoundException) {
            false
        }
    }

    fun loadAppIcon(packageName: String): Drawable? {
        return try {
            context.packageManager.getApplicationIcon(packageName)
        } catch (_: PackageManager.NameNotFoundException) {
            null
        }
    }

    fun queryCompatibleApplications(): List<InstalledTargetApp> {
        val pm = context.packageManager
        val launcherIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(
                launcherIntent,
                PackageManager.ResolveInfoFlags.of(0)
            )
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(launcherIntent, 0)
        }

        val discovered = resolveInfos
            .mapNotNull { info ->
                val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                if (pkg == context.packageName) return@mapNotNull null
                val label = info.loadLabel(pm)?.toString()?.takeIf { it.isNotBlank() } ?: pkg
                val icon = runCatching { info.loadIcon(pm) }.getOrNull()
                InstalledTargetApp(
                    target = TargetApplication(
                        packageName = pkg,
                        displayName = label,
                        isChatGptDefault = pkg == CHATGPT_PACKAGE_NAME
                    ),
                    isInstalled = true,
                    icon = icon
                )
            }
            .distinctBy { it.target.packageName }
            .sortedBy { it.target.displayName.lowercase() }

        val chatGptItem = discovered.firstOrNull { it.target.packageName == CHATGPT_PACKAGE_NAME }
            ?: InstalledTargetApp(
                target = TargetApplication(
                    packageName = CHATGPT_PACKAGE_NAME,
                    displayName = "ChatGPT",
                    isChatGptDefault = true
                ),
                isInstalled = isPackageInstalled(CHATGPT_PACKAGE_NAME),
                icon = loadAppIcon(CHATGPT_PACKAGE_NAME)
            )

        val others = discovered.filterNot { it.target.packageName == CHATGPT_PACKAGE_NAME }
        return listOf(chatGptItem) + others
    }

    private fun isOurAccessibilityEnabled(): Boolean {
        val am = context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
            ?: return false
        val enabledServices = am.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_GENERIC)
        return enabledServices.any {
            it.resolveInfo?.serviceInfo?.packageName == context.packageName
        }
    }

    private fun isOurImeEnabled(): Boolean {
        val imm = context.getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            ?: return false
        return imm.enabledInputMethodList.any { it.packageName == context.packageName }
    }

    private fun isOurImeSelected(): Boolean {
        val defaultIme = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.DEFAULT_INPUT_METHOD
        ) ?: return false
        return defaultIme.startsWith("${context.packageName}/")
    }

    private fun areNotificationsAllowed(): Boolean {
        val postGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        return postGranted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun openAccessibilitySettingsIntent(): Intent =
        Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun openInputMethodSettingsIntent(): Intent =
        Intent(Settings.ACTION_INPUT_METHOD_SETTINGS).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)

    fun openAppNotificationSettingsIntent(): Intent =
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).apply {
            putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

    fun openApplicationDetailsIntent(): Intent =
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
            data = Uri.fromParts("package", context.packageName, null)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
}
