# Muto

Muto is an open-source Android utility hub built with Kotlin and Jetpack Compose. It brings
device-level tools together in one app with a Google Material 3 Expressive interface: adaptive
navigation, light and dark themes, dynamic color, and real system functionality instead of
placeholder switches.

## Modules

| Module | Status | What it does |
|:--|:--|:--|
| **App Firewall** | Available | Blocks internet access per app through Shizuku. No root, no VPN. |
| **Sound** | Available | Switches the ringer between silent, vibrate and ring based on placement and screen state. |
| **Automation** | Planned | Device actions and routines. |
| **Privacy** | Planned | Practical privacy controls. |
| **Device** | Planned | Hardware, battery and network diagnostics. |
| **Utilities** | Planned | Small everyday tools. |

Upcoming modules are labelled as such in the app and are intentionally not interactive.

## App Firewall

The firewall uses Android's shared OEM deny firewall chain through
[Shizuku](https://shizuku.rikka.app/). All privileged work runs in a Shizuku **UserService**;
the normal app process never executes shell commands.

- Per-app internet blocking with clear **desired** and **applied** state.
- Every mutation is read back and verified before it is reported as successful.
- Commands are executed with an explicit argument list, never a concatenated shell string.
- Package names are validated in both the app and the service.
- Rules are stored in DataStore and reconciled with the system after a reboot or a Shizuku
  restart.
- Command availability is probed at runtime. Muto reports unsupported builds honestly instead of
  pretending a rule was applied.

### Requirements

- Android 8.0+ (minSdk 26) for Muto itself.
- A build that exposes the `cmd connectivity set-chain3-enabled` and
  `set-package-networking-enabled` commands. AOSP added these shell commands in Android 14 QPR2;
  availability still varies by OEM. Muto checks at runtime and disables the feature when they are
  missing.
- [Shizuku](https://shizuku.rikka.app/download/) running with ADB (wireless debugging) or root.

### Manual Shizuku setup

1. Open **Tools → App Firewall → Set up Shizuku**.
2. Follow the wizard: install Shizuku from the Play Store, enable Developer options, turn on
   Wireless debugging, pair, start Shizuku, and allow Muto.
3. Let Muto check device support, then turn the firewall on.

The wizard skips steps that are already complete and resumes at the first unfinished step. After a
reboot, open setup again to reconnect; pairing is not repeated if Shizuku has connected before.

Shizuku must be started again after a reboot on non-rooted devices. Muto re-applies saved rules as
soon as Shizuku is available again.

### Safety

- The OEM deny chain is shared system functionality. Muto only changes packages it manages and
  records whether it was the one that enabled the chain. If another tool enabled it first, Muto
  leaves it enabled when the firewall is turned off.
- Protected system apps (app ID below 10000) cannot receive per-app firewall rules. Muto disables
  their controls and explains why.
- Apps that share a UID are affected together.
- Deny bits for an app uninstalled while the firewall is on may remain attached to the old UID
  until the next reboot; Muto removes the saved rule and reports the limitation.
- Turning the firewall off requires Shizuku. Muto refuses to claim access was restored while it
  cannot reach the service.

### Known limitations

- Developer Options and Wireless Debugging detection may vary across Android versions and
  manufacturers. Muto provides manual confirmation when reliable detection isn't available.
- Android does not provide a universal public intent to open the Wireless Debugging screen. Muto
  opens Developer Options and provides a short guide.
- Android 10 and older do not support Wireless Debugging. Muto provides an alternative
  computer-based Shizuku activation guide.
- Shizuku's running and permission states can be queried through its official API, but these do
  not guarantee that pairing is still valid or that the service will remain connected.
- Shizuku may disconnect after reboot, Wi-Fi changes or manufacturer-specific background
  restrictions. Users may need to restart it.
- Firewall functionality depends on the Android connectivity implementation exposing the required
  commands and permissions. Availability varies by Android version, OEM and system build.
- There is no guaranteed universal fallback for devices without the required firewall
  functionality. Unsupported devices receive a clear explanation instead.
- Firewall rules may be cleared on reboot and must be reapplied after Shizuku reconnects.

## Sound

Muto's original context-aware ringer automation is preserved. Accelerometer, proximity and screen
state feed a debounced scenario matrix; each of the six scenarios can independently be set to
silent, vibrate or ring. The one-hour pause preference now actually pauses ringer changes, and all
existing preferences, the foreground service, boot receiver and notification behaviour are kept.

## Design

- Material 3 Expressive via `MaterialExpressiveTheme` and expressive motion springs.
- `ShortNavigationBar` on compact windows, `WideNavigationRail` on larger screens.
- Brand palette with dynamic color on Android 12+.
- Edge-to-edge layout with correct system-bar contrast.
- All interface icons are genuine **Material Symbols Rounded** assets registered centrally in
  `core/ui/icons/MutoIcons.kt`. Regenerate or add assets with
  `python3 scripts/fetch_icons.py`; never hand-draw icon paths.

## Build

Requirements: JDK 17+, Android SDK with platform 37.1 (compileSdk), Android SDK 36 target.

```bash
./gradlew assembleDebug
./gradlew testDebugUnitTest
./gradlew lintDebug
```

Key versions are pinned in `gradle/libs.versions.toml`: AGP 9.2.1, Kotlin 2.2.10 (built-in Kotlin),
Compose BOM 2026.09.00, Material 3 1.5.0, Shizuku API 13.1.5.

### Run from VS Code

The repository includes `.vscode/launch.json` and `.vscode/tasks.json` for the
[Android for VS Code](https://marketplace.visualstudio.com/items?itemName=adelphes.android-dev-ext)
extension. Install it, connect a device with USB debugging enabled, then choose **Muto (debug)**
from Run and Debug. The pre-launch task builds `assembleDebug` and force-stops the app; the
extension then installs and launches `.MainActivity`.

The `build debug APK`, `install debug APK`, `test debug unit tests`, `lint debug`,
`launch Muto (adb)` and `show Muto logs` tasks are available from **Terminal → Run Task**.
`launch Muto (adb)` is a debugger-free fallback that installs and starts the app.

## Permissions

| Permission | Why |
|:--|:--|
| `ACCESS_NOTIFICATION_POLICY` | Required to change the system ringer mode. |
| `MODIFY_AUDIO_SETTINGS` | Ringer/notification audio control. |
| `FOREGROUND_SERVICE`, `FOREGROUND_SERVICE_SPECIAL_USE` | Keeps sound automation alive on Android 14+. |
| `POST_NOTIFICATIONS` | Ongoing status notification for the foreground service. |
| `RECEIVE_BOOT_COMPLETED` | Restarts sound automation after a reboot. |
| `REQUEST_IGNORE_BATTERY_OPTIMIZATIONS` | Lets the user exempt Muto from aggressive battery limits. |
| `QUERY_ALL_PACKAGES` | Core firewall functionality: every installed app must be listable. |

Muto does **not** request the `INTERNET` permission. Firewall commands are executed by Shizuku,
not by Muto itself.

`QUERY_ALL_PACKAGES` is a sensitive permission if Muto is ever distributed through Google Play.
Muto uses it solely to enumerate installed applications for the per-app firewall and does not
collect or transmit the list.

## Project structure

```text
app/src/main/java/io/github/varadaraj772/muto/
├── MainActivity.kt / MutoApp.kt
├── core/            # app container, navigation, theme, icons, settings
├── home/            # home dashboard
├── tools/           # module catalogue
├── settings/        # app and system settings
└── modules/
    ├── firewall/    # data, domain, Shizuku UserService client, Compose UI
    └── sound/       # context detection, service, preferences, Compose UI
app/src/main/aidl/  # the narrow privileged surface exposed to the UserService
scripts/            # Material Symbols downloader
```

## License

Apache License 2.0. See [LICENSE](LICENSE).

Icons are Material Symbols Rounded, licensed under Apache 2.0 by Google.
