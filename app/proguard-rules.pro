# Keep FileManager data classes
-keep class com.meatproxy.filemanager.data.model.** { *; }

# PDFBox Android rules
-dontwarn com.tom_roush.pdfbox.**
-dontwarn org.bouncycastle.**
-keep class com.tom_roush.pdfbox.** { *; }

# Media3 Transformer rules
-dontwarn androidx.media3.**

# Archive libraries (commons-compress, zip4j, junrar)
-dontwarn org.apache.commons.compress.**
-dontwarn org.tukaani.xz.**
-dontwarn com.github.junrar.**
-dontwarn net.lingala.zip4j.**
-dontwarn org.slf4j.**
-dontwarn java.lang.invoke.**
-dontwarn com.github.luben.zstd.**
-dontwarn org.brotli.dec.**

# Shizuku UserService & AIDL keep rules
-keep class com.meatproxy.filemanager.data.shizuku.** { *; }
-keep class rikka.shizuku.** { *; }
-dontwarn rikka.shizuku.**

# Network mount libraries (SMBJ, JSch, Commons-Net)
-dontwarn com.hierynomus.**
-dontwarn com.jcraft.jsch.**
-dontwarn org.apache.commons.net.**
-dontwarn javax.security.**
-dontwarn javax.naming.**
-dontwarn javax.el.**
-dontwarn net.engio.mbassy.**
-dontwarn org.ietf.jgss.**
-keep class com.jcraft.jsch.** { *; }
-keep class com.hierynomus.smbj.** { *; }


