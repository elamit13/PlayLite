# Keep Media3 & NextLib FFmpeg JNI classes intact for R8 minification
-keep class androidx.media3.** { *; }
-keep class io.github.anilbeesetti.nextlib.** { *; }
-dontwarn io.github.anilbeesetti.nextlib.**
-dontwarn androidx.media3.**
