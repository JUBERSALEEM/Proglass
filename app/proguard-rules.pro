# ProGlass — R8 rules.
# The app is 100% Kotlin/Compose with no reflection-based serialization
# (JSON is built with org.json), so the keep surface stays intentionally tiny.

# Keep the Application and Activity entry points (referenced from the manifest).
-keep public class * extends android.app.Activity { *; }
-keep public class * extends android.app.Application { *; }

# kotlinx-coroutines ships its own consumer rules; this guards the
# coroutine builders used by the optimization runner.
-keep class kotlinx.coroutines.* { *; }
-dontwarn kotlinx.coroutines.**

# No native (.so) libraries are used by this app.
