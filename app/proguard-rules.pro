# ---- Aggressive R8 hardening (release) ----
-allowaccessmodification
-repackageclasses ''
-renamesourcefileattribute ''
-obfuscationdictionary proguard-dictionary.txt
-classobfuscationdictionary proguard-dictionary.txt
-packageobfuscationdictionary proguard-dictionary.txt
# Drop source/line metadata so stack traces and decompiled output carry no file names.
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,Exceptions

# Strip verbose/debug/info logs from release binaries while retaining w/e/wtf for diagnostics.
-assumenosideeffects class android.util.Log {
    public static int v(...);
    public static int d(...);
    public static int i(...);
}
-assumenosideeffects class java.io.PrintStream {
    public void print(...);
    public void println(...);
}
-assumenosideeffects class java.lang.Throwable {
    public void printStackTrace(...);
}

# ---- Required keeps (reflection / serialization) ----
-keep class com.campus.network.CampusApplication { *; }
-keep class com.campus.network.MainActivity { *; }
-keep class com.campus.network.call.IncomingCallActivity { *; }
-keep class com.campus.network.call.IncomingCallService { *; }
-keep class com.campus.network.notifications.CampusNotificationActionReceiver { *; }
-keep class * extends android.content.BroadcastReceiver
-keep class * extends com.google.firebase.messaging.FirebaseMessagingService

# Room
-keep class * extends androidx.room.RoomDatabase
-keep @androidx.room.Entity class *
-dontwarn androidx.room.paging.**

# Kotlin coroutines / serialization (R8 full mode safe)
-keepclassmembernames class kotlinx.** { volatile <fields>; }
-dontwarn kotlinx.coroutines.debug.**
-keep @kotlinx.serialization.Serializable class ** { *; }
-keepclassmembers class * {
    @kotlinx.serialization.SerialName <fields>;
}
-keep,includedescriptorclasses class com.campus.network.**$$serializer { *; }
-keepclassmembers class com.campus.network.** {
    *** Companion;
}
-keepclasseswithmembers class com.campus.network.** {
    kotlinx.serialization.KSerializer serializer(...);
}
-keepclassmembers class * implements android.os.Parcelable {
    public static final ** CREATOR;
}

# Google Sign-In & Play Services
-keep class com.google.android.gms.auth.api.signin.** { *; }

# Stream Chat, Firebase, Play services ship consumer rules; silence optional deps.
-dontwarn io.getstream.**
-dontwarn com.google.android.gms.**
-dontwarn org.slf4j.**
-dontwarn javax.annotation.**

# JNI: native entry points must keep names.
-keepclasseswithmembernames class * { native <methods>; }

# Rive Android Runtime (preserve native JNI bindings & animation views)
-keep class app.rive.runtime.kotlin.** { *; }
-keepclassmembers class app.rive.runtime.kotlin.** { *; }
-keep class app.rive.runtime.kotlin.core.** { *; }
-keepclassmembers class app.rive.runtime.kotlin.core.** { *; }
-dontwarn app.rive.runtime.kotlin.**

# WebRTC & Stream Video SDK (protect camera capturers, audio device, Moshi & JNI callbacks in R8 full mode)
-keep class org.webrtc.** { *; }
-dontwarn org.webrtc.**
-keep class org.jni_zero.** { *; }
-keep class io.getstream.video.android.** { *; }
-keepclassmembers class io.getstream.video.android.** { *; }
-keep class io.getstream.android.video.** { *; }
-keepclassmembers class io.getstream.android.video.** { *; }
-keep class stream.video.sfu.** { *; }
-keep class com.squareup.moshi.** { *; }
-keepclassmembers class com.squareup.moshi.** { *; }
