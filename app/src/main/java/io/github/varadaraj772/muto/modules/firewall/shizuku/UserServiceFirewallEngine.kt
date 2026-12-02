package io.github.varadaraj772.muto.modules.firewall.shizuku

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.DeadObjectException
import android.os.IBinder
import android.os.RemoteException
import android.util.Log
import io.github.varadaraj772.muto.BuildConfig
import io.github.varadaraj772.muto.modules.firewall.domain.ChainState
import io.github.varadaraj772.muto.modules.firewall.domain.CommandOutput
import io.github.varadaraj772.muto.modules.firewall.domain.ConnectivityProtocol
import io.github.varadaraj772.muto.modules.firewall.domain.EngineConnection
import io.github.varadaraj772.muto.modules.firewall.domain.FailureKind
import io.github.varadaraj772.muto.modules.firewall.domain.FirewallCapability
import io.github.varadaraj772.muto.modules.firewall.domain.FirewallEngine
import io.github.varadaraj772.muto.modules.firewall.domain.OpResult
import io.github.varadaraj772.muto.modules.firewall.domain.PackageNameValidator
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import rikka.shizuku.Shizuku

/**
 * Binds Muto's Shizuku UserService and exposes only typed firewall operations.
 *
 * - No commands are ever built from untrusted strings.
 * - Every mutation is read back and verified before it is reported as successful.
 * - A dead binder is surfaced as a failure, never as success.
 */
