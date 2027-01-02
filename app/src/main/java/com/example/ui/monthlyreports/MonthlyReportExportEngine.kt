package com.example.ui.monthlyreports

import android.annotation.SuppressLint
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Rect
import android.graphics.pdf.PdfDocument
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.Handler
import android.os.Looper
import android.print.PrintAttributes
import android.print.PrintManager
import android.provider.MediaStore
import android.view.View
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.core.content.FileProvider
import java.io.File
import java.io.FileOutputStream

/**
 * 3-Mode Government Xerox Export Engine for `માસિક રીપોર્ટ`:
 * 1) Exact A4 Portrait/Landscape PDF (1 page per sheet, Form 24 = 3 pages)
 * 2) High-res PNG per page (`Form24_Page1.png`, `Page2.png`, `Page3.png`, etc.)
 * 3) Direct Android PrintManager Xerox (ISO_A4 Portrait/Landscape, Monochrome default)
 */
object MonthlyReportExportEngine {

    private val mainHandler = Handler(Looper.getMainLooper())

    fun printXeroxA4(
        context: Context,
        existingWebView: WebView?,
        doc: MonthlyReportDocument,
        spec: MonthlyReportFormSpec,
        onError: (String) -> Unit = {}
    ) {
        runCatching {
            val isLandscape = spec.orientation == ReportOrientation.LANDSCAPE
            val jobName = "${safeSlug(spec.id)}_${doc.monthKey}"
            val html = MonthlyReportHtmlBuilder.buildCombinedPrintHtml(doc, spec)
            val webView = existingWebView ?: WebView(context)
            val triggerPrint = { target: WebView ->
                val printManager = context.getSystemService(PrintManager::class.java)
                val adapter = target.createPrintDocumentAdapter(jobName)
                val mediaSize = if (isLandscape) PrintAttributes.MediaSize.ISO_A4.asLandscape()
                else PrintAttributes.MediaSize.ISO_A4.asPortrait()
                val attrs = PrintAttributes.Builder()
                    .setMediaSize(mediaSize)
                    .setColorMode(PrintAttributes.COLOR_MODE_MONOCHROME)
                    .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                    .build()
                printManager?.print(jobName, adapter, attrs)
            }
            if (existingWebView != null) {
                triggerPrint(existingWebView)
            } else {
                webView.settings.javaScriptEnabled = false
                webView.settings.loadWithOverviewMode = true
                webView.settings.useWideViewPort = true
                webView.webViewClient = object : WebViewClient() {
                    override fun onPageFinished(view: WebView, url: String?) {
                        mainHandler.postDelayed({ triggerPrint(view) }, 250)
                    }
                }
                webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
            }
        }.onFailure { err ->
            onError("પ્રિન્ટ શરૂ કરવામાં ભૂલ: ${err.message}")
        }
    }

    fun exportPdfA4(
        context: Context,
        doc: MonthlyReportDocument,
        spec: MonthlyReportFormSpec,
        onDone: (Boolean, String) -> Unit
    ) {
        val pageHtmls = MonthlyReportHtmlBuilder.buildPageHtmls(doc, spec)
        val isLandscape = spec.orientation == ReportOrientation.LANDSCAPE
        val targetW = if (isLandscape) 1754 else 1240
        val targetH = if (isLandscape) 1240 else 1754
        val ptW = if (isLandscape) 842 else 595
        val ptH = if (isLandscape) 595 else 842

        renderPagesToBitmaps(context, pageHtmls, targetW, targetH) { bitmaps, err ->
            if (bitmaps.isEmpty()) {
                onDone(false, err ?: "PDF બનાવી શકાયું નથી")
                return@renderPagesToBitmaps
            }
            runCatching {
                val pdfDoc = PdfDocument()
                bitmaps.forEachIndexed { idx, bmp ->
                    val pageInfo = PdfDocument.PageInfo.Builder(ptW, ptH, idx + 1).create()
                    val page = pdfDoc.startPage(pageInfo)
                    page.canvas.drawColor(Color.WHITE)
                    val dest = Rect(0, 0, ptW, ptH)
                    page.canvas.drawBitmap(bmp, null, dest, null)
                    pdfDoc.finishPage(page)
                }
                val dir = File(context.cacheDir, "exports").apply { mkdirs() }
                val fileName = "${exportPrefix(spec.id)}_${doc.monthKey}.pdf"
                val outFile = File(dir, fileName)
                FileOutputStream(outFile).use { pdfDoc.writeTo(it) }
                pdfDoc.close()
                bitmaps.forEach { if (!it.isRecycled) it.recycle() }

                val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", outFile)
                val share = Intent(Intent.ACTION_SEND).apply {
                    type = "application/pdf"
                    putExtra(Intent.EXTRA_STREAM, uri)
                    putExtra(Intent.EXTRA_SUBJECT, "${spec.title} (${doc.monthLabel})")
                    addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                }
                context.startActivity(Intent.createChooser(share, "A4 PDF શેર / સેવ કરો"))
                onDone(true, "PDF તૈયાર (${bitmaps.size} પાનાં): $fileName")
            }.onFailure { ex ->
                bitmaps.forEach { if (!it.isRecycled) it.recycle() }
                onDone(false, "PDF ભૂલ: ${ex.message}")
            }
        }
    }

