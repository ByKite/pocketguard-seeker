# Keep Solana Mobile / Seeker Connect & MWA protocol classes
-keep class com.solana.mobilewalletadapter.** { *; }
-keep class com.solanamobile.seekerconnect.** { *; }
-keep class com.funkatronics.** { *; }

# Keep Glance AppWidget receiver, Service/WorkManager/Tile/Receiver classes, & Room WorkDatabase_Impl
-keep class com.pocketguard_seeker.widget.** { *; }
-keep class com.pocketguard_seeker.service.** { *; }
-keep class androidx.glance.** { *; }
-keep class * extends androidx.room.RoomDatabase { *; }
-keep class androidx.work.** { *; }
-keep class androidx.room.** { *; }

# Keep CameraX & ZXing classes
-keep class androidx.camera.** { *; }

# Keep OkHttp / ZXing / CameraX safe under R8
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**