class UserServiceFirewallEngine(
    context: Context,
    private val bindTimeoutMs: Long = 20_000,
) : FirewallEngine {

    private val appContext = context.applicationContext
    private val args = Shizuku.UserServiceArgs(
        ComponentName(appContext.packageName, FirewallUserService::class.java.name),
    )
        .daemon(false)
        .processNameSuffix("firewall")
        .debuggable(BuildConfig.DEBUG)
        .version(USER_SERVICE_VERSION)

    private val _connection = MutableStateFlow(EngineConnection.IDLE)
    override val connection: StateFlow<EngineConnection> = _connection.asStateFlow()

    private val bindMutex = Mutex()
    private var service: IFirewallService? = null
    private var pendingBind: CompletableDeferred<OpResult<Unit>>? = null

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, binder: IBinder?) {
            val bound = binder?.let { IFirewallService.Stub.asInterface(it) }
            service = bound
            _connection.value = if (bound != null) EngineConnection.READY else EngineConnection.DISCONNECTED
            val pending = pendingBind
            pendingBind = null
            pending?.complete(
                if (bound != null) OpResult.Success(Unit)
                else OpResult.Failure(FailureKind.SERVICE_UNAVAILABLE)
            )
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            service = null
            _connection.value = EngineConnection.DISCONNECTED
            val pending = pendingBind
            pendingBind = null
            pending?.complete(OpResult.Failure(FailureKind.SERVICE_UNAVAILABLE))
        }
    }

    override suspend fun connect(): OpResult<Unit> = bindMutex.withLock {
        if (service != null) {
            _connection.value = EngineConnection.READY
            return OpResult.Success(Unit)
        }
        if (!runCatching { Shizuku.pingBinder() }.getOrDefault(false)) {
            _connection.value = EngineConnection.DISCONNECTED
            return OpResult.Failure(FailureKind.SHIZUKU_NOT_RUNNING)
        }
        val granted = runCatching {
            Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
        }.getOrDefault(false)
        if (!granted) {
            _connection.value = EngineConnection.DISCONNECTED
            return OpResult.Failure(FailureKind.PERMISSION_DENIED)
        }

        val deferred = CompletableDeferred<OpResult<Unit>>()
        pendingBind = deferred
        _connection.value = EngineConnection.CONNECTING
        val bindFailure = withContext(Dispatchers.Main) {
            runCatching { Shizuku.bindUserService(args, serviceConnection) }.exceptionOrNull()
        }
        if (bindFailure != null) {
            pendingBind = null
            _connection.value = EngineConnection.DISCONNECTED
            Log.w(TAG, "Could not bind the firewall service", bindFailure)
            return OpResult.Failure(FailureKind.SERVICE_UNAVAILABLE, bindFailure.message)
        }

        val result = withTimeoutOrNull(bindTimeoutMs) { deferred.await() }
            ?: OpResult.Failure(FailureKind.TIMEOUT, "The privileged service did not start in time")
        if (result is OpResult.Failure) {
            _connection.value = EngineConnection.DISCONNECTED
            pendingBind = null
        }
        result
    }

    override suspend fun disconnect() {
        bindMutex.withLock {
            val wasBound = service != null || pendingBind != null
            service = null
            pendingBind?.complete(OpResult.Failure(FailureKind.SERVICE_UNAVAILABLE))
            pendingBind = null
            if (wasBound) {
                withContext(Dispatchers.Main) {
                    runCatching { Shizuku.unbindUserService(args, serviceConnection, true) }
                }
            }
            _connection.value = EngineConnection.IDLE
        }
    }

    override suspend fun probeCapability(): OpResult<FirewallCapability> {
        val chain = chainState()
        if (chain is OpResult.Failure) {
            return OpResult.Success(
                FirewallCapability(
                    supported = false,
                    chainCommandAvailable = chain.kind != FailureKind.UNSUPPORTED_DEVICE,
                    readbackCommandAvailable = false,
                    detail = capabilityDetail(chain),
                )
            )
        }
        val readback = isAllowed(appContext.packageName)
        return OpResult.Success(
            FirewallCapability(
                supported = readback is OpResult.Success,
                chainCommandAvailable = true,
                readbackCommandAvailable = readback is OpResult.Success,
                detail = when (readback) {
                    is OpResult.Success -> "Firewall commands are available on this device."
                    is OpResult.Failure -> capabilityDetail(readback)
                },
            )
        )
    }

    override suspend fun chainState(): OpResult<ChainState> = call { service ->
        val output = ResultBundle.fromBundle(service.getChainEnabled())
        if (!output.ok) {
            return@call output.failureResult()
        }
        val parsed = ConnectivityProtocol.parseChainState(output.stdout)
            ?: return@call OpResult.Failure(
                FailureKind.COMMAND_FAILED,
                output.summary.ifBlank { "Unexpected chain state output" },
            )
        OpResult.Success(parsed)
    }

    override suspend fun setChainEnabled(enabled: Boolean): OpResult<Unit> {
        val setResult = call { service ->
            val output = ResultBundle.fromBundle(service.setChainEnabled(enabled))
            if (!output.ok) output.failureResult() else OpResult.Success(Unit)
        }
        if (setResult is OpResult.Failure) return setResult

        val expected = if (enabled) ChainState.ENABLED else ChainState.DISABLED
        val current = chainState()
        if (current is OpResult.Failure) return current
        return if (current.valueOrNull() == expected) {
            OpResult.Success(Unit)
        } else {
            OpResult.Failure(FailureKind.VERIFICATION_FAILED, "The system kept the previous firewall state")
        }
    }

    override suspend fun isAllowed(packageName: String): OpResult<Boolean> {
        if (!PackageNameValidator.isValid(packageName)) {
            return OpResult.Failure(FailureKind.INVALID_PACKAGE)
        }
        return call { service ->
            val output = ResultBundle.fromBundle(service.isPackageAllowed(packageName))
            if (!output.ok) {
                return@call output.failureResult()
            }
            val allowed = ConnectivityProtocol.parsePackageAllowed(output.stdout, packageName)
                ?: return@call OpResult.Failure(
                    FailureKind.COMMAND_FAILED,
                    output.summary.ifBlank { "Unexpected package state output" },
                )
            OpResult.Success(allowed)
        }
    }

    override suspend fun setAllowed(packageName: String, allowed: Boolean): OpResult<Unit> {
        if (!PackageNameValidator.isValid(packageName)) {
            return OpResult.Failure(FailureKind.INVALID_PACKAGE)
        }
        val setResult = call { service ->
            val output = ResultBundle.fromBundle(service.setPackageAllowed(packageName, allowed))
            if (!output.ok) output.failureResult() else OpResult.Success(Unit)
        }
        if (setResult is OpResult.Failure) return setResult

        val readback = isAllowed(packageName)
        if (readback is OpResult.Failure) return readback
        return if (readback.valueOrNull() == allowed) {
            OpResult.Success(Unit)
        } else {
            OpResult.Failure(
                FailureKind.VERIFICATION_FAILED,
                "The system did not report the expected internet state",
            )
        }
    }

    private suspend fun <T> call(block: (IFirewallService) -> OpResult<T>): OpResult<T> {
        val connected = connect()
        if (connected is OpResult.Failure) return connected
        val bound = service ?: return OpResult.Failure(FailureKind.SERVICE_UNAVAILABLE)
        return withContext(Dispatchers.IO) {
            try {
                block(bound)
            } catch (dead: DeadObjectException) {
                markLost()
                OpResult.Failure(FailureKind.SERVICE_UNAVAILABLE, "The privileged service stopped")
            } catch (remote: RemoteException) {
                markLost()
                OpResult.Failure(FailureKind.SERVICE_UNAVAILABLE, remote.message)
            } catch (security: SecurityException) {
                OpResult.Failure(FailureKind.PERMISSION_DENIED, security.message)
            } catch (throwable: Throwable) {
                Log.w(TAG, "Firewall operation failed", throwable)
                OpResult.Failure(FailureKind.UNKNOWN, throwable.message)
            }
        }
    }

    private fun markLost() {
        service = null
        _connection.value = EngineConnection.DISCONNECTED
    }

    private fun CommandOutput.failureResult(): OpResult<Nothing> =
        OpResult.Failure(
            ConnectivityProtocol.classifyFailure(this),
            summary.ifBlank { null },
        )

    private fun capabilityDetail(failure: OpResult.Failure): String = when (failure.kind) {
        FailureKind.UNSUPPORTED_DEVICE ->
            "This Android build does not expose the firewall commands Muto needs."
        FailureKind.PERMISSION_DENIED ->
            "Shizuku is running, but it did not allow the firewall command."
        FailureKind.SHIZUKU_NOT_RUNNING ->
            "Shizuku is not running."
        FailureKind.TIMEOUT ->
            "The privileged service did not respond in time."
        else ->
            "Muto could not verify firewall changes on this device. ${failure.detail.orEmpty()}".trim()
    }

    companion object {
        private const val TAG = "MutoFirewall"
        private const val USER_SERVICE_VERSION = 1
    }
}
