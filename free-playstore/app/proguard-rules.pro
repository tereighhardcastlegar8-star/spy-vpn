-keep class com.spyvpn.android.model.** { *; }
-keep class libv2ray.** { *; }
-keep class go.** { *; }
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod
-dontwarn libv2ray.**
-dontwarn go.**
-keepclassmembers class * {
    @kotlinx.serialization.Serializable <fields>;
}
