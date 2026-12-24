package com.meatproxy.filemanager

import android.app.Application
import android.graphics.drawable.BitmapDrawable
import android.net.Uri
import android.os.Build
import android.util.Size
import coil.ImageLoader
import coil.ImageLoaderFactory
import coil.decode.DataSource
import coil.decode.VideoFrameDecoder
import coil.disk.DiskCache
import coil.fetch.DrawableResult
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.memory.MemoryCache
import coil.request.Options
import com.meatproxy.filemanager.data.PreferencesRepository
import com.meatproxy.filemanager.data.StorageRepository
import com.meatproxy.filemanager.data.TrashRepository

/**
 * Uses Android 10+ ContentResolver.loadThumbnail() for instant hardware-cached
 * image and video thumbnails from MediaStore content:// URIs.
 */
private class MediaStoreThumbnailFetcher(
    private val uri: Uri,
    private val options: Options
) : Fetcher {
    override suspend fun fetch(): FetchResult? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
        val bitmap = runCatching {
            options.context.contentResolver.loadThumbnail(uri, Size(200, 200), null)
        }.getOrNull() ?: return null
        return DrawableResult(
            drawable = BitmapDrawable(options.context.resources, bitmap),
            isSampled = true,
            dataSource = DataSource.DISK
        )
    }

    class Factory : Fetcher.Factory<Uri> {
        override fun create(data: Uri, options: Options, imageLoader: ImageLoader): Fetcher? {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return null
            if (data.scheme == "content" && data.authority == "media") {
                return MediaStoreThumbnailFetcher(data, options)
            }
            return null
        }
    }
}

class FileManagerApp : Application(), ImageLoaderFactory {

    lateinit var storageRepository: StorageRepository
        private set
    lateinit var preferencesRepository: PreferencesRepository
        private set
    lateinit var trashRepository: TrashRepository
        private set

    override fun onCreate() {
        super.onCreate()
        storageRepository = StorageRepository(this)
        preferencesRepository = PreferencesRepository(this)
        trashRepository = TrashRepository(this)
    }

    override fun newImageLoader(): ImageLoader {
        return ImageLoader.Builder(this)
            .components {
                add(MediaStoreThumbnailFetcher.Factory())
                add(VideoFrameDecoder.Factory())
            }
            .allowRgb565(true)
            .allowHardware(true)
            .memoryCache {
                MemoryCache.Builder(this)
                    .maxSizePercent(0.25)
                    .build()
            }
            .diskCache {
                DiskCache.Builder()
                    .directory(cacheDir.resolve("coil_thumbs"))
                    .maxSizePercent(0.05)
                    .build()
            }
            .crossfade(150)
            .build()
    }
}
