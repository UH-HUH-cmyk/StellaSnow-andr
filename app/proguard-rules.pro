-keep class com.stellasnow.xposed.** { *; }
-keep class de.robv.android.xposed.** { *; }
-keepclassmembers class * {
    public <init>(...);
}
