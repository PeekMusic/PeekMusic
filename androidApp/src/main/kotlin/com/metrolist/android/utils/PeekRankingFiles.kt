package com.metrolist.android.utils

import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.core.content.FileProvider
import com.metrolist.shared.ui.ranking.PeekRankingFormat
import com.metrolist.shared.ui.ranking.PeekRankingImages
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** PeekMusic: puts ranking images into the gallery, next to saved artist photos. */
suspend fun savePeekRankingImages(
    context: Context,
    images: PeekRankingImages,
) {
    val files = writeImages(context, images)
    withContext(Dispatchers.IO) { files.forEach { ArtistPhotoSaver.publish(context, it, it.name, images.format.mimeType) } }
}

suspend fun sharePeekRankingImages(
    context: Context,
    images: PeekRankingImages,
    chooserTitle: String,
) {
    val uris =
        ArrayList(writeImages(context, images).map { FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", it) })
    val intent =
        Intent(if (uris.size == 1) Intent.ACTION_SEND else Intent.ACTION_SEND_MULTIPLE).apply {
            type = images.format.mimeType
            if (uris.size == 1) {
                putExtra(Intent.EXTRA_STREAM, uris.single())
            } else {
                putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
            }
            clipData =
                ClipData.newUri(context.contentResolver, chooserTitle, uris.first()).apply {
                    uris.drop(1).forEach { addItem(ClipData.Item(it)) }
                }
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    context.startActivity(Intent.createChooser(intent, chooserTitle).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
}

private suspend fun writeImages(
    context: Context,
    images: PeekRankingImages,
): List<File> {
    val directory = File(context.cacheDir, "images/ranking")
    withContext(Dispatchers.IO) {
        directory.mkdirs()
        // An app that got images earlier may still be reading them
        directory.listFiles()?.filter { it.lastModified() < System.currentTimeMillis() - KEEP_MILLIS }?.forEach { it.delete() }
    }
    val time = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(Date())
    val compression =
        when (images.format) {
            PeekRankingFormat.JPEG -> Bitmap.CompressFormat.JPEG
            PeekRankingFormat.PNG -> Bitmap.CompressFormat.PNG
        }
    return List(images.count) { index ->
        val image = images.image(index)
        val name =
            image.name
                .replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), "_")
                .trim()
                .take(60)
        withContext(Dispatchers.IO) {
            File(directory, "$name $time ${index + 1}.${images.format.extension}").also { file ->
                val bitmap = image.bitmap.asAndroidBitmap()
                file.outputStream().use { check(bitmap.compress(compression, JPEG_QUALITY, it)) }
                // Large ones would otherwise pile up until the next garbage collection
                bitmap.recycle()
            }
        }
    }
}

private const val JPEG_QUALITY = 95
private const val KEEP_MILLIS = 24 * 60 * 60 * 1000L
