package io.github.varadaraj772.muto.modules.firewall.shizuku

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.util.Log
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import rikka.shizuku.Shizuku

enum class ShizukuPermission { GRANTED, DENIED, UNKNOWN }

data class ShizukuInfo(
    val installed: Boolean = false,
    val running: Boolean = false,
    val permission: ShizukuPermission = ShizukuPermission.UNKNOWN,
    val isRoot: Boolean = false,
    val version: Int = 0,
    val shouldShowRationale: Boolean = false,
) {
    val ready: Boolean get() = running && permission == ShizukuPermission.GRANTED
}

/**
 * Owns the Shizuku binder lifecycle and permission flow. No UI or firewall logic
 * lives here: screens observe [state] and call [requestPermission] explicitly.
 */
class ShizukuManager(context: Context) {

    private val appContext = context.applicationContext

    private val _state = MutableStateFlow(ShizukuInfo())
    val state: StateFlow<ShizukuInfo> = _state.asStateFlow()

    private val binderReceived = Shizuku.OnBinderReceivedListener {
        refresh()
    }

    private val binderDead = Shizuku.OnBinderDeadListener {
        _state.update {
            it.copy(running = false, permission = ShizukuPermission.UNKNOWN, isRoot = false)
        }
    }

    private val permissionResult = Shizuku.OnRequestPermissionResultListener { _, grantResult ->
        Log.d(TAG, "Shizuku permission result: $grantResult")
        refresh()
    }

    init {
        runCatching {
            Shizuku.addBinderReceivedListenerSticky(binderReceived)
            Shizuku.addBinderDeadListener(binderDead)
            Shizuku.addRequestPermissionResultListener(permissionResult)
        }.onFailure { Log.w(TAG, "Shizuku API unavailable", it) }
        refresh()
    }

    /** Re-reads binder/permission/backend state from Shizuku. Safe to call often. */
    fun refresh() {
        val installed = isShizukuInstalled()
        val running = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        if (!running) {
            _state.update {
                it.copy(
                    installed = installed,
                    running = false,
                    permission = ShizukuPermission.UNKNOWN,
                    isRoot = false,
                    version = 0,
                    shouldShowRationale = false,
                )
            }
            return
        }

        val permission = runCatching {
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                ShizukuPermission.GRANTED
            } else {
                ShizukuPermission.DENIED
            }
        }.getOrDefault(ShizukuPermission.UNKNOWN)
        val root = runCatching { Shizuku.getUid() == 0 }.getOrDefault(false)
        val version = runCatching { Shizuku.getVersion() }.getOrDefault(0)
        val rationale = runCatching { Shizuku.shouldShowRequestPermissionRationale() }.getOrDefault(false)

        _state.update {
            it.copy(
                installed = installed || running,
                running = true,
                permission = permission,
                isRoot = root,
                version = version,
                shouldShowRationale = rationale,
            )
        }
    }

    /** Shows Shizuku's own permission dialog. Never called automatically. */
    fun requestPermission() {
        val info = _state.value
        if (!info.running) {
            refresh()
            return
        }
        runCatching { Shizuku.requestPermission(REQUEST_CODE) }
            .onFailure { Log.w(TAG, "Could not request Shizuku permission", it) }
    }

    fun isShizukuInstalled(): Boolean = runCatching {
        appContext.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
        true
    }.getOrDefault(false)

    /** Opens Shizuku, or its download page when it is not installed. */
    fun openShizuku(): Boolean {
        val launch = appContext.packageManager.getLaunchIntentForPackage(SHIZUKU_PACKAGE)
        if (launch != null) {
            launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            return runCatching {
                appContext.startActivity(launch)
                true
            }.getOrDefault(false)
        }
        val web = Intent(Intent.ACTION_VIEW, Uri.parse(DOWNLOAD_URL)).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching {
            appContext.startActivity(web)
            true
        }.getOrDefault(false)
    }

    fun openPlayStore(): Boolean {
        val market = Intent(
            Intent.ACTION_VIEW,
            Uri.parse("market://details?id=$SHIZUKU_PACKAGE"),
        ).apply { addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
        if (runCatching { appContext.startActivity(market) }.isSuccess) return true
        return runCatching {
            appContext.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(PLAY_STORE_URL))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            true
        }.getOrDefault(false)
    }

    /** Opens this app's page in system settings (for permissions and battery). */
    fun openAppSettings() {
        val intent = Intent(
            android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
            Uri.parse("package:${appContext.packageName}"),
        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ContextCompat.startActivity(appContext, intent, null)
    }

    fun close() {
        runCatching {
            Shizuku.removeBinderReceivedListener(binderReceived)
            Shizuku.removeBinderDeadListener(binderDead)
            Shizuku.removeRequestPermissionResultListener(permissionResult)
        }
    }

    companion object {
        const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
        const val DOWNLOAD_URL = "https://shizuku.rikka.app/download/"
        const val PLAY_STORE_URL =
            "https://play.google.com/store/apps/details?id=moe.shizuku.privileged.api"
        private const val REQUEST_CODE = 7411
        private const val TAG = "MutoShizuku"
    }
}
