# Hilt, Compose, AndroidX, Credential Manager and Google ID ship their own consumer rules.
# Everything below is deliberately conservative: a few KB of extra dex is cheaper than a crash on a device
# I could not test on.

# Optional classes referenced by libraries that are not on the classpath (found by R8 in the first release build).
-dontwarn com.google.crypto.tink.subtle.**
-dontwarn com.microsoft.device.display.**
-dontwarn org.bouncycastle.**

# MSAL (Microsoft sign-in) uses reflection and Gson-serialised models; Nimbus JOSE parses tokens.
-keep class com.microsoft.identity.** { *; }
-keep class com.nimbusds.** { *; }
-keepattributes Signature, *Annotation*, EnclosingMethod, InnerClasses
-keepclassmembers class * {
    @com.google.gson.annotations.SerializedName <fields>;
}

# Google sign-in / Identity (Play services) models are read by reflection from Parcelables and tokens.
-keep class com.google.android.libraries.identity.googleid.** { *; }

# Anything the app exposes to page JavaScript must keep its names (none today; guards future additions).
-keepclassmembers class * {
    @android.webkit.JavascriptInterface <methods>;
}

# Manifest-declared components are kept by AAPT rules; keep the Autofill/Accessibility/Notification services explicitly.
-keep class * extends android.service.autofill.AutofillService
-keep class * extends android.accessibilityservice.AccessibilityService
-keep class * extends android.service.notification.NotificationListenerService
-keep class * extends android.service.quicksettings.TileService

# Readable crash traces from release builds.
-keepattributes SourceFile, LineNumberTable
-renamesourcefileattribute SourceFile

# Shizuku user service: instantiated by class name inside the Shizuku process.
-keep class io.github.ghostedlol.ultilauncher.shell.system.SystemUiService { *; }
-keep class rikka.shizuku.** { *; }
# Shizuku user service: started by class name in a separate shell-uid process.
-keep class io.github.ghostedlol.ultilauncher.shell.shizuku.ShellService { <init>(...); *; }
-keep class io.github.ghostedlol.ultilauncher.shell.shizuku.IShellService** { *; }

# Google code scanner (QR pairing) and ML Kit loaded through Play services.
-keep class com.google.mlkit.** { *; }
-keep class com.google.android.gms.internal.mlkit_** { *; }
-dontwarn com.google.mlkit.**
