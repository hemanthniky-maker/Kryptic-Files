package com.example.explorer.utilities

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream

class PdfUtilitiesRepository(private val context: Context) {

    val outDir: File
        get() = File(context.cacheDir, "explorer_pdf_tools").apply { mkdirs() }

    suspend fun imagesToPdf(imageUris: List<Uri>, outputName: String = "images.pdf"): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(imageUris.isNotEmpty()) { "Select at least one image." }
                val pdf = PdfDocument()
                try {
                    imageUris.forEachIndexed { idx, uri ->
                        val bmp = decodeForPdf(uri) ?: return@forEachIndexed
                        val pageInfo = PdfDocument.PageInfo.Builder(bmp.width, bmp.height, idx + 1).create()
                        val page = pdf.startPage(pageInfo)
                        page.canvas.drawBitmap(bmp, 0f, 0f, null)
                        pdf.finishPage(page)
                        bmp.recycle()
                    }
                    val safe = outputName.substringBeforeLast('.').replace(Regex("[^a-zA-Z0-9._-]"), "_")
                    val out = File(outDir, "${safe}_${System.currentTimeMillis()}.pdf")
                    FileOutputStream(out).use { pdf.writeTo(it) }
                    out
                } finally {
                    pdf.close()
                }
            }
        }

    suspend fun mergePdfs(pdfUris: List<Uri>, outputName: String = "merged.pdf"): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                require(pdfUris.size >= 2) { "Select at least 2 PDF files." }
                val outPdf = PdfDocument()
                var pageCounter = 1
                try {
                    pdfUris.forEach { uri ->
                        context.contentResolver.openFileDescriptor(uri, "r")?.use { pfd ->
                            PdfRenderer(pfd).use { renderer ->
                                for (i in 0 until renderer.pageCount) {
                                    renderer.openPage(i).use { srcPage ->
                                        val w = srcPage.width
                                        val h = srcPage.height
                                        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
                                        srcPage.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                                        val dstPage = outPdf.startPage(
                                            PdfDocument.PageInfo.Builder(w, h, pageCounter++).create()
                                        )
                                        dstPage.canvas.drawBitmap(bmp, 0f, 0f, null)
                                        outPdf.finishPage(dstPage)
                                        bmp.recycle()
                                    }
                                }
                            }
                        }
                    }
                    val safe = outputName.substringBeforeLast('.').replace(Regex("[^a-zA-Z0-9._-]"), "_")
                    val out = File(outDir, "${safe}_${System.currentTimeMillis()}.pdf")
                    FileOutputStream(out).use { outPdf.writeTo(it) }
                    out
                } finally {
                    outPdf.close()
                }
            }
        }

    suspend fun splitPdf(pdfUri: Uri, fromPage1Based: Int, toPage1Based: Int): Result<File> =
        withContext(Dispatchers.IO) {
            runCatching {
                val outPdf = PdfDocument()
                try {
                    context.contentResolver.openFileDescriptor(pdfUri, "r")?.use { pfd ->
                        PdfRenderer(pfd).use { renderer ->
                            val start = (fromPage1Based - 1).coerceIn(0, (renderer.pageCount - 1).coerceAtLeast(0))
                            val end = (toPage1Based - 1).coerceIn(start, (renderer.pageCount - 1).coerceAtLeast(0))
                            var pageNum = 1
                            for (i in start..end) {
                                renderer.openPage(i).use { srcPage ->
                                    val bmp = Bitmap.createBitmap(srcPage.width, srcPage.height, Bitmap.Config.ARGB_8888)
                                    srcPage.render(bmp, null, null, PdfRenderer.Page.RENDER_MODE_FOR_PRINT)
                                    val dstPage = outPdf.startPage(
                                        PdfDocument.PageInfo.Builder(srcPage.width, srcPage.height, pageNum++).create()
                                    )
                                    dstPage.canvas.drawBitmap(bmp, 0f, 0f, null)
                                    outPdf.finishPage(dstPage)
                                    bmp.recycle()
                                }
                            }
                        }
                    } ?: error("Cannot open PDF.")
                    val out = File(outDir, "split_${fromPage1Based}_${toPage1Based}_${System.currentTimeMillis()}.pdf")
                    FileOutputStream(out).use { outPdf.writeTo(it) }
                    out
                } finally {
                    outPdf.close()
                }
            }
        }

    private fun decodeForPdf(uri: Uri): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
        var sample = 1
        while (maxOf(bounds.outWidth / sample, bounds.outHeight / sample) > 2048) sample *= 2
        return context.contentResolver.openInputStream(uri)?.use {
            BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample })
        }
    }
}
