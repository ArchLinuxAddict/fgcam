# Xposed entry point: loaded by name from assets/xposed_init.
-keep class com.fgcam.HookMain { *; }
-keep class com.fgcam.VideoToFrames { *; }

# The Xposed API is provided by the framework at runtime.
-dontwarn de.robv.android.xposed.**
-keep class de.robv.android.xposed.** { *; }

# ContentProvider declared in the manifest.
-keep class com.fgcam.FgcamProvider { *; }

# Keep line numbers for readable hook logs, but hide the source file name.
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile
