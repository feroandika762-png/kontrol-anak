# Pertahankan kelas Google & Firebase agar tidak error saat diacak R8
-keep class com.google.firebase.** { *; }
-keep class com.google.android.gms.** { *; }
-keep class com.google.auth.** { *; }
-keep class com.google.api.** { *; }
-keep class org.json.** { *; }

# Pertahankan Service & Receiver utama agar anti-delay dan kunci layar tetap berjalan
-keep class com.keluarga.kuncianak.LockService { *; }
-keep class com.keluarga.kuncianak.MyFirebaseService { *; }
-keep class com.keluarga.kuncianak.AdminReceiver { *; }
-keep class com.keluarga.kuncianak.MainActivity { *; }

# Hilangkan peringatan yang tidak perlu dari library HTTP / Google Auth
-dontwarn com.google.auth.**
-dontwarn com.google.api.**
-dontwarn com.google.errorprone.**
-dontwarn javax.annotation.**
-dontwarn org.codehaus.mojo.animal_sniffer.**
