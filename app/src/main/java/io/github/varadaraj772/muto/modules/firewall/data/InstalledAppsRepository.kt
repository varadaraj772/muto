package io.github.varadaraj772.muto.modules.firewall.data

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import android.util.LruCache
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import io.github.varadaraj772.muto.modules.firewall.domain.FirewallApp
import io.github.varadaraj772.muto.modules.firewall.domain.InstalledAppsSource
import java.text.Collator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

/**
 * Discovers installed apps once per process and caches labels/metadata plus a
 * bounded icon cache. Package add/remove broadcasts invalidate the cache.
 */
class InstalledAppsRepository(context: Context) : InstalledAppsSource {

    private val appContext = context.applicationContext
    private val packageManager = appContext.packageManager
    private val cacheMutex = Mutex()

    @Volatile
    private var cachedApps: List<FirewallApp>? = null

    private val _changes = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    val changes: Flow<Unit> = _changes.asSharedFlow()

    private val iconCache = object : LruCache<String, ImageBitmap>(iconCacheSizeBytes()) {
        override fun sizeOf(key: String, value: ImageBitmap): Int = value.width * value.height * 4
    }

    private val packageReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            cachedApps = null
            _changes.tryEmit(Unit)
        }
    }

    init {
        runCatching {
            ContextCompat.registerReceiver(
                appContext,
                packageReceiver,
                IntentFilter().apply {
                    addAction(Intent.ACTION_PACKAGE_ADDED)
                    addAction(Intent.ACTION_PACKAGE_REMOVED)
                    addAction(Intent.ACTION_PACKAGE_CHANGED)
                    addAction(Intent.ACTION_PACKAGE_REPLACED)
                    addDataScheme("package")
                },
                ContextCompat.RECEIVER_NOT_EXPORTED,
            )
        }.onFailure { Log.w(TAG, "Could not watch package changes", it) }
    }

    override suspend fun load(force: Boolean): List<FirewallApp> {
        cachedApps?.let { if (!force) return it }
        return cacheMutex.withLock {
            cachedApps?.let { if (!force) return@withLock it }
            withContext(Dispatchers.IO) { queryApps() }
                .also { cachedApps = it }
        }
    }

    override suspend fun find(packageName: String): FirewallApp? =
        load().firstOrNull { it.packageName == packageName }

    suspend fun icon(packageName: String): ImageBitmap? {
        iconCache.get(packageName)?.let { return it }
        return withContext(Dispatchers.IO) {
            iconCache.get(packageName) ?: runCatching {
                val density = appContext.resources.displayMetrics.density
                val size = (ICON_DP * density).toInt().coerceAtLeast(48)
                val drawable = packageManager.getApplicationIcon(packageName)
                drawable.toBitmap(size, size).asImageBitmap().also {
                    iconCache.put(packageName, it)
                }
            }.getOrNull()
        }
    }

    private fun queryApps(): List<FirewallApp> {
        val infos: List<ApplicationInfo> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            packageManager.getInstalledApplications(PackageManager.ApplicationInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            packageManager.getInstalledApplications(0)
        }

        val byAppId = infos.groupBy { it.uid % PER_USER_RANGE }
            .mapValues { (_, value) -> value.map { it.packageName } }

        val collator = Collator.getInstance().apply { strength = Collator.PRIMARY }

        return infos.asSequence()
            .filter { it.packageName != appContext.packageName }
            .filter { it.enabled }
            .mapNotNull { info ->
                val label = runCatching { packageManager.getApplicationLabel(info).toString() }
                    .getOrDefault("")
                    .ifBlank { info.packageName }
                val appId = info.uid % PER_USER_RANGE
                FirewallApp(
                    packageName = info.packageName,
                    label = label,
                    isSystem = (info.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) != 0,
                    appId = appId,
                    sharedUidPackages = byAppId[appId].orEmpty(),
                )
            }
            .sortedWith { a, b -> collator.compare(a.label, b.label) }
            .toList()
    }

    private companion object {
        const val TAG = "MutoApps"
        const val ICON_DP = 48
        const val PER_USER_RANGE = 100_000

        fun iconCacheSizeBytes(): Int {
            val eighth = (Runtime.getRuntime().maxMemory() / 8).toInt()
            return eighth.coerceIn(2 * 1024 * 1024, 12 * 1024 * 1024)
        }
    }
}
