package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import android.provider.OpenableColumns
import android.util.Xml
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import java.util.zip.ZipInputStream

data class ImportedPdfPage(
    val path: String,
    val aspectRatio: Float
)

data class ImportedPdfMeta(
    val targetPath: String,
    val aspectRatio: Float,
    val pdfPageIndex: Int,
    val rendered: Boolean
)

data class ProgressivePdfImport(
    val localPdfPath: String,
    val pageMetas: List<ImportedPdfMeta>
)

object DocumentImporter {

    private val pdfRenderLock = Any()

    /**
     * Resolves the original display name (without file extension) of a user-picked URI
     * via ContentResolver [OpenableColumns.DISPLAY_NAME], falling back to URI path segment.
     */
    fun resolveDisplayName(context: Context, uri: Uri): String? {
        val rawName = runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                val nameCol = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameCol >= 0 && cursor.moveToFirst()) cursor.getString(nameCol) else null
            }
        }.getOrNull()
            ?: uri.lastPathSegment?.substringAfterLast('/')?.substringAfterLast(':')

        val cleaned = rawName?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val dotIdx = cleaned.lastIndexOf('.')
        val stripped = if (dotIdx > 0 && cleaned.length - dotIdx - 1 in 1..6) {
            cleaned.substring(0, dotIdx).trim()
        } else {
            cleaned
        }
        return stripped.takeIf { it.isNotEmpty() }
    }

    /**
     * Copies a picked PDF to internal storage, reads ALL page dimensions (unlimited page count),
     * renders page 0 immediately for instant UI responsiveness, and returns deterministic target
     * paths so remaining pages can be rendered lazily/asynchronously without freezing the UI.
     */
    suspend fun importPdfProgressive(
        context: Context,
        uri: Uri
    ): Result<ProgressivePdfImport> = withContext(Dispatchers.IO) {
        runCatching {
            val pdfDir = File(context.filesDir, "imported_pdfs").apply { mkdirs() }
            val pagesDir = File(context.filesDir, "imported_pages").apply { mkdirs() }
            val batchId = UUID.randomUUID().toString().replace("-", "").take(10)
            val localPdfFile = File(pdfDir, "doc_$batchId.pdf")

            context.contentResolver.openInputStream(uri)?.use { input ->
                FileOutputStream(localPdfFile).use { output ->
                    input.copyTo(output)
                }
            } ?: throw IllegalStateException("Cannot open PDF file")

            val pfd = android.os.ParcelFileDescriptor.open(
                localPdfFile,
                android.os.ParcelFileDescriptor.MODE_READ_ONLY
            )
            val metas = mutableListOf<ImportedPdfMeta>()
            pfd.use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    val count = renderer.pageCount
                    if (count <= 0) throw IllegalStateException("PDF contained zero pages")
                    for (i in 0 until count) {
                        renderer.openPage(i).use { page ->
                            val rawW = page.width.coerceAtLeast(1)
                            val rawH = page.height.coerceAtLeast(1)
                            val ratio = (rawW.toFloat() / rawH.toFloat()).coerceIn(0.35f, 2.5f)
                            val outFile = File(pagesDir, "pdf_${batchId}_$i.png")
                            if (i == 0) {
                                renderPageToFileInternal(page, ratio, outFile)
                            }
                            metas.add(
                                ImportedPdfMeta(
                                    targetPath = outFile.absolutePath,
                                    aspectRatio = ratio,
                                    pdfPageIndex = i,
                                    rendered = (i == 0)
                                )
                            )
                        }
                    }
                }
            }
            ProgressivePdfImport(
                localPdfPath = localPdfFile.absolutePath,
                pageMetas = metas
            )
        }
    }

    /**
     * Renders a single page from an internal [pdfPath] into [targetPngPath] if not already cached.
     * Thread-safe via [pdfRenderLock].
     */
    suspend fun renderPdfPageToFile(
        pdfPath: String,
        pageIndex: Int,
        targetPngPath: String
    ): Boolean = withContext(Dispatchers.IO) {
        val targetFile = File(targetPngPath)
        if (targetFile.exists() && targetFile.length() > 0L) return@withContext true
        val pdfFile = File(pdfPath)
        if (!pdfFile.exists()) return@withContext false

        synchronized(pdfRenderLock) {
            if (targetFile.exists() && targetFile.length() > 0L) return@synchronized true
            runCatching {
                targetFile.parentFile?.mkdirs()
                android.os.ParcelFileDescriptor.open(
                    pdfFile,
                    android.os.ParcelFileDescriptor.MODE_READ_ONLY
                ).use { descriptor ->
                    PdfRenderer(descriptor).use { renderer ->
                        if (pageIndex !in 0 until renderer.pageCount) return@runCatching false
                        renderer.openPage(pageIndex).use { page ->
                            val rawW = page.width.coerceAtLeast(1)
                            val rawH = page.height.coerceAtLeast(1)
                            val ratio = (rawW.toFloat() / rawH.toFloat()).coerceIn(0.35f, 2.5f)
                            renderPageToFileInternal(page, ratio, targetFile)
                            true
                        }
                    }
                }
            }.getOrDefault(false)
        }
    }

    /**
     * Renders remaining uncached pages of [progressive] sequentially in the background.
     */
    suspend fun renderRemainingPdfPages(progressive: ProgressivePdfImport) = withContext(Dispatchers.IO) {
        val remaining = progressive.pageMetas.filter { !it.rendered && !File(it.targetPath).exists() }
        if (remaining.isEmpty()) return@withContext
        val pdfFile = File(progressive.localPdfPath)
        if (!pdfFile.exists()) return@withContext

        synchronized(pdfRenderLock) {
            runCatching {
                android.os.ParcelFileDescriptor.open(
                    pdfFile,
                    android.os.ParcelFileDescriptor.MODE_READ_ONLY
                ).use { descriptor ->
                    PdfRenderer(descriptor).use { renderer ->
                        remaining.forEach { meta ->
                            val outFile = File(meta.targetPath)
                            if (!outFile.exists() && meta.pdfPageIndex in 0 until renderer.pageCount) {
                                renderer.openPage(meta.pdfPageIndex).use { page ->
                                    renderPageToFileInternal(page, meta.aspectRatio, outFile)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun renderPageToFileInternal(page: PdfRenderer.Page, ratio: Float, outFile: File) {
        val rawW = page.width.coerceAtLeast(1)
        val targetW = (rawW * 2).coerceIn(800, 1800)
        val targetH = (targetW / ratio).toInt().coerceIn(450, 2600)
        val bitmap = Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
        bitmap.eraseColor(Color.WHITE)
        page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
        val tmpFile = File(outFile.parentFile, "${outFile.name}.tmp")
        FileOutputStream(tmpFile).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 92, out)
        }
        bitmap.recycle()
        if (!tmpFile.renameTo(outFile)) {
            tmpFile.copyTo(outFile, overwrite = true)
            tmpFile.delete()
        }
    }

    /**
     * Renders ALL pages (or up to [maxPages] if explicitly capped) of a PDF URI via Android PdfRenderer.
     */
    suspend fun importPdfPagesWithMeta(
        context: Context,
        uri: Uri,
        maxPages: Int = Int.MAX_VALUE
    ): Result<List<ImportedPdfPage>> = withContext(Dispatchers.IO) {
        runCatching {
            val outDir = File(context.filesDir, "imported_pages").apply { mkdirs() }
            val pfd = context.contentResolver.openFileDescriptor(uri, "r")
                ?: throw IllegalStateException("Cannot open PDF file")
            val pages = mutableListOf<ImportedPdfPage>()
            pfd.use { descriptor ->
                PdfRenderer(descriptor).use { renderer ->
                    val count = renderer.pageCount.coerceAtMost(maxPages)
                    for (i in 0 until count) {
                        renderer.openPage(i).use { page ->
                            val rawW = page.width.coerceAtLeast(1)
                            val rawH = page.height.coerceAtLeast(1)
                            val ratio = (rawW.toFloat() / rawH.toFloat()).coerceIn(0.35f, 2.5f)
                            val file = File(outDir, "pdf_${UUID.randomUUID().toString().take(8)}_$i.png")
                            renderPageToFileInternal(page, ratio, file)
                            pages.add(ImportedPdfPage(file.absolutePath, ratio))
                        }
                    }
                }
            }
            if (pages.isEmpty()) throw IllegalStateException("PDF contained zero pages")
            pages
        }
    }

    suspend fun importPdfPages(
        context: Context,
        uri: Uri,
        maxPages: Int = Int.MAX_VALUE
    ): Result<List<String>> = importPdfPagesWithMeta(context, uri, maxPages).map { list -> list.map { it.path } }

    /**
     * Extracts text paragraphs from .docx/.pptx/.epub archives or plain .txt files.
     * Legacy binary .doc files return a clear unsupported notice rather than corrupt bytes.
     */
    suspend fun importDocText(context: Context, uri: Uri, mimeType: String?): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val input = context.contentResolver.openInputStream(uri)
                    ?: throw IllegalStateException("Cannot open document")
                input.use { stream ->
                    val bytes = stream.readBytes()
                    val isZip = bytes.size >= 4 &&
                        bytes[0] == 0x50.toByte() &&
                        bytes[1] == 0x4B.toByte()
                    if (isZip || mimeType?.contains("wordprocessingml") == true ||
                        mimeType?.contains("presentationml") == true ||
                        mimeType?.contains("epub") == true
                    ) {
                        extractOfficeOrEpubText(bytes)
                    } else if (mimeType?.contains("msword") == true ||
                        (bytes.size >= 4 && bytes[0] == 0xD0.toByte() && bytes[1] == 0xCF.toByte())
                    ) {
                        throw UnsupportedOperationException(
                            "Legacy binary .doc/.ppt format is not natively parsed on-device. Please use .docx, .pptx, .epub, .pdf, or .txt."
                        )
                    } else {
                        val text = bytes.toString(Charsets.UTF_8).trim()
                        if (text.isEmpty()) throw IllegalStateException("Document is empty")
                        text
                    }
                }
            }
        }

    private fun extractOfficeOrEpubText(bytes: ByteArray): String {
        val result = StringBuilder()
        ZipInputStream(bytes.inputStream()).use { zis ->
            var entry = zis.nextEntry
            while (entry != null) {
                val name = entry.name.lowercase()
                val isReadableXml = name == "word/document.xml" ||
                    (name.startsWith("ppt/slides/slide") && name.endsWith(".xml")) ||
                    name.endsWith(".xhtml") ||
                    name.endsWith(".html")
                if (isReadableXml) {
                    val parser = Xml.newPullParser()
                    parser.setInput(zis, "UTF-8")
                    var eventType = parser.eventType
                    while (eventType != XmlPullParser.END_DOCUMENT) {
                        when (eventType) {
                            XmlPullParser.TEXT -> {
                                val t = parser.text
                                if (!t.isNullOrBlank()) result.append(t)
                            }
                            XmlPullParser.END_TAG -> {
                                if (parser.name == "p" || parser.name == "br") result.append('\n')
                            }
                        }
                        eventType = parser.next()
                    }
                    result.append('\n')
                }
                entry = zis.nextEntry
            }
        }
        val text = result.toString().trim()
        if (text.isEmpty()) throw IllegalStateException("No readable text found inside document archive")
        return text
    }

    suspend fun copyImageToInternalStorage(context: Context, uri: Uri): Result<String> =
        withContext(Dispatchers.IO) {
            runCatching {
                val outDir = File(context.filesDir, "imported_images").apply { mkdirs() }
                val file = File(outDir, "img_${UUID.randomUUID().toString().take(10)}.jpg")
                context.contentResolver.openInputStream(uri)?.use { input ->
                    FileOutputStream(file).use { output ->
                        input.copyTo(output)
                    }
                } ?: throw IllegalStateException("Unable to read selected image")
                file.absolutePath
            }
        }
}
