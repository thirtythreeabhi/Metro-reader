# Metro Reader ProGuard / R8 rules
-dontwarn org.apache.commons.compress.**
-dontwarn org.tukaani.xz.**
-dontwarn com.github.luben.zstd.**
-dontwarn org.brotli.dec.**

-keep class com.metroreader.data.** { *; }
-keepclassmembers class * extends androidx.room.RoomDatabase {
    public <methods>;
}
