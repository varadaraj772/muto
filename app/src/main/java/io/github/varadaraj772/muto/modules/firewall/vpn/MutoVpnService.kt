package io.github.varadaraj772.muto.modules.firewall.vpn

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.VpnService
import android.os.Build
import android.os.ParcelFileDescriptor
import android.util.Log
import androidx.core.app.NotificationCompat
import io.github.varadaraj772.muto.MainActivity
import io.github.varadaraj772.muto.core.ui.icons.MutoIcons
import java.io.FileInputStream
import java.io.IOException

/**
 * A local-only VpnService used as a per-app packet sink.
 *
 * Only packages in [EXTRA_PACKAGES] are routed into the tunnel (via
 * addAllowedApplication). Every other app keeps using the normal network.
 * Packets read from the tunnel are discarded; nothing is forwarded anywhere.
 */
class MutoVpnService : VpnService() {

    private val lock = Any()
    private var vpnInterface: ParcelFileDescriptor? = null
    private var reader: Thread? = null
    private var lastPackages: Set<String> = emptySet()
    private var revoked = false
    private var failed = false

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                shutdown(stopSelf = true)
                return START_NOT_STICKY
            }

            ACTION_START -> {
                val packages = intent.getStringArrayListExtra(EXTRA_PACKAGES)
                    ?.filter { it.isNotBlank() }
                    ?.toSet()
                    .orEmpty()
                if (packages.isEmpty()) {
                    shutdown(stopSelf = true)
                    return START_NOT_STICKY
                }
                rebuild(packages)
                return START_NOT_STICKY
            }
        }
        return START_NOT_STICKY
    }

    private fun rebuild(packages: Set<String>) {
        startForegroundNotification(packages.size)

        synchronized(lock) {
            closeTunnel()
            lastPackages = packages
            revoked = false
            failed = false
            LocalVpnRuntime.preparing()
        }

        val builder = Builder()
            .setSession("Muto")
            .setMtu(MTU)
            .addAddress(IPV4_ADDRESS, 32)
            .addRoute("0.0.0.0", 0)

        // IPv6 is not available on every network. Keep IPv4 routing working if it
        // cannot be added.
        runCatching {
            builder.addAddress(IPV6_ADDRESS, 128)
            builder.addRoute("::", 0)
        }

        // addAllowedApplication works on UIDs. Shared-UID apps must be added
        // once, but every package in that UID is still covered by the rule.
        val uidGroups = packages.groupBy { packageName ->
            runCatching { packageManager.getPackageUid(packageName, 0) }.getOrDefault(-1)
        }
        val addedPackages = mutableSetOf<String>()
        for ((uid, group) in uidGroups) {
            if (uid < 0 || group.isEmpty()) continue
            val representative = group.first()
            runCatching {
                builder.addAllowedApplication(representative)
                addedPackages += group
            }.onFailure {
                Log.w(TAG, "Skipping $representative for the VPN", it)
            }
        }
        if (addedPackages.isEmpty()) {
            failAndStop("No installed apps to block.")
            return
        }

        builder.setBlocking(true)

        val established = try {
            builder.establish()
        } catch (security: SecurityException) {
            failAndStop("VPN permission was denied or revoked.")
            return
        } catch (throwable: Throwable) {
            Log.w(TAG, "Could not establish the local VPN", throwable)
            failAndStop("Couldn't start the VPN. Another VPN may be active.")
            return
        }

        if (established == null) {
            failAndStop("Couldn't start the VPN. Another VPN may be active.")
            return
        }

        synchronized(lock) {
            vpnInterface = established
            startReader(established)
            LocalVpnRuntime.active(addedPackages)
        }
    }

    private fun startReader(descriptor: ParcelFileDescriptor) {
        reader?.interrupt()
        reader = Thread {
            val buffer = ByteArray(32 * 1024)
            try {
                FileInputStream(descriptor.fileDescriptor).use { input ->
                    while (!Thread.currentThread().isInterrupted) {
                        // Read and intentionally discard. No packet is forwarded.
                        if (input.read(buffer) < 0) break
                    }
                }
            } catch (_: IOException) {
                // The descriptor was closed during a rule update or shutdown.
            } catch (throwable: Throwable) {
                Log.w(TAG, "VPN reader stopped", throwable)
            }
        }.apply {
            name = "muto-vpn-reader"
            isDaemon = true
            start()
        }
    }

    private fun failAndStop(message: String) {
        failed = true
        LocalVpnRuntime.error(message)
        stopForeground(STOP_FOREGROUND_REMOVE)
        synchronized(lock) { closeTunnel() }
        stopSelf()
    }

    override fun onRevoke() {
        revoked = true
        LocalVpnRuntime.revoked()
        shutdown(stopSelf = true, keepRevokedState = true)
    }

    private fun shutdown(stopSelf: Boolean, keepRevokedState: Boolean = false) {
        synchronized(lock) {
            closeTunnel()
            if (!keepRevokedState && !failed) LocalVpnRuntime.stopped()
        }
        stopForeground(STOP_FOREGROUND_REMOVE)
        if (stopSelf) stopSelf()
    }

    private fun closeTunnel() {
        reader?.interrupt()
        reader = null
        runCatching { vpnInterface?.close() }
        vpnInterface = null
    }

    override fun onDestroy() {
        synchronized(lock) {
            closeTunnel()
        }
        if (!revoked && !failed) LocalVpnRuntime.stopped()
        super.onDestroy()
    }

    private fun createNotificationChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                "Muto firewall VPN",
                NotificationManager.IMPORTANCE_LOW,
            )
        )
    }

    private fun startForegroundNotification(blockedCount: Int) {
        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Muto firewall is on")
            .setContentText(
                if (blockedCount == 1) "1 app is offline." else "$blockedCount apps are offline."
            )
            .setSmallIcon(MutoIcons.Vpn)
            .setContentIntent(openApp)
            .setOngoing(true)
            .setSilent(true)
            .build()

        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE,
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        }.onFailure {
            Log.w(TAG, "Special-use foreground notification was rejected", it)
            runCatching { startForeground(NOTIFICATION_ID, notification) }
        }
    }

    companion object {
        const val ACTION_START = "io.github.varadaraj772.muto.vpn.START"
        const val ACTION_STOP = "io.github.varadaraj772.muto.vpn.STOP"
        const val EXTRA_PACKAGES = "io.github.varadaraj772.muto.vpn.PACKAGES"

        private const val TAG = "MutoVpn"
        private const val CHANNEL_ID = "muto_vpn"
        private const val NOTIFICATION_ID = 2
        private const val MTU = 1500
        private const val IPV4_ADDRESS = "10.111.222.1"
        private const val IPV6_ADDRESS = "fd00:1:fd00:1:fd00:1:fd00:1"
    }
}
