# Keep all of the app's own code as-is (safe; R8 still optimizes Compose and libraries)
-keep class com.baryal.invention.** { *; }
-keep interface com.baryal.invention.** { *; }

# Shizuku: user service is started by class name, and the process API is reached by reflection
-keep class rikka.shizuku.** { *; }
-keep class moe.shizuku.** { *; }
-dontwarn rikka.**
-dontwarn moe.shizuku.**

# Optional annotations referenced by libraries
-dontwarn javax.annotation.**
-dontwarn org.jetbrains.annotations.**
-dontwarn com.google.errorprone.annotations.**
-dontwarn org.checkerframework.**
