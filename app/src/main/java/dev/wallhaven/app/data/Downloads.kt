package dev.wallhaven.app.data

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.Request
import java.io.File

/* ===================================================================
   下载管理：队列、进度、速度、本地文件清单
   =================================================================== */

@Serializable
data class DownloadEntry(
    val id: String,
    val fileName: String,
    val resolution: String = "",
    val thumb: String = "",
    val bytes: Long = 0,
    val at: Long = 0,
    val width: Int = 0,
    val height: Int = 0,
)

enum class DownloadStatus { QUEUED, RUNNING, DONE, FAILED, CANCELED }

data class DownloadTask(
    val id: String,
    val url: String,
    val fileName: String,
    val thumb: String = "",
    val resolution: String = "",
    val totalBytes: Long = 0,
    val downloadedBytes: Long = 0,
    val speedBps: Long = 0,
    val status: DownloadStatus = DownloadStatus.QUEUED,
    val error: String? = null,
    val width: Int = 0,
    val height: Int = 0,
    val startedAt: Long = 0,
) {
    val progress: Float
        get() = if (totalBytes > 0) (downloadedBytes.toFloat() / totalBytes).coerceIn(0f, 1f) else 0f

    val isActive: Boolean
        get() = status == DownloadStatus.QUEUED || status == DownloadStatus.RUNNING
}

object Downloads {

    private const val DIR = "wallhaven"
    private const val MANIFEST = "manifest.json"

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val _tasks = MutableStateFlow<Map<String, DownloadTask>>(emptyMap())
    val tasks: StateFlow<Map<String, DownloadTask>> = _tasks.asStateFlow()

    private val _library = MutableStateFlow<List<DownloadEntry>>(emptyList())
    val library: StateFlow<List<DownloadEntry>> = _library.asStateFlow()

    private fun dir(ctx: Context): File =
        File(ctx.getExternalFilesDir(null) ?: ctx.filesDir, DIR).apply { mkdirs() }

    private fun manifestFile(ctx: Context) = File(dir(ctx), MANIFEST)

    /* ------------------------- 清单读写 ------------------------- */

    suspend fun loadLibrary(ctx: Context) = withContext(Dispatchers.IO) {
        val f = manifestFile(ctx)
        val list = if (f.exists()) {
            runCatching {
                json.decodeFromString<List<DownloadEntry>>(f.readText())
            }.getOrNull() ?: emptyList()
        } else emptyList()

        // 过滤掉磁盘上已不存在的记录
        val valid = list.filter { File(dir(ctx), it.fileName).exists() }
        _library.value = valid.sortedByDescending { it.at }
        if (valid.size != list.size) saveLibrary(ctx, valid)
    }

    private suspend fun saveLibrary(ctx: Context, list: List<DownloadEntry>) =
        withContext(Dispatchers.IO) {
            runCatching {
                manifestFile(ctx).writeText(
                    json.encodeToString(
                        kotlinx.serialization.builtins.ListSerializer(DownloadEntry.serializer()),
                        list
                    )
                )
            }
        }

    /* --------------------------- 下载 --------------------------- */

    fun enqueue(
        ctx: Context,
        id: String,
        url: String,
        thumb: String,
        resolution: String,
        width: Int = 0,
        height: Int = 0,
) : Boolean {
        val existing = _tasks.value[id]
        if (existing != null && existing.isActive) return false
        if (_library.value.any { it.id == id }) return false

        val ext = url.substringAfterLast('.', "jpg").substringBefore('?').take(4)
        val fileName = "wallhaven-$id.$ext"

        _tasks.update {
            it + (id to DownloadTask(
                id = id,
                url = url,
                fileName = fileName,
                thumb = thumb,
                resolution = resolution,
                status = DownloadStatus.QUEUED,
                width = width,
                height = height,
            ))
        }
        return true
    }

