package eu.kanade.tachiyomi.data.backup

enum class BackupFormat(val extension: String, val mimeType: String) {
    BEYOND_CODE("png", "image/png"),
    NYABK("nyabk", "application/octet-stream"),
}

object BackupFileFormat {
    private val extensions = setOf("nyabk", "tachibk", "png", "jpg", "jpeg", "webp")

    /** A picker hint only. The decoder always checks the bytes, including for opaque content URIs. */
    fun acceptsPath(path: String?): Boolean = path != null && path.substringAfterLast('.', "").lowercase() in extensions

    /** Do not turn unrelated pictures in a shared folder into backup entries. */
    internal fun isExport(name: String): Boolean =
        name.endsWith(".nyabk", ignoreCase = true) ||
            name.endsWith(".tachibk", ignoreCase = true) ||
            (
                name.endsWith(".png", ignoreCase = true) &&
                    (
                        name.startsWith("Nyanime_", ignoreCase = true) ||
                            name.startsWith("Beyond-", ignoreCase = true) ||
                            name.startsWith("${eu.kanade.tachiyomi.BuildConfig.APPLICATION_ID}_")
                        )
                )
}
