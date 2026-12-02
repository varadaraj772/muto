package io.github.varadaraj772.muto.modules.firewall.shizuku

import android.os.Bundle
import androidx.annotation.Keep
import io.github.varadaraj772.muto.modules.firewall.domain.ConnectivityProtocol
import io.github.varadaraj772.muto.modules.firewall.domain.PackageNameValidator

/**
 * Runs inside a Shizuku-spawned process with shell (uid 2000) or root identity.
 * It only knows how to toggle the OEM deny chain — nothing else is exposed.
 *
 * Shizuku creates this class by name, so it must keep a no-argument constructor
 * and stay in the APK (see proguard-rules.pro).
 */
@Keep
class FirewallUserService : IFirewallService.Stub() {

    override fun destroy() {
        // Shizuku's reserved destroy transaction: end the dedicated process.
        System.exit(0)
    }

    override fun getChainEnabled(): Bundle =
        execute(ConnectivityProtocol.getChainArgs())

    override fun setChainEnabled(enabled: Boolean): Bundle =
        execute(ConnectivityProtocol.setChainArgs(enabled))

    override fun isPackageAllowed(packageName: String): Bundle {
        if (!PackageNameValidator.isValid(packageName)) {
            return ResultBundle.failure("Invalid package name")
        }
        return execute(ConnectivityProtocol.getPackageArgs(packageName))
    }

    override fun setPackageAllowed(packageName: String, allowed: Boolean): Bundle {
        if (!PackageNameValidator.isValid(packageName)) {
            return ResultBundle.failure("Invalid package name")
        }
        return execute(ConnectivityProtocol.setPackageArgs(packageName, allowed))
    }

    private fun execute(args: List<String>): Bundle =
        ResultBundle.toBundle(ProcessRunner.run(args))
}