    suspend fun run(ctx: Context, id: String) = withContext(Dispatchers.IO) {
        val task = _tasks.value[id] ?: return@withContext
        val target = File(dir(ctx), task.fileName)
        val tmp = File(dir(ctx), task.fileName + ".part")

        fun patch(block: (DownloadTask) -> DownloadTask) {
            _tasks.update { m -> m[id]?.let { m + (id to block(it)) } ?: m }
        }

        patch {
            it.copy(status = DownloadStatus.RUNNING, startedAt = System.currentTimeMillis())
        }

        try {
            val req = Request.Builder().url(task.url)
                .header("User-Agent", Http.UA)
                .header("Referer", "https://${Mirror.activeHost}/")
                .build()

            var written = 0L

            Http.images.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) error("HTTP ${resp.code}")
                val body = resp.body ?: error("空响应")
                // contentLength 为 -1 表示 chunked 编码（服务端没给长度），
                // 此时用任务里已有的 fileSize 兜底，否则进度条永远是 0
                val total = body.contentLength().let {
                    if (it > 0) it else task.totalBytes
                }
                patch { it.copy(totalBytes = if (total > 0) total else 0) }

                var lastTick = System.currentTimeMillis()
                var lastBytes = 0L

                tmp.outputStream().use { out ->
                    body.byteStream().use { input ->
                        // 16KB 缓冲：读得更细，进度跳动更平滑
                        val buf = ByteArray(16 * 1024)
                        while (true) {
                            val n = input.read(buf)
                            if (n <= 0) break
                            out.write(buf, 0, n)
                            written += n

                            val now = System.currentTimeMillis()
                            val elapsed = now - lastTick
                            // 200ms 上报一次；若已积压超过 1MB 也立刻上报，避免大文件长时间不动
                            if (elapsed >= 200 || written - lastBytes >= 1024 * 1024) {
                                val dt = (elapsed / 1000.0).coerceAtLeast(0.05)
                                val speed = ((written - lastBytes) / dt).toLong()
                                patch {
                                    it.copy(
                                        downloadedBytes = written,
                                        speedBps = speed,
                                        totalBytes = if (it.totalBytes > 0) it.totalBytes else 0,
                                    )
                                }
                                lastTick = now
                                lastBytes = written
                            }
                        }
                    }
                }
            }

            if (target.exists()) target.delete()
            tmp.renameTo(target)

            // 同时写入系统相册，方便在图库/相册里直接看到
            runCatching { publishToGallery(ctx, target) }


            // 已下载到本地，清掉这张图在 Coil 缓存里的副本：
            // 本地文件已是最清晰的来源，缓存那份不再需要，留着只会占空间。
            runCatching { ImageCacheProbe.evictFromCache(ctx, task.url) }
            patch {
                it.copy(
                    status = DownloadStatus.DONE,
                    downloadedBytes = written,
                    totalBytes = if (it.totalBytes > 0) it.totalBytes else written,
                    speedBps = 0,
                )
            }

            // 写入清单
            val entry = DownloadEntry(
                id = id,
                fileName = task.fileName,
                resolution = task.resolution,
                thumb = task.thumb,
                bytes = target.length(),
                width = task.width,
                height = task.height,
                at = System.currentTimeMillis(),
            )
            val list = _library.value.filterNot { it.id == id } + entry
            _library.value = list.sortedByDescending { it.at }
            saveLibrary(ctx, _library.value)

        } catch (e: Exception) {
            tmp.delete()
            patch {
                it.copy(
                    status = DownloadStatus.FAILED,
                    error = e.message ?: "下载失败",
                    speedBps = 0,
                )
            }
        }
    }

    /* --------------------------- 管理 --------------------------- */

    fun dismiss(id: String) {
        _tasks.update { m ->
            val t = m[id]
            if (t != null && !t.isActive) m - id else m
        }
    }

    fun clearFinished() {
        _tasks.update { m -> m.filterValues { it.isActive } }
    }

    suspend fun delete(ctx: Context, ids: Set<String>) = withContext(Dispatchers.IO) {
        val list = _library.value
        list.filter { it.id in ids }.forEach { e ->
            // 删 App 私有目录里的文件
            runCatching { File(dir(ctx), e.fileName).delete() }
            // 同时删相册里的副本 —— 下载时会 publishToGallery 复制一份，
            // 只删私有目录的话，用户在系统相册里仍能看到这张图。
            runCatching { deleteFromGallery(ctx, e.fileName) }
        }
        _library.value = list.filterNot { it.id in ids }
        saveLibrary(ctx, _library.value)
        _tasks.update { m -> m - ids }
    }

    /** 从系统相册删除指定文件名的图片（Pictures/Wallhaven） */
    private fun deleteFromGallery(ctx: Context, fileName: String) {
        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
            val resolver = ctx.contentResolver
            val collection = android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            val projection = arrayOf(android.provider.MediaStore.Images.Media._ID)
            val selection =
                android.provider.MediaStore.Images.Media.DISPLAY_NAME + " = ?"
            val args = arrayOf(fileName)
            resolver.query(collection, projection, selection, args, null)?.use { c ->
                val idCol = c.getColumnIndexOrThrow(
                    android.provider.MediaStore.Images.Media._ID,
                )
                val uris = mutableListOf<android.net.Uri>()
                while (c.moveToNext()) {
                    uris.add(
                        android.content.ContentUris.withAppendedId(
                            collection, c.getLong(idCol),
                        ),
                    )
                }
                uris.forEach { runCatching { resolver.delete(it, null, null) } }
            }
        } else {
            @Suppress("DEPRECATION")
            val f = File(
                android.os.Environment.getExternalStoragePublicDirectory(
                    android.os.Environment.DIRECTORY_PICTURES,
                ),
                "Wallhaven/$fileName",
            )
            if (f.exists()) {
                runCatching { f.delete() }
                runCatching {
                    // MediaScannerConnection 代替弃用广播
                    android.media.MediaScannerConnection.scanFile(
                        ctx, arrayOf(f.absolutePath), null, null,
                    )
                }
            }
        }
    }

    /** 只移除记录，保留磁盘上的文件 */
    suspend fun removeRecords(ctx: Context, ids: Set<String>) = withContext(Dispatchers.IO) {
        _library.value = _library.value.filterNot { it.id in ids }
        saveLibrary(ctx, _library.value)
        _tasks.update { m -> m - ids }
    }

    suspend fun clearAll(ctx: Context) = withContext(Dispatchers.IO) {
        dir(ctx).listFiles()?.forEach { runCatching { it.delete() } }
        _library.value = emptyList()
        _tasks.value = emptyMap()
        saveLibrary(ctx, emptyList())
    }

    fun localFile(ctx: Context, e: DownloadEntry): File = File(dir(ctx), e.fileName)

    /** 已下载文件的绝对路径（用于详情页优先读本地） */
    fun localPathOf(ctx: Context, id: String): String? =
        _library.value.firstOrNull { it.id == id }
            ?.let { File(dir(ctx), it.fileName) }
            ?.takeIf { it.exists() }
            ?.absolutePath
}

