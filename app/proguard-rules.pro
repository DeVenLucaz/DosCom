-keep class com.devenlucaz.doscom.brain.** { *; }
-keep class com.devenlucaz.doscom.animation.** { *; }
-keep class com.devenlucaz.doscom.systems.** { *; }
-keep class com.devenlucaz.doscom.personality.** { *; }
-keep class com.devenlucaz.doscom.events.** { *; }
-keep class com.devenlucaz.doscom.mode.** { *; }
-keep class com.devenlucaz.doscom.ai.** { *; }
-keep class com.devenlucaz.doscom.audio.** { *; }
-keep class com.devenlucaz.doscom.vernux.** { *; }
-keep class com.devenlucaz.doscom.data.** { *; }
-dontwarn com.google.mlkit.**

-keepclassmembers class * {
    ** copy(...);
}

-keepclassmembers class * {
    <fields>;
    <init>(...);
    <methods>;
}
