package app.aaru

import android.content.Context
import coil3.ImageLoader
import coil3.SingletonImageLoader
import coil3.disk.DiskCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import okhttp3.OkHttpClient
import okio.Path.Companion.toOkioPath

private const val DISK_BYTES = 512L * 1024 * 1024

/** Posters and covers, over the shared client, which gives the session to Aaru's own server alone. */
internal fun loadImagesWith(http: () -> OkHttpClient) = SingletonImageLoader.setSafe { context: Context ->
    ImageLoader
        .Builder(context)
        .components { add(OkHttpNetworkFetcherFactory(callFactory = http)) }
        .diskCache {
            DiskCache
                .Builder()
                .directory(context.cacheDir.resolve("posters").toOkioPath())
                .maxSizeBytes(DISK_BYTES)
                .build()
        }.crossfade(true)
        .build()
}
