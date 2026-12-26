# Names are kept: crash reports the user shares stay readable, and stored enum names stay stable.
-dontobfuscate
-keepattributes SourceFile,LineNumberTable,*Annotation*,Signature,InnerClasses,EnclosingMethod

# The app's own code: only unused library code is removed, never ours.
-keep class com.example.** { *; }

# On-device AI: native code calls back into these classes by name (JNI).
-keep class com.google.ai.edge.litertlm.** { *; }
-keep class kotlinx.coroutines.** { *; }
-keepclasseswithmembernames class * { native <methods>; }

-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn com.google.firebase.**
-dontwarn org.slf4j.**
-dontwarn javax.lang.model.**
-dontwarn com.google.auto.value.**
