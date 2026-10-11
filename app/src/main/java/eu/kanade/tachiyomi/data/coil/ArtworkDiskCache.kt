package eu.kanade.tachiyomi.data.coil

import android.content.Context
import coil3.disk.DiskCache
import okio.Path.Companion.toOkioPath

internal fun artworkDiskCache(context: Context): DiskCache {
    // Keep using Coil's existing directory so previously downloaded covers can be reused.
    val directory = context.cacheDir.resolve("coil3_disk_cache")
    return DiskCache.Builder()
        .directory(directory.toOkioPath())
        .maxSizeBytes(artworkDiskCacheBudget(context.cacheDir.usableSpace))
        .build()
}

private const val MEBIBYTE = 1024L * 1024L
private const val GIBIBYTE = 1024L * MEBIBYTE
private const val FREE_SPACE_DIVISOR = 25

internal fun artworkDiskCacheBudget(usableBytes: Long): Long =
    (usableBytes / FREE_SPACE_DIVISOR).coerceIn(MEBIBYTE, 2 * GIBIBYTE)
