package dev.wallhaven.app.util

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.InputStream

/* ===================================================================
   原生能力：下载原图、设为壁纸、分享
   =================================================================== */

object WallpaperActions {

    /** 下载原图到相册（Android 10+ 走 MediaStore，低版本走公共目录） */
    suspend fun download(ctx: Context, url: String, id: String): Result<Uri> =
        withContext(Dispatchers.IO) {
            runCatching {
                val bytes = fetchBytes(url)
                val name = "wallhaven-$id.${extOf(url)}"
                saveToGallery(ctx, bytes, name)
            }
        }

    /** 设为桌面壁纸 */
    suspend fun setWallpaper(ctx: Context, url: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                val bytes = fetchBytes(url)
                val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                    ?: error("图片解码失败")
                val wm = android.app.WallpaperManager.getInstance(ctx)
                wm.setBitmap(bmp)
                bmp.recycle()
            }
        }

    /** 分享文件 */
    fun share(ctx: Context, file: File) {
        val uri = FileProvider.getUriForFile(
            ctx, "${ctx.packageName}.fileprovider", file
        )
        val i = Intent(Intent.ACTION_SEND).apply {
            type = "image/*"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(i, "分享壁纸"))
    }

    /** 分享链接（不下载） */
    fun shareLink(ctx: Context, text: String) {
        val i = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_TEXT, text)
        }
        ctx.startActivity(Intent.createChooser(i, "分享链接"))
    }

    /** 先下载到缓存再分享 */
    suspend fun downloadForShare(ctx: Context, url: String, id: String): File =
        withContext(Dispatchers.IO) {
            val dir = File(ctx.cacheDir, "downloads").apply { mkdirs() }
            val f = File(dir, "wallhaven-$id.${extOf(url)}")
            if (!f.exists()) {
                f.outputStream().use { out ->
                    fetchStream(url).use { input -> input.copyTo(out) }
                }
            }
            f
        }

    fun openUrl(ctx: Context, url: String) {
        runCatching {
            ctx.startActivity(
                Intent(Intent.ACTION_VIEW, Uri.parse(url))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        }
    }

    /* --------------------------- 内部 ---------------------------- */

    private fun fetchBytes(url: String): ByteArray =
        dev.wallhaven.app.data.Http.imageGet(url).use { resp ->
            if (!resp.isSuccessful) error("下载失败 HTTP ${resp.code}")
            resp.body?.bytes() ?: error("空响应")
        }

    private fun fetchStream(url: String): InputStream =
        dev.wallhaven.app.data.Http.imageGet(url).use { resp ->
            if (!resp.isSuccessful) error("下载失败 HTTP ${resp.code}")
            resp.body?.byteStream() ?: error("空响应")
        }

    private fun extOf(url: String): String {
        val m = Regex("\\.(jpe?g|png|webp|gif|bmp)(\\?|$)", RegexOption.IGNORE_CASE).find(url)
        return m?.groupValues?.get(1)?.lowercase() ?: "jpg"
    }

    private fun saveToGallery(ctx: Context, bytes: ByteArray, name: String): Uri {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val values = ContentValues().apply {
                put(MediaStore.Images.Media.DISPLAY_NAME, name)
                put(MediaStore.Images.Media.MIME_TYPE, "image/" + extOf(name))
                put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/Wallhaven")
                put(MediaStore.Images.Media.IS_PENDING, 1)
            }
            val resolver = ctx.contentResolver
            val uri = resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: error("无法创建相册条目")
            resolver.openOutputStream(uri)?.use { it.write(bytes) }
            values.clear()
            values.put(MediaStore.Images.Media.IS_PENDING, 0)
            resolver.update(uri, values, null, null)
            return uri
        } else {
            @Suppress("DEPRECATION")
            val dir = File(
                Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES),
                "Wallhaven"
            ).apply { mkdirs() }
            val f = File(dir, name)
            FileOutputStream(f).use { it.write(bytes) }
            // 通知相册
            android.media.MediaScannerConnection.scanFile(
                ctx, arrayOf(f.absolutePath), null, null,
            )
            return Uri.fromFile(f)
        }
    }
}

fun Context.toast(msg: String) {
    Toast.makeText(this, msg, Toast.LENGTH_SHORT).show()
}
