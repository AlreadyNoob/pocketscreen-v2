# Shrinking and optimizing is on (that is the point of a release build); renaming is not, so logs stay readable
# and nothing that is looked up by name can break.
-dontobfuscate

# Shizuku starts the service by its class name, and the service and the app talk through the generated AIDL classes.
-keep class io.github.alreadynoob.pocketscreen.VdService { *; }
-keep class io.github.alreadynoob.pocketscreen.IVdService { *; }
-keep class io.github.alreadynoob.pocketscreen.IVdService$** { *; }
-keep class rikka.shizuku.** { *; }
-keep class moe.shizuku.** { *; }

# Everything the app itself uses through reflection or from a manifest stays as written.
-keep class io.github.alreadynoob.pocketscreen.** extends android.app.Activity { *; }
-keep class io.github.alreadynoob.pocketscreen.** extends android.app.Service { *; }
-keep class io.github.alreadynoob.pocketscreen.** extends android.content.BroadcastReceiver { *; }
