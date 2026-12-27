package com.metrolist.desktop.utils

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.Clipboard
import androidx.compose.ui.platform.LocalClipboard
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.peek_ranking_saved_files
import com.metrolist.shared.generated.resources.save
import com.metrolist.shared.generated.resources.share
import com.metrolist.shared.ui.ranking.PeekRankingExport
import com.metrolist.shared.ui.ranking.PeekRankingFormat
import com.metrolist.shared.ui.ranking.PeekRankingImage
import com.metrolist.shared.ui.ranking.PeekRankingImages
import com.metrolist.shared.utils.OsUtil
import dev.nucleusframework.share.ShareSheet
import io.github.vinceglb.filekit.dialogs.FileKitDialogException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.getString
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.Transferable
import java.awt.datatransfer.UnsupportedFlavorException
import java.io.File
import java.io.InputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import javax.imageio.ImageIO

/** PeekMusic: saves ranking images as files and, as Linux has no share menu, copies them there instead of sharing them. */
@Composable
fun rememberPeekRankingExport(): PeekRankingExport {
    val clipboard = LocalClipboard.current
    return remember(clipboard) {
        PeekRankingExport(
            save = ::savePeekRankingImages,
            share = if (OsUtil.isLinux) null else ::sharePeekRankingImages,
            copy = if (OsUtil.isLinux) ({ copyPeekRankingImage(clipboard, it) }) else null,
            savedMessage = Res.plurals.peek_ranking_saved_files,
        )
    }
}

private suspend fun savePeekRankingImages(images: PeekRankingImages): Boolean {
    val title = getString(Res.string.save)
    if (images.count == 1) {
        val image = images.image(0)
        val file = chosen { saveDesktopFile(title, image.fileName, images.format.extension) } ?: return false
        write(image, images.format, file)
    } else {
        val directory = chosen { pickDesktopDirectory(title) } ?: return false
        writeAll(images, directory)
    }
    return true
}

/**
 * Some Linux file dialogs report closing them with Escape as "ended in another way" instead of cancelled. FileKit
 * throws for that, with a cause that is internal to it and so only known by its name.
 */
private suspend fun chosen(dialog: suspend () -> File?): File? =
    try {
        dialog()
    } catch (error: FileKitDialogException) {
        val closed = generateSequence<Throwable>(error) { it.cause }.any { it.javaClass.simpleName == "XdgPortalResponseException" }
        if (closed) null else throw error
    }

private suspend fun sharePeekRankingImages(images: PeekRankingImages) {
    val directory = withContext(Dispatchers.IO) { Files.createTempDirectory("peekmusic-ranking").toFile() }
    // The app that gets the images may read them long after the share menu closed
    directory.deleteOnExit()
    val files = writeAll(images, directory).onEach { it.deleteOnExit() }
    val title = getString(Res.string.share)
    ShareSheet.share {
        this.title = title
        files.forEach { file(it.absolutePath, images.format.mimeType) }
    }
}

@OptIn(ExperimentalComposeUiApi::class)
private suspend fun copyPeekRankingImage(
    clipboard: Clipboard,
    image: PeekRankingImage,
) {
    val png = withContext(Dispatchers.Default) { image.bitmap.encode(PeekRankingFormat.PNG) }
    clipboard.setClipEntry(ClipEntry(CopiedImage(png)))
}

private suspend fun writeAll(
    images: PeekRankingImages,
    directory: File,
): List<File> {
    // Keeps images saved earlier into the same folder
    val time = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss").format(LocalDateTime.now())
    return List(images.count) { index ->
        val image = images.image(index)
        File(directory, "${image.fileName} $time ${index + 1}.${images.format.extension}").also { write(image, images.format, it) }
    }
}

private suspend fun write(
    image: PeekRankingImage,
    format: PeekRankingFormat,
    file: File,
) = withContext(Dispatchers.IO) {
    // Files.createTempFile would leave the saved image readable for this user only
    val temporary = File.createTempFile(".ranking-", ".${format.extension}", file.absoluteFile.parentFile).toPath()
    try {
        Files.write(temporary, image.bitmap.encode(format))
        Files.move(temporary, file.toPath(), StandardCopyOption.REPLACE_EXISTING)
    } finally {
        Files.deleteIfExists(temporary)
    }
}

private fun ImageBitmap.encode(format: PeekRankingFormat): ByteArray {
    val encoded =
        when (format) {
            PeekRankingFormat.JPEG -> EncodedImageFormat.JPEG
            PeekRankingFormat.PNG -> EncodedImageFormat.PNG
        }
    return Image.makeFromBitmap(asSkiaBitmap()).use { image ->
        checkNotNull(image.encodeToData(encoded, JPEG_QUALITY)).use { it.bytes }
    }
}

/** Offers the finished PNG, which the Wayland clipboard passes on as it is, and the decoded image X11 asks for. */
private class CopiedImage(
    private val png: ByteArray,
) : Transferable {
    override fun getTransferDataFlavors(): Array<DataFlavor> = arrayOf(PngFlavor, DataFlavor.imageFlavor)

    override fun isDataFlavorSupported(flavor: DataFlavor): Boolean = flavor in transferDataFlavors

    override fun getTransferData(flavor: DataFlavor): Any =
        when (flavor) {
            PngFlavor -> png.inputStream()
            DataFlavor.imageFlavor -> ImageIO.read(png.inputStream())
            else -> throw UnsupportedFlavorException(flavor)
        }

    private companion object {
        val PngFlavor = DataFlavor("image/png;class=${InputStream::class.java.name}")
    }
}

private const val JPEG_QUALITY = 95
