package com.pocketguard_seeker

import android.app.Application
import coil3.ImageLoader
import coil3.PlatformContext
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.disk.directory
import coil3.memory.MemoryCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import com.pocketguard_seeker.data.AlertBus
import com.pocketguard_seeker.data.PocketGuardApi
import com.pocketguard_seeker.service.GuardNotifications

class PocketGuardApp : Application(), SingletonImageLoader.Factory {
    override fun onCreate() {
        super.onCreate()
        GuardNotifications.ensureChannels(this)
        AlertBus.hydrate(this)
    }

    override fun newImageLoader(context: PlatformContext): ImageLoader {
        // GeckoTerminal CDN rejects default okhttp/4.x User-Agent with HTTP 403;
        // send a standard Android browser UA so both CoinGecko and GeckoTerminal token icons load reliably.
        val imageHttpClient = PocketGuardApi.sharedHttpClient.newBuilder()
            .addInterceptor { chain ->
                val req = chain.request().newBuilder()
                    .header("User-Agent", IMAGE_USER_AGENT)
                    .header("Accept", "image/avif,image/webp,image/png,image/jpeg,image/*,*/*;q=0.8")
                    .build()
                chain.proceed(req)
            }
            .build()

        return ImageLoader.Builder(context)
            .memoryCache {
                MemoryCache.Builder()
                    .maxSizePercent(context, 0.20)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("coil_token_icons"))
                    .maxSizeBytes(32L * 1024L * 1024L)
                    .build()
            }
            .components {
                add(OkHttpNetworkFetcherFactory(callFactory = { imageHttpClient }))
            }
            .crossfade(180)
            .build()
    }

    companion object {
        const val IMAGE_USER_AGENT =
            "Mozilla/5.0 (Linux; Android 15; Seeker) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36"
    }
}
