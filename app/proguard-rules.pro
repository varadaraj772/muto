# Keep the Shizuku UserService entry point: Shizuku instantiates it by class name
# from the APK, outside of the normal app process.
-keep class io.github.varadaraj772.muto.modules.firewall.shizuku.FirewallUserService { *; }

# AIDL Stubs and the Shizuku API are loaded through reflection in places.
-keep class io.github.varadaraj772.muto.modules.firewall.shizuku.IFirewallService { *; }
-keep class io.github.varadaraj772.muto.modules.firewall.shizuku.IFirewallService$Stub { *; }
-keep class dev.rikka.shizuku.** { *; }
-keep class moe.shizuku.** { *; }
-dontwarn dev.rikka.shizuku.**
