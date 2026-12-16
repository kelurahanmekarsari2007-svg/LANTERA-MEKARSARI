package com.example.util

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.os.Bundle
import android.os.CancellationSignal
import android.os.ParcelFileDescriptor
import android.print.PageRange
import android.print.PrintAttributes
import android.print.PrintDocumentAdapter
import android.print.PrintDocumentInfo
import android.print.PrintManager
import android.print.pdf.PrintedPdfDocument
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.core.content.FileProvider
import com.example.R
import com.example.data.model.MekarsariDirectoryData
import com.example.data.model.OfficialSigner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object AdminRecapPdfPrinter {

    private const val A4_WIDTH_PT = 595
    private const val A4_HEIGHT_PT = 842
    private const val TEXT_BLACK = 0xFF111111.toInt()
    private const val TEXT_MUTED = 0xFF555555.toInt()
    private const val HEADER_BG = 0xFFE9F2EE.toInt()
    private const val ROW_ALT_BG = 0xFFF7F9F8.toInt()
    private const val BORDER_GRAY = 0xFFD0D6D3.toInt()
    private const val TOTAL_ROW_BG = 0xFFE2ECE8.toInt()

    fun printRecap(context: Context, recap: AdminRecapSummary, staffEmail: String): Boolean {
        val activity = context.findActivity() ?: return false
        val printManager = activity.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            ?: return false
        val jobName = "LANTERA_Rekap_${recap.mode.noun}_${recap.periodTitle.replace(Regex("[^A-Za-z0-9_-]"), "_")}"
        val adapter = object : PrintDocumentAdapter() {
            private var currentAttributes: PrintAttributes? = null

            override fun onLayout(
                oldAttributes: PrintAttributes?,
                newAttributes: PrintAttributes,
                cancellationSignal: CancellationSignal?,
                callback: LayoutResultCallback,
                extras: Bundle?
            ) {
                currentAttributes = newAttributes
                if (cancellationSignal?.isCanceled == true) {
                    callback.onLayoutCancelled()
                    return
                }
                val info = PrintDocumentInfo.Builder("$jobName.pdf")
                    .setContentType(PrintDocumentInfo.CONTENT_TYPE_DOCUMENT)
                    .setPageCount(PrintDocumentInfo.PAGE_COUNT_UNKNOWN)
                    .build()
                callback.onLayoutFinished(info, true)
            }

            override fun onWrite(
                pages: Array<out PageRange>,
                destination: ParcelFileDescriptor,
                cancellationSignal: CancellationSignal?,
                callback: WriteResultCallback
            ) {
                val attrs = currentAttributes ?: PrintAttributes.Builder()
                    .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                    .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                    .build()
                val document = PrintedPdfDocument(activity, attrs)
                try {
                    renderRecapDocument(
                        context = activity,
                        document = document,
                        pageWidth = document.pageWidth.takeIf { it > 0 } ?: A4_WIDTH_PT,
                        pageHeight = document.pageHeight.takeIf { it > 0 } ?: A4_HEIGHT_PT,
                        recap = recap,
                        staffEmail = staffEmail,
                        cancellationSignal = cancellationSignal
                    )
                    if (cancellationSignal?.isCanceled == true) {
                        callback.onWriteCancelled()
                        return
                    }
                    FileOutputStream(destination.fileDescriptor).use { out ->
                        document.writeTo(out)
                    }
                    callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
                } catch (e: Exception) {
                    callback.onWriteFailed(e.localizedMessage ?: "Gagal mencetak rekap layanan")
                } finally {
                    document.close()
                }
            }
        }
        printManager.print(jobName, adapter, null)
        return true
    }

    suspend fun shareRecapPdf(
        context: Context,
        recap: AdminRecapSummary,
        staffEmail: String
    ): Result<Unit> = runCatching {
        val file = withContext(Dispatchers.IO) {
            val dir = File(context.cacheDir, "printed_letters").apply { mkdirs() }
            val safePeriod = recap.periodTitle.replace(Regex("[^A-Za-z0-9_-]"), "_")
            val target = File(dir, "Rekap_${recap.mode.noun}_${safePeriod}.pdf")
            val document = PdfDocument()
            try {
                renderRecapDocument(
                    context = context,
                    document = document,
                    pageWidth = A4_WIDTH_PT,
                    pageHeight = A4_HEIGHT_PT,
                    recap = recap,
                    staffEmail = staffEmail,
                    cancellationSignal = null
                )
                FileOutputStream(target).use { out ->
                    document.writeTo(out)
                }
            } finally {
                document.close()
            }
            target
        }

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            file
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(
                Intent.EXTRA_SUBJECT,
                "Rekap ${recap.mode.noun} LANTERA Mekarsari — ${recap.periodTitle}"
            )
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "Simpan atau Bagikan PDF Rekap").apply {
            if (context !is Activity) addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    private fun renderRecapDocument(
        context: Context,
        document: PdfDocument,
        pageWidth: Int,
        pageHeight: Int,
        recap: AdminRecapSummary,
        staffEmail: String,
        cancellationSignal: CancellationSignal?
    ) {
        val margin = 36f
        val contentWidth = pageWidth - margin * 2
        val bottomLimit = pageHeight - 44f

        val sectionPaint = makePaint(10.5f, true)
        val headerPaint = makePaint(8.5f, true)
        val cellPaint = makePaint(8.5f, false)
        val cellBoldPaint = makePaint(8.5f, true)
        val notePaint = makePaint(8.5f, false, color = TEXT_MUTED)
        val logoBitmap = loadLogoBitmap(context)

        var pageNum = 1
        var page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
        var canvas = page.canvas
        canvas.drawColor(Color.WHITE)

        fun startNewPage(continuationTitle: String): Float {
            drawPageFooter(canvas, pageWidth, pageHeight, margin, pageNum)
            document.finishPage(page)
            pageNum++
            page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create())
            canvas = page.canvas
            canvas.drawColor(Color.WHITE)
            return drawContinuationHeader(canvas, pageWidth, margin, continuationTitle)
        }

        try {
            var y = drawKopSurat(
                canvas = canvas,
                logo = logoBitmap,
                pageWidth = pageWidth,
                margin = margin,
                title = "LAPORAN REKAPITULASI ${recap.mode.noun.uppercase(Locale("id", "ID"))} LAYANAN",
                subtitle = "Periode: ${recap.periodTitle} • Cakupan: ${recap.scope.label} • Petugas: $staffEmail"
            )

            // Summary KPI strip
            y += 4f
            y = drawKpiBanner(canvas, margin, y, contentWidth, recap)
            y += 12f

            val catColWidths = floatArrayOf(
                contentWidth * 0.06f, // No
                contentWidth * 0.42f, // Kategori
                contentWidth * 0.10f, // Antre
                contentWidth * 0.10f, // Proses
                contentWidth * 0.10f, // Selesai
                contentWidth * 0.10f, // Batal
                contentWidth * 0.12f  // Total
            )

            // Section 1: Layanan Surat
            if (recap.scope != RecapServiceScope.PENGADUAN) {
                if (y + 90f > bottomLimit) {
                    y = startNewPage("REKAP ${recap.mode.noun.uppercase(Locale("id", "ID"))} (Lanjutan)")
                }
                canvas.drawText("A. Rekapitulasi Layanan Surat per Kategori", margin, y + 10f, sectionPaint)
                y += 16f
                y = drawTableHeaderRow(
                    canvas = canvas,
                    startX = margin,
                    startY = y,
                    colWidths = catColWidths,
                    headers = listOf("NO", "JENIS LAYANAN SURAT", "DIAJUKAN", "DIPROSES", "SELESAI", "BATAL", "TOTAL"),
                    paint = headerPaint
                )

                recap.letterRows.forEachIndexed { idx, row ->
                    val values = listOf(
                        "${idx + 1}",
                        row.title,
                        row.pendingCount.toString(),
                        row.inProgressCount.toString(),
                        row.completedCount.toString(),
                        row.cancelledCount.toString(),
                        row.totalCount.toString()
                    )
                    val rowH = measureRowHeight(catColWidths, values, cellPaint, 20f)
                    if (y + rowH > bottomLimit) {
                        y = startNewPage("A. Rekapitulasi Layanan Surat (Lanjutan)")
                        y = drawTableHeaderRow(
                            canvas, margin, y, catColWidths,
                            listOf("NO", "JENIS LAYANAN SURAT", "DIAJUKAN", "DIPROSES", "SELESAI", "BATAL", "TOTAL"),
                            headerPaint
                        )
                    }
                    drawTableRow(
                        canvas = canvas,
                        startX = margin,
                        startY = y,
                        colWidths = catColWidths,
                        values = values,
                        rowHeight = rowH,
                        bgOverride = if (idx % 2 == 1) ROW_ALT_BG else null,
                        cellPaint = cellPaint,
                        boldColIndex = 6,
                        boldPaint = cellBoldPaint
                    )
                    y += rowH
                }

                // Total Row for Surat
                val totalSuratValues = listOf(
                    "",
                    "TOTAL LAYANAN SURAT",
                    recap.letterRows.sumOf { it.pendingCount }.toString(),
                    recap.letterRows.sumOf { it.inProgressCount }.toString(),
                    recap.letterRows.sumOf { it.completedCount }.toString(),
                    recap.letterRows.sumOf { it.cancelledCount }.toString(),
                    recap.totalLetters.toString()
                )
                val totalSuratH = measureRowHeight(catColWidths, totalSuratValues, cellBoldPaint, 21f)
                drawTableRow(
                    canvas = canvas,
                    startX = margin,
                    startY = y,
                    colWidths = catColWidths,
                    values = totalSuratValues,
                    rowHeight = totalSuratH,
                    bgOverride = TOTAL_ROW_BG,
                    cellPaint = cellBoldPaint,
                    boldColIndex = 6,
                    boldPaint = cellBoldPaint
                )
                y += totalSuratH + 14f
            }

            // Section 2: Pengaduan Warga
            if (recap.scope != RecapServiceScope.SURAT) {
                if (y + 90f > bottomLimit) {
                    y = startNewPage("REKAP ${recap.mode.noun.uppercase(Locale("id", "ID"))} (Lanjutan)")
                }
                canvas.drawText("B. Rekapitulasi Pengaduan Warga per Kategori", margin, y + 10f, sectionPaint)
                y += 16f
                y = drawTableHeaderRow(
                    canvas = canvas,
                    startX = margin,
                    startY = y,
                    colWidths = catColWidths,
                    headers = listOf("NO", "KATEGORI PENGADUAN", "TERKIRIM", "TINDAK", "SELESAI", "BATAL", "TOTAL"),
                    paint = headerPaint
                )

                recap.reportRows.forEachIndexed { idx, row ->
                    val values = listOf(
                        "${idx + 1}",
                        row.title,
                        row.pendingCount.toString(),
                        row.inProgressCount.toString(),
                        row.completedCount.toString(),
                        row.cancelledCount.toString(),
                        row.totalCount.toString()
                    )
                    val rowH = measureRowHeight(catColWidths, values, cellPaint, 20f)
                    if (y + rowH > bottomLimit) {
                        y = startNewPage("B. Rekapitulasi Pengaduan Warga (Lanjutan)")
                        y = drawTableHeaderRow(
                            canvas, margin, y, catColWidths,
                            listOf("NO", "KATEGORI PENGADUAN", "TERKIRIM", "TINDAK", "SELESAI", "BATAL", "TOTAL"),
                            headerPaint
                        )
                    }
                    drawTableRow(
                        canvas = canvas,
                        startX = margin,
                        startY = y,
                        colWidths = catColWidths,
                        values = values,
                        rowHeight = rowH,
                        bgOverride = if (idx % 2 == 1) ROW_ALT_BG else null,
                        cellPaint = cellPaint,
                        boldColIndex = 6,
                        boldPaint = cellBoldPaint
                    )
                    y += rowH
                }

                val totalReportValues = listOf(
                    "",
                    "TOTAL PENGADUAN WARGA",
                    recap.reportRows.sumOf { it.pendingCount }.toString(),
                    recap.reportRows.sumOf { it.inProgressCount }.toString(),
                    recap.reportRows.sumOf { it.completedCount }.toString(),
                    recap.reportRows.sumOf { it.cancelledCount }.toString(),
                    recap.totalReports.toString()
                )
                val totalReportH = measureRowHeight(catColWidths, totalReportValues, cellBoldPaint, 21f)
                drawTableRow(
                    canvas = canvas,
                    startX = margin,
                    startY = y,
                    colWidths = catColWidths,
                    values = totalReportValues,
                    rowHeight = totalReportH,
                    bgOverride = TOTAL_ROW_BG,
                    cellPaint = cellBoldPaint,
                    boldColIndex = 6,
                    boldPaint = cellBoldPaint
                )
                y += totalReportH + 14f
            }

            // Section 3: Time Breakdown Table
            if (y + 90f > bottomLimit) {
                y = startNewPage("C. ${recap.timeBreakdownTitle}")
            }
            val sectionLetter = when (recap.scope) {
                RecapServiceScope.SEMUA -> "C"
                else -> "B"
            }
            canvas.drawText("$sectionLetter. ${recap.timeBreakdownTitle}", margin, y + 10f, sectionPaint)
            y += 16f

            val timeColWidths = floatArrayOf(
                contentWidth * 0.08f,
                contentWidth * 0.44f,
                contentWidth * 0.16f,
                contentWidth * 0.16f,
                contentWidth * 0.16f
            )
            val timeHeaders = listOf("NO", "PERIODE WAKTU", "SURAT", "PENGADUAN", "TOTAL")
            y = drawTableHeaderRow(canvas, margin, y, timeColWidths, timeHeaders, headerPaint)

            if (recap.timeBuckets.isEmpty()) {
                val emptyVals = listOf("-", "Belum ada data masuk pada periode ini", "0", "0", "0")
                val emptyH = measureRowHeight(timeColWidths, emptyVals, notePaint, 20f)
                drawTableRow(canvas, margin, y, timeColWidths, emptyVals, emptyH, null, notePaint)
                y += emptyH
            } else {
                recap.timeBuckets.forEachIndexed { idx, bucket ->
                    if (cancellationSignal?.isCanceled == true) return
                    val vals = listOf(
                        "${idx + 1}",
                        bucket.label,
                        bucket.letterCount.toString(),
                        bucket.reportCount.toString(),
                        bucket.totalCount.toString()
                    )
                    val rowH = measureRowHeight(timeColWidths, vals, cellPaint, 19f)
                    if (y + rowH > bottomLimit) {
                        y = startNewPage("$sectionLetter. ${recap.timeBreakdownTitle} (Lanjutan)")
                        y = drawTableHeaderRow(canvas, margin, y, timeColWidths, timeHeaders, headerPaint)
                    }
                    drawTableRow(
                        canvas = canvas,
                        startX = margin,
                        startY = y,
                        colWidths = timeColWidths,
                        values = vals,
                        rowHeight = rowH,
                        bgOverride = if (idx % 2 == 1) ROW_ALT_BG else null,
                        cellPaint = cellPaint,
                        boldColIndex = 4,
                        boldPaint = cellBoldPaint
                    )
                    y += rowH
                }
            }

            // Signature block
            y += 18f
            if (y + 105f > bottomLimit) {
                y = startNewPage("PENGESAHAN LAPORAN REKAPITULASI")
                y += 10f
            }
            val signX = margin + contentWidth * 0.56f
            val dateNow = SimpleDateFormat("dd MMMM yyyy", Locale("id", "ID")).apply {
                timeZone = TimeZone.getTimeZone("Asia/Jakarta")
            }.format(Date())
            val sigPaint = makePaint(9.5f, false)
            val sigBoldPaint = makePaint(9.5f, true)
            val signer = OfficialSigner.LURAH
            canvas.drawText("Mekarsari, $dateNow", signX, y, sigPaint)
            y += 13f
            canvas.drawText(signer.headerLine1, signX, y, sigPaint)
            y += 12f
            canvas.drawText(signer.headerLine2, signX, y, sigPaint)
            y += 48f
            canvas.drawText(signer.officialName, signX, y, sigBoldPaint)
            y += 12f
            canvas.drawText("NIP. ${signer.nip}", signX, y, sigPaint)

            drawPageFooter(canvas, pageWidth, pageHeight, margin, pageNum)
            document.finishPage(page)
        } finally {
            logoBitmap?.recycle()
        }
    }

    private fun drawKpiBanner(
        canvas: Canvas,
        startX: Float,
        startY: Float,
        width: Float,
        recap: AdminRecapSummary
    ): Float {
        val height = 42f
        val bgPaint = Paint().apply {
            color = HEADER_BG
            style = Paint.Style.FILL
        }
        val borderPaint = Paint().apply {
            color = BORDER_GRAY
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }
        canvas.drawRoundRect(
            RectF(startX, startY, startX + width, startY + height),
            6f,
            6f,
            bgPaint
        )
        canvas.drawRoundRect(
            RectF(startX, startY, startX + width, startY + height),
            6f,
            6f,
            borderPaint
        )

        val items = listOf(
            "Total Layanan" to "${recap.totalAll}",
            "Layanan Surat" to "${recap.totalLetters}",
            "Pengaduan Warga" to "${recap.totalReports}",
            "Selesai" to "${recap.totalCompleted} (${recap.completionRatePercent}%)"
        )
        val colW = width / items.size
        val labelPaint = makePaint(7.8f, false, color = TEXT_MUTED)
        val valPaint = makePaint(11f, true)
        items.forEachIndexed { idx, (label, value) ->
            val cx = startX + idx * colW + 10f
            canvas.drawText(label, cx, startY + 15f, labelPaint)
            canvas.drawText(value, cx, startY + 32f, valPaint)
            if (idx < items.lastIndex) {
                val divX = startX + (idx + 1) * colW
                canvas.drawLine(divX, startY + 6f, divX, startY + height - 6f, borderPaint)
            }
        }
        return startY + height
    }

    private fun loadLogoBitmap(context: Context): Bitmap? = try {
        BitmapFactory.decodeResource(context.resources, R.drawable.ic_logo_kota_banjar)
    } catch (_: Exception) {
        null
    }

    private fun makePaint(
        sizeSp: Float,
        bold: Boolean,
        family: Typeface = Typeface.SANS_SERIF,
        color: Int = TEXT_BLACK
    ): TextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        textSize = sizeSp
        this.color = color
        typeface = Typeface.create(family, if (bold) Typeface.BOLD else Typeface.NORMAL)
    }

    private fun drawKopSurat(
        canvas: Canvas,
        logo: Bitmap?,
        pageWidth: Int,
        margin: Float,
        title: String,
        subtitle: String
    ): Float {
        val headerStartY = 26f
        val logoSize = 48f
        if (logo != null) {
            canvas.drawBitmap(
                logo,
                null,
                RectF(margin, headerStartY, margin + logoSize, headerStartY + logoSize),
                Paint(Paint.FILTER_BITMAP_FLAG)
            )
        }
        val centerX = (margin + logoSize + 8f + (pageWidth - margin)) / 2f
        val kopBig = makePaint(11f, true).apply { textAlign = Paint.Align.CENTER }
        val kopKel = makePaint(13f, true).apply { textAlign = Paint.Align.CENTER }
        val kopAddr = makePaint(7.6f, false, color = TEXT_MUTED).apply { textAlign = Paint.Align.CENTER }

        var y = headerStartY + 11f
        canvas.drawText("PEMERINTAH KOTA BANJAR", centerX, y, kopBig)
        y += 13f
        canvas.drawText("KECAMATAN BANJAR • KELURAHAN MEKARSARI", centerX, y, kopKel)
        y += 11f
        canvas.drawText(
            "${MekarsariDirectoryData.OFFICE_ADDRESS} • Telp ${MekarsariDirectoryData.OFFICE_PHONE}",
            centerX,
            y,
            kopAddr
        )

        y = maxOf(y + 10f, headerStartY + logoSize + 6f)
        val lineHeavy = Paint().apply { color = TEXT_BLACK; strokeWidth = 1.8f }
        val lineThin = Paint().apply { color = TEXT_BLACK; strokeWidth = 0.7f }
        canvas.drawLine(margin, y, pageWidth - margin, y, lineHeavy)
        canvas.drawLine(margin, y + 2.5f, pageWidth - margin, y + 2.5f, lineThin)

        y += 16f
        val titlePaint = makePaint(11f, true).apply { textAlign = Paint.Align.CENTER }
        val subPaint = makePaint(8.5f, false, color = TEXT_MUTED).apply { textAlign = Paint.Align.CENTER }
        canvas.drawText(title, pageWidth / 2f, y, titlePaint)
        y += 12f
        canvas.drawText(subtitle, pageWidth / 2f, y, subPaint)
        return y + 10f
    }

    private fun drawContinuationHeader(
        canvas: Canvas,
        pageWidth: Int,
        margin: Float,
        title: String
    ): Float {
        val paint = makePaint(9.5f, true)
        canvas.drawText(title, margin, 32f, paint)
        val border = Paint().apply { color = BORDER_GRAY; strokeWidth = 0.8f }
        canvas.drawLine(margin, 38f, pageWidth - margin, 38f, border)
        return 46f
    }

    private fun drawTableHeaderRow(
        canvas: Canvas,
        startX: Float,
        startY: Float,
        colWidths: FloatArray,
        headers: List<String>,
        paint: TextPaint
    ): Float {
        val rowHeight = 22f
        val totalW = colWidths.sum()
        val fillPaint = Paint().apply {
            color = HEADER_BG
            style = Paint.Style.FILL
        }
        val borderPaint = Paint().apply {
            color = BORDER_GRAY
            style = Paint.Style.STROKE
            strokeWidth = 0.8f
        }
        canvas.drawRect(startX, startY, startX + totalW, startY + rowHeight, fillPaint)
        canvas.drawRect(startX, startY, startX + totalW, startY + rowHeight, borderPaint)

        var x = startX
        headers.forEachIndexed { i, title ->
            val colW = colWidths[i]
            drawStaticCellText(canvas, title, paint, x + 4f, startY + 5f, (colW - 8f).toInt().coerceAtLeast(16))
            if (i < headers.lastIndex) {
                canvas.drawLine(x + colW, startY, x + colW, startY + rowHeight, borderPaint)
            }
            x += colW
        }
        return startY + rowHeight
    }

    private fun measureRowHeight(
        colWidths: FloatArray,
        values: List<String>,
        paint: TextPaint,
        minHeight: Float
    ): Float {
        var maxContentH = 0f
        values.forEachIndexed { i, text ->
            val textW = (colWidths[i] - 8f).toInt().coerceAtLeast(16)
            val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, textW)
                .setAlignment(Layout.Alignment.ALIGN_NORMAL)
                .setLineSpacing(1.2f, 1.05f)
                .setIncludePad(false)
                .build()
            if (layout.height > maxContentH) {
                maxContentH = layout.height.toFloat()
            }
        }
        return maxOf(minHeight, maxContentH + 8f)
    }

    private fun drawTableRow(
        canvas: Canvas,
        startX: Float,
        startY: Float,
        colWidths: FloatArray,
        values: List<String>,
        rowHeight: Float,
        bgOverride: Int?,
        cellPaint: TextPaint,
        boldColIndex: Int = -1,
        boldPaint: TextPaint = cellPaint
    ) {
        val totalW = colWidths.sum()
        if (bgOverride != null) {
            val fillPaint = Paint().apply {
                color = bgOverride
                style = Paint.Style.FILL
            }
            canvas.drawRect(startX, startY, startX + totalW, startY + rowHeight, fillPaint)
        }
        val borderPaint = Paint().apply {
            color = BORDER_GRAY
            style = Paint.Style.STROKE
            strokeWidth = 0.6f
        }
        canvas.drawRect(startX, startY, startX + totalW, startY + rowHeight, borderPaint)

        var x = startX
        values.forEachIndexed { i, value ->
            val colW = colWidths[i]
            val paint = if (i == boldColIndex) boldPaint else cellPaint
            drawStaticCellText(canvas, value, paint, x + 4f, startY + 4f, (colW - 8f).toInt().coerceAtLeast(16))
            if (i < values.lastIndex) {
                canvas.drawLine(x + colW, startY, x + colW, startY + rowHeight, borderPaint)
            }
            x += colW
        }
    }

    private fun drawStaticCellText(
        canvas: Canvas,
        text: String,
        paint: TextPaint,
        x: Float,
        y: Float,
        width: Int
    ) {
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, paint, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(1.2f, 1.05f)
            .setIncludePad(false)
            .build()
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
    }

    private fun drawPageFooter(
        canvas: Canvas,
        pageWidth: Int,
        pageHeight: Int,
        margin: Float,
        pageNumber: Int
    ) {
        val footerY = pageHeight - 20f
        val footerPaint = makePaint(7.5f, false, color = TEXT_MUTED)
        val timeText = SimpleDateFormat("dd MMM yyyy HH:mm", Locale("id", "ID")).apply {
            timeZone = TimeZone.getTimeZone("Asia/Jakarta")
        }.format(Date())
        canvas.drawText(
            "LANTERA Kelurahan Mekarsari • Dicetak $timeText WIB",
            margin,
            footerY,
            footerPaint
        )
        val rightPaint = makePaint(7.5f, false, color = TEXT_MUTED).apply {
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText("Halaman $pageNumber", pageWidth - margin, footerY, rightPaint)
    }

    private tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
}
