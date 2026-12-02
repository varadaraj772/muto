package io.github.varadaraj772.muto.modules.firewall.shizuku;

import android.os.Bundle;

/**
 * The narrow privileged surface exposed to the Muto app process by the
 * Shizuku UserService. Every method runs as the shell/root identity chosen
 * when the user started Shizuku.
 */
interface IFirewallService {

    /** Reserved destroy transaction understood by the Shizuku server. */
    void destroy() = 16777114;

    /** Returns the state of the OEM deny chain ("chain:enabled" / "chain:disabled"). */
    Bundle getChainEnabled() = 1;

    /** Enables or disables the OEM deny chain. */
    Bundle setChainEnabled(boolean enabled) = 2;

    /** Reads whether a package currently has internet access. */
    Bundle isPackageAllowed(String packageName) = 3;

    /** Allows or blocks internet access for a package. */
    Bundle setPackageAllowed(String packageName, boolean allowed) = 4;
}