    fun exportPngPages(
        context: Context,
        doc: MonthlyReportDocument,
        spec: MonthlyReportFormSpec,
        onDone: (Boolean, String) -> Unit
    ) {
        val pageHtmls = MonthlyReportHtmlBuilder.buildPageHtmls(doc, spec)
        val isLandscape = spec.orientation == ReportOrientation.LANDSCAPE
        val targetW = if (isLandscape) 1754 else 1240
        val targetH = if (isLandscape) 1240 else 1754

        renderPagesToBitmaps(context, pageHtmls, targetW, targetH) { bitmaps, err ->
            if (bitmaps.isEmpty()) {
                onDone(false, err ?: "PNG બનાવી શકાયું નથી")
                return@renderPagesToBitmaps
            }
            runCatching {
                val cacheDir = File(context.cacheDir, "exports").apply { mkdirs() }
                val uris = ArrayList<Uri>()
                val prefix = exportPrefix(spec.id)
                bitmaps.forEachIndexed { idx, bmp ->
                    val fileName = if (bitmaps.size == 1) {
                        "${prefix}_${doc.monthKey}.png"
                    } else {
                        "${prefix}_Page${idx + 1}.png"
                    }
                    // Save copy to MediaStore Pictures/KhodiyarReports
                    saveBitmapToGallery(context, bmp, fileName)
                    // Save copy to cache for sharing
                    val f = File(cacheDir, fileName)
                    FileOutputStream(f).use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    uris.add(FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", f))
                    if (!bmp.isRecycled) bmp.recycle()
                }
                val shareIntent = if (uris.size == 1) {
                    Intent(Intent.ACTION_SEND).apply {
                        type = "image/png"
                        putExtra(Intent.EXTRA_STREAM, uris.first())
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                } else {
                    Intent(Intent.ACTION_SEND_MULTIPLE).apply {
                        type = "image/png"
                        putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                }
                context.startActivity(Intent.createChooser(shareIntent, "PNG ફોટો શેર / ડાઉનલોડ કરો"))
                onDone(true, "${uris.size} PNG ફોટો સેવ થયા (Pictures/KhodiyarReports)")
            }.onFailure { ex ->
                bitmaps.forEach { if (!it.isRecycled) it.recycle() }
                onDone(false, "PNG ભૂલ: ${ex.message}")
            }
        }
    }

    private fun saveBitmapToGallery(context: Context, bmp: Bitmap, fileName: String) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val values = ContentValues().apply {
                    put(MediaStore.Images.Media.DISPLAY_NAME, fileName)
                    put(MediaStore.Images.Media.MIME_TYPE, "image/png")
                    put(MediaStore.Images.Media.RELATIVE_PATH, "${Environment.DIRECTORY_PICTURES}/KhodiyarReports")
                }
                val uri = context.contentResolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                uri?.let { target ->
                    context.contentResolver.openOutputStream(target)?.use { out ->
                        bmp.compress(Bitmap.CompressFormat.PNG, 100, out)
                    }
                }
            }
        }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun renderPagesToBitmaps(
        context: Context,
        htmlPages: List<String>,
        widthPx: Int,
        heightPx: Int,
        onComplete: (List<Bitmap>, String?) -> Unit
    ) {
        runCatching { WebView.enableSlowWholeDocumentDraw() }
        val results = mutableListOf<Bitmap>()

        fun renderAt(index: Int) {
            if (index >= htmlPages.size) {
                onComplete(results, null)
                return
            }
            mainHandler.post {
                runCatching {
                    val webView = WebView(context).apply {
                        setBackgroundColor(Color.WHITE)
                        settings.javaScriptEnabled = false
                        settings.useWideViewPort = false
                        settings.loadWithOverviewMode = false
                        settings.textZoom = 100
                        layout(0, 0, widthPx, heightPx)
                    }
                    webView.webViewClient = object : WebViewClient() {
                        override fun onPageFinished(view: WebView, url: String?) {
                            mainHandler.postDelayed({
                                runCatching {
                                    val wSpec = View.MeasureSpec.makeMeasureSpec(widthPx, View.MeasureSpec.EXACTLY)
                                    val hSpec = View.MeasureSpec.makeMeasureSpec(heightPx, View.MeasureSpec.AT_MOST)
                                    view.measure(wSpec, hSpec)
                                    val measuredH = maxOf(heightPx, view.measuredHeight)
                                    view.layout(0, 0, widthPx, measuredH)
                                    val fullBmp = Bitmap.createBitmap(widthPx, measuredH, Bitmap.Config.ARGB_8888)
                                    val c = Canvas(fullBmp)
                                    c.drawColor(Color.WHITE)
                                    view.draw(c)
                                    val finalBmp = if (measuredH > heightPx) {
                                        Bitmap.createScaledBitmap(fullBmp, widthPx, heightPx, true).also {
                                            fullBmp.recycle()
                                        }
                                    } else fullBmp
                                    results.add(finalBmp)
                                    view.destroy()
                                    renderAt(index + 1)
                                }.onFailure { ex ->
                                    view.destroy()
                                    onComplete(results, "રેન્ડર ભૂલ: ${ex.message}")
                                }
                            }, 320)
                        }
                    }
                    webView.loadDataWithBaseURL(null, htmlPages[index], "text/html", "UTF-8", null)
                }.onFailure { ex ->
                    onComplete(results, "WebView ભૂલ: ${ex.message}")
                }
            }
        }

        renderAt(0)
    }

    private fun exportPrefix(formId: String): String = when (formId) {
        "form_24" -> "Form24"
        else -> safeSlug(formId)
    }

    private fun safeSlug(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").ifBlank { "Report" }
}
