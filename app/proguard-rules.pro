# Nexus (PDF Toolkit) R8 / ProGuard rules
# Keep rules are scoped strictly to libraries that use reflection, resource loading,
# or exception class-name checks (e.g., PdfBox-Android and its crypto providers).

# Preserve line numbers for readable crash stack traces without keeping original filenames
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# PdfBox-Android, FontBox, Harmony & crypto providers (encryption, fonts, PDF parsing/saving)
# MultiSearch also checks e.javaClass.simpleName.contains("Password") for InvalidPasswordException.
-keep class com.tom_roush.pdfbox.** { *; }
-keep class com.tom_roush.fontbox.** { *; }
-keep class com.tom_roush.harmony.** { *; }
-dontwarn com.tom_roush.pdfbox.**
-dontwarn com.tom_roush.fontbox.**
-dontwarn com.tom_roush.harmony.**

-keep class org.bouncycastle.** { *; }
-keep class org.spongycastle.** { *; }
-dontwarn org.bouncycastle.**
-dontwarn org.spongycastle.**

# Suppress benign warnings from optional desktop Java / AWT references in transitive jars
-dontwarn java.awt.**
-dontwarn javax.imageio.**
-dontwarn org.apache.commons.logging.**