/** 人类可读的字节数 */
fun formatBytes(b: Long): String = when {
    b >= 1024L * 1024 * 1024 -> "%.2f GB".format(b / 1024.0 / 1024 / 1024)
    b >= 1024L * 1024 -> "%.1f MB".format(b / 1024.0 / 1024)
    b >= 1024 -> "%.0f KB".format(b / 1024.0)
    else -> "$b B"
}

/** 人类可读的速度 */
fun formatSpeed(bps: Long): String = when {
    bps <= 0 -> "—"
    bps >= 1024L * 1024 -> "%.1f MB/s".format(bps / 1024.0 / 1024)
    bps >= 1024 -> "%.0f KB/s".format(bps / 1024.0)
    else -> "$bps B/s"
}

/** 把已下载的文件复制一份到系统相册（Pictures/Wallhaven） */
private fun publishToGallery(ctx: Context, file: File) {
    val name = file.name
    val mime = when (file.extension.lowercase()) {
        "png" -> "image/png"
        "webp" -> "image/webp"
        "gif" -> "image/gif"
        else -> "image/jpeg"
    }
    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.Q) {
        val values = android.content.ContentValues().apply {
            put(android.provider.MediaStore.Images.Media.DISPLAY_NAME, name)
            put(android.provider.MediaStore.Images.Media.MIME_TYPE, mime)
            put(
                android.provider.MediaStore.Images.Media.RELATIVE_PATH,
                "${android.os.Environment.DIRECTORY_PICTURES}/Wallhaven"
            )
            put(android.provider.MediaStore.Images.Media.IS_PENDING, 1)
        }
        val resolver = ctx.contentResolver
        val uri = resolver.insert(
            android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values
        ) ?: return
        resolver.openOutputStream(uri)?.use { out ->
            file.inputStream().use { it.copyTo(out) }
        }
        values.clear()
        values.put(android.provider.MediaStore.Images.Media.IS_PENDING, 0)
        resolver.update(uri, values, null, null)
    } else {
        @Suppress("DEPRECATION")
        val dest = File(
            android.os.Environment.getExternalStoragePublicDirectory(
                android.os.Environment.DIRECTORY_PICTURES
            ),
            "Wallhaven"
        ).apply { mkdirs() }
        val f = File(dest, name)
        if (!f.exists()) file.copyTo(f, overwrite = true)
        // MediaScannerConnection 代替弃用广播
        android.media.MediaScannerConnection.scanFile(
            ctx, arrayOf(f.absolutePath), null, null,
        )
    }
}
