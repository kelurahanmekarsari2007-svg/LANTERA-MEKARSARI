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
import com.example.data.model.CitizenProfile
import com.example.data.model.CitizenReport
import com.example.data.model.LetterRequest
import com.example.data.model.LetterStatus
import com.example.data.model.LetterType
import com.example.data.model.MekarsariDirectoryData
import com.example.data.model.ReportCategory
import com.example.data.model.ReportStatus
import com.example.data.model.ReportUrgency
import com.example.data.repository.PbbReceivableRecord
import com.example.ui.components.formatTimestampId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object DatabasePdfPrinter {

    private const val A4_WIDTH_PT = 595
    private const val A4_HEIGHT_PT = 842
    private const val TEXT_BLACK = 0xFF111111.toInt()
    private const val TEXT_MUTED = 0xFF555555.toInt()
    private const val HEADER_BG = 0xFFE9F2EE.toInt()
    private const val ROW_ALT_BG = 0xFFF7F9F8.toInt()
    private const val BORDER_GRAY = 0xFFD0D6D3.toInt()

    // ---- PUBLIC PRINT & SHARE APIS ----

    fun printLetterTable(context: Context, letters: List<LetterRequest>): Boolean =
        startPrintJob(context, "LANTERA_Database_Surat") { doc, w, h, cancel ->
            renderLetterTableDocument(context, doc, w, h, letters, cancel)
        }

    suspend fun shareLetterTablePdf(context: Context, letters: List<LetterRequest>): Result<Unit> =
        createAndSharePdf(
            context = context,
            fileName = "Database_Surat_Mekarsari.pdf",
            shareTitle = "Database Permohonan Surat Kelurahan Mekarsari (${letters.size} data)"
        ) { doc ->
            renderLetterTableDocument(context, doc, A4_WIDTH_PT, A4_HEIGHT_PT, letters, null)
        }

    fun printReportTable(context: Context, reports: List<CitizenReport>): Boolean =
        startPrintJob(context, "LANTERA_Database_Pengaduan") { doc, w, h, cancel ->
            renderReportTableDocument(context, doc, w, h, reports, cancel)
        }

    suspend fun shareReportTablePdf(context: Context, reports: List<CitizenReport>): Result<Unit> =
        createAndSharePdf(
            context = context,
            fileName = "Database_Pengaduan_Mekarsari.pdf",
            shareTitle = "Database Pengaduan Warga Kelurahan Mekarsari (${reports.size} data)"
        ) { doc ->
            renderReportTableDocument(context, doc, A4_WIDTH_PT, A4_HEIGHT_PT, reports, null)
        }

    fun printSingleReport(context: Context, report: CitizenReport): Boolean {
        val safeCode = report.ticketCode.replace(Regex("[^A-Za-z0-9_-]"), "_")
        return startPrintJob(context, "LANTERA_Pengaduan_$safeCode") { doc, w, h, cancel ->
            renderSingleReportDocument(context, doc, w, h, report, cancel)
        }
    }

    suspend fun shareSingleReportPdf(context: Context, report: CitizenReport): Result<Unit> {
        val safeCode = report.ticketCode.replace(Regex("[^A-Za-z0-9_-]"), "_")
        return createAndSharePdf(
            context = context,
            fileName = "Pengaduan_$safeCode.pdf",
            shareTitle = "Laporan Pengaduan ${report.ticketCode} - ${report.title}"
        ) { doc ->
            renderSingleReportDocument(context, doc, A4_WIDTH_PT, A4_HEIGHT_PT, report, null)
        }
    }

    fun printPbbTable(context: Context, records: List<PbbReceivableRecord>, filterLabel: String): Boolean =
        startPrintJob(context, "LANTERA_Database_PBB_Mekarsari") { doc, w, h, cancel ->
            renderPbbTableDocument(context, doc, w, h, records, filterLabel, cancel)
        }

    suspend fun sharePbbTablePdf(
        context: Context,
        records: List<PbbReceivableRecord>,
        filterLabel: String
    ): Result<Unit> = createAndSharePdf(
        context = context,
        fileName = "Database_Piutang_PBB_Mekarsari.pdf",
        shareTitle = "Database Piutang PBB Kelurahan Mekarsari (${records.size} SPPT)"
    ) { doc ->
        renderPbbTableDocument(context, doc, A4_WIDTH_PT, A4_HEIGHT_PT, records, filterLabel, null)
    }

    fun printSinglePbbRecord(context: Context, record: PbbReceivableRecord): Boolean {
        val safeNo = record.no
        return startPrintJob(context, "LANTERA_PBB_$safeNo") { doc, w, h, cancel ->
            renderSinglePbbDocument(context, doc, w, h, record, cancel)
        }
    }

    fun printCitizenProfile(
        context: Context,
        profile: CitizenProfile?,
        userName: String,
        userEmail: String
    ): Boolean = startPrintJob(context, "LANTERA_Biodata_Warga") { doc, w, h, cancel ->
        renderCitizenProfileDocument(context, doc, w, h, profile, userName, userEmail, cancel)
    }

    suspend fun shareCitizenProfilePdf(
        context: Context,
        profile: CitizenProfile?,
        userName: String,
        userEmail: String
    ): Result<Unit> = createAndSharePdf(
        context = context,
        fileName = "Biodata_Warga_Mekarsari.pdf",
        shareTitle = "Biodata Warga Kelurahan Mekarsari"
    ) { doc ->
        renderCitizenProfileDocument(context, doc, A4_WIDTH_PT, A4_HEIGHT_PT, profile, userName, userEmail, null)
    }

    // ---- INTERNAL ENGINE ----

    private fun startPrintJob(
        context: Context,
        jobName: String,
        renderer: (PdfDocument, Int, Int, CancellationSignal?) -> Unit
    ): Boolean {
        val activity = context.findActivity() ?: return false
        val printManager = activity.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return false
        val attributes = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
            .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
            .build()
        printManager.print(
            jobName,
            GenericPdfPrintAdapter(
                context = activity,
                fileName = "$jobName.pdf",
                renderer = renderer
            ),
            attributes
        )
        return true
    }

    private suspend fun createAndSharePdf(
        context: Context,
        fileName: String,
        shareTitle: String,
        renderer: (PdfDocument) -> Unit
    ): Result<Unit> = runCatching {
        val pdfFile = withContext(Dispatchers.IO) {
            val pdfDir = File(context.cacheDir, "pdfs").apply { mkdirs() }
            pdfDir.listFiles()?.forEach { old ->
                if (System.currentTimeMillis() - old.lastModified() > 24 * 60 * 60 * 1000L) {
                    old.delete()
                }
            }
            val outFile = File(pdfDir, fileName)
            val document = PdfDocument()
            try {
                renderer(document)
                FileOutputStream(outFile).use { stream ->
                    document.writeTo(stream)
                }
            } finally {
                document.close()
            }
            outFile
        }

        val authority = "${context.packageName}.fileprovider"
        val uri = FileProvider.getUriForFile(context, authority, pdfFile)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, shareTitle)
            putExtra(Intent.EXTRA_TEXT, "$shareTitle — LANTERA Kelurahan Mekarsari Kota Banjar.")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(shareIntent, "Bagikan File PDF")
        if (context.findActivity() == null) {
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        context.startActivity(chooser)
    }

    private class GenericPdfPrintAdapter(
        private val context: Context,
        private val fileName: String,
        private val renderer: (PdfDocument, Int, Int, CancellationSignal?) -> Unit
    ) : PrintDocumentAdapter() {

        private var printAttributes: PrintAttributes = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
            .build()

        override fun onLayout(
            oldAttributes: PrintAttributes?,
            newAttributes: PrintAttributes,
            cancellationSignal: CancellationSignal?,
            callback: LayoutResultCallback,
            extras: Bundle?
        ) {
            if (cancellationSignal?.isCanceled == true) {
                callback.onLayoutCancelled()
                return
            }
            printAttributes = newAttributes
            val info = PrintDocumentInfo.Builder(fileName)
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
            if (cancellationSignal?.isCanceled == true) {
                callback.onWriteCancelled()
                return
            }
            val pdfDocument = PrintedPdfDocument(context, printAttributes)
            try {
                val pageWidth = pdfDocument.pageWidth
                val pageHeight = pdfDocument.pageHeight
                renderer(pdfDocument, pageWidth, pageHeight, cancellationSignal)
                if (cancellationSignal?.isCanceled == true) {
                    callback.onWriteCancelled()
                    return
                }
                FileOutputStream(destination.fileDescriptor).use { out ->
                    pdfDocument.writeTo(out)
                }
                callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            } catch (e: Exception) {
                callback.onWriteFailed(e.localizedMessage ?: "Gagal mencetak dokumen database")
            } finally {
                pdfDocument.close()
            }
        }
    }

    // ---- RENDERERS ----

    private fun renderLetterTableDocument(
        context: Context,
        document: PdfDocument,
        pageWidth: Int,
        pageHeight: Int,
        letters: List<LetterRequest>,
        cancellationSignal: CancellationSignal?
    ) {
        val margin = 34f
        val contentWidth = pageWidth - margin * 2
        val headerTextPaint = makePaint(8.5f, true)
        val cellPaint = makePaint(8f, false)
        val cellBoldPaint = makePaint(8f, true)
        val logoBitmap = loadLogoBitmap(context)

        try {
            val colWidths = floatArrayOf(
                contentWidth * 0.06f, // No
                contentWidth * 0.16f, // Kode / Tgl
                contentWidth * 0.24f, // Pemohon / NIK
                contentWidth * 0.20f, // Jenis Surat
                contentWidth * 0.21f, // Keperluan
                contentWidth * 0.13f  // Status
            )
            val headers = listOf("No", "Kode Lacak", "Pemohon / NIK", "Jenis Surat", "Keperluan", "Status")

            var pageNum = 1
            var index = 0
            while (index < letters.size || pageNum == 1) {
                if (cancellationSignal?.isCanceled == true) return
                val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create()
                val page = document.startPage(pageInfo)
                val canvas = page.canvas
                canvas.drawColor(Color.WHITE)

                var y = if (pageNum == 1) {
                    drawReportHeader(
                        canvas = canvas,
                        logo = logoBitmap,
                        pageWidth = pageWidth,
                        margin = margin,
                        docTitle = "DATABASE PERMOHONAN SURAT WARGA",
                        subtitle = "Total: ${letters.size} data permohonan • Dicetak ${nowTimestampText()}"
                    )
                } else {
                    drawCompactContinuationHeader(
                        canvas = canvas,
                        pageWidth = pageWidth,
                        margin = margin,
                        title = "DATABASE PERMOHONAN SURAT WARGA (Lanjutan)"
                    )
                }

                y = drawTableHeaderRow(canvas, margin, y, colWidths, headers, headerTextPaint)

                if (letters.isEmpty()) {
                    canvas.drawText(
                        "Belum ada data permohonan surat di database.",
                        margin + 8f,
                        y + 22f,
                        cellPaint
                    )
                    drawPageFooter(canvas, pageWidth, pageHeight, margin, pageNum)
                    document.finishPage(page)
                    break
                }

                val bottomLimit = pageHeight - 40f
                var rowOnPage = 0
                while (index < letters.size) {
                    val item = letters[index]
                    val letterType = LetterType.fromRaw(item.letterType)
                    val letterStatus = LetterStatus.fromRaw(item.status)
                    val rowValues = listOf(
                        (index + 1).toString(),
                        item.trackingCode,
                        "${item.applicantName}\n${item.nik}",
                        letterType.shortCode,
                        item.purpose.ifBlank { "-" },
                        letterStatus.label
                    )
                    val rowHeight = measureRowHeight(colWidths, rowValues, cellPaint, minHeight = 22f)
                    if (y + rowHeight > bottomLimit && rowOnPage > 0) {
                        break
                    }
                    drawTableRow(
                        canvas = canvas,
                        startX = margin,
                        startY = y,
                        colWidths = colWidths,
                        values = rowValues,
                        rowHeight = rowHeight,
                        isAlternate = rowOnPage % 2 == 1,
                        cellPaint = cellPaint,
                        boldColIndex = 2,
                        boldPaint = cellBoldPaint
                    )
                    y += rowHeight
                    index++
                    rowOnPage++
                }

                drawPageFooter(canvas, pageWidth, pageHeight, margin, pageNum)
                document.finishPage(page)
                pageNum++
                if (index >= letters.size) break
            }
        } finally {
            logoBitmap?.recycle()
        }
    }

    private fun renderReportTableDocument(
        context: Context,
        document: PdfDocument,
        pageWidth: Int,
        pageHeight: Int,
        reports: List<CitizenReport>,
        cancellationSignal: CancellationSignal?
    ) {
        val margin = 34f
        val contentWidth = pageWidth - margin * 2
        val headerTextPaint = makePaint(8.5f, true)
        val cellPaint = makePaint(8f, false)
        val cellBoldPaint = makePaint(8f, true)
        val logoBitmap = loadLogoBitmap(context)

        try {
            val colWidths = floatArrayOf(
                contentWidth * 0.06f, // No
                contentWidth * 0.16f, // Tiket
                contentWidth * 0.24f, // Judul
                contentWidth * 0.18f, // Kategori
                contentWidth * 0.22f, // Lokasi
                contentWidth * 0.14f  // Status
            )
            val headers = listOf("No", "Kode Tiket", "Judul Laporan", "Kategori", "Lokasi", "Status")

            var pageNum = 1
            var index = 0
            while (index < reports.size || pageNum == 1) {
                if (cancellationSignal?.isCanceled == true) return
                val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create()
                val page = document.startPage(pageInfo)
                val canvas = page.canvas
                canvas.drawColor(Color.WHITE)

                var y = if (pageNum == 1) {
                    drawReportHeader(
                        canvas = canvas,
                        logo = logoBitmap,
                        pageWidth = pageWidth,
                        margin = margin,
                        docTitle = "DATABASE PENGADUAN & ASPIRASI WARGA",
                        subtitle = "Total: ${reports.size} laporan • Dicetak ${nowTimestampText()}"
                    )
                } else {
                    drawCompactContinuationHeader(
                        canvas = canvas,
                        pageWidth = pageWidth,
                        margin = margin,
                        title = "DATABASE PENGADUAN & ASPIRASI WARGA (Lanjutan)"
                    )
                }

                y = drawTableHeaderRow(canvas, margin, y, colWidths, headers, headerTextPaint)

                if (reports.isEmpty()) {
                    canvas.drawText(
                        "Belum ada data pengaduan warga di database.",
                        margin + 8f,
                        y + 22f,
                        cellPaint
                    )
                    drawPageFooter(canvas, pageWidth, pageHeight, margin, pageNum)
                    document.finishPage(page)
                    break
                }

                val bottomLimit = pageHeight - 40f
                var rowOnPage = 0
                while (index < reports.size) {
                    val item = reports[index]
                    val rowValues = listOf(
                        (index + 1).toString(),
                        item.ticketCode,
                        item.title,
                        ReportCategory.fromRaw(item.category).label,
                        item.location,
                        ReportStatus.fromRaw(item.status).label
                    )
                    val rowHeight = measureRowHeight(colWidths, rowValues, cellPaint, minHeight = 22f)
                    if (y + rowHeight > bottomLimit && rowOnPage > 0) {
                        break
                    }
                    drawTableRow(
                        canvas = canvas,
                        startX = margin,
                        startY = y,
                        colWidths = colWidths,
                        values = rowValues,
                        rowHeight = rowHeight,
                        isAlternate = rowOnPage % 2 == 1,
                        cellPaint = cellPaint,
                        boldColIndex = 2,
                        boldPaint = cellBoldPaint
                    )
                    y += rowHeight
                    index++
                    rowOnPage++
                }

                drawPageFooter(canvas, pageWidth, pageHeight, margin, pageNum)
                document.finishPage(page)
                pageNum++
                if (index >= reports.size) break
            }
        } finally {
            logoBitmap?.recycle()
        }
    }

    private fun renderSingleReportDocument(
        context: Context,
        document: PdfDocument,
        pageWidth: Int,
        pageHeight: Int,
        report: CitizenReport,
        cancellationSignal: CancellationSignal?
    ) {
        if (cancellationSignal?.isCanceled == true) return
        val margin = 46f
        val contentWidth = (pageWidth - margin * 2).toInt()
        val labelPaint = makePaint(10.5f, false)
        val valuePaint = makePaint(10.5f, false)
        val valueBoldPaint = makePaint(10.5f, true)
        val logoBitmap = loadLogoBitmap(context)

        try {
            val page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create())
            val canvas = page.canvas
            canvas.drawColor(Color.WHITE)

            var y = drawReportHeader(
                canvas = canvas,
                logo = logoBitmap,
                pageWidth = pageWidth,
                margin = margin,
                docTitle = "LEMBAR DATA PENGADUAN WARGA",
                subtitle = "Tiket ${report.ticketCode} • Dicetak ${nowTimestampText()}"
            )

            y += 6f
            val fields = listOf(
                "Kode Tiket" to report.ticketCode,
                "Kategori" to ReportCategory.fromRaw(report.category).label,
                "Urgensi" to ReportUrgency.fromRaw(report.urgency).label,
                "Status Saat Ini" to ReportStatus.fromRaw(report.status).label,
                "Judul Laporan" to report.title,
                "Lokasi Kejadian" to report.location,
                "Uraian Laporan" to report.description,
                "Tanggapan Petugas" to (report.adminNotes?.takeIf { it.isNotBlank() } ?: "-"),
                "Tanggal Dikirim" to formatTimestampId(report.createdAt)
            )

            fields.forEachIndexed { idx, (label, value) ->
                y = drawKeyValueBlock(
                    canvas = canvas,
                    x = margin,
                    y = y,
                    totalWidth = contentWidth,
                    label = label,
                    value = value,
                    labelPaint = labelPaint,
                    valuePaint = if (idx == 4) valueBoldPaint else valuePaint
                )
            }

            drawPageFooter(canvas, pageWidth, pageHeight, margin, 1)
            document.finishPage(page)
        } finally {
            logoBitmap?.recycle()
        }
    }

    private fun renderPbbTableDocument(
        context: Context,
        document: PdfDocument,
        pageWidth: Int,
        pageHeight: Int,
        records: List<PbbReceivableRecord>,
        filterLabel: String,
        cancellationSignal: CancellationSignal?
    ) {
        val margin = 30f
        val contentWidth = pageWidth - margin * 2
        val headerTextPaint = makePaint(8.5f, true)
        val cellPaint = makePaint(8f, false)
        val cellBoldPaint = makePaint(8f, true)
        val monoPaint = makePaint(7.8f, false, Typeface.MONOSPACE)
        val logoBitmap = loadLogoBitmap(context)

        try {
            val colWidths = floatArrayOf(
                contentWidth * 0.08f, // No
                contentWidth * 0.30f, // NOP
                contentWidth * 0.09f, // Blok
                contentWidth * 0.09f, // Tahun
                contentWidth * 0.36f, // Nama Wajib Pajak
                contentWidth * 0.08f  // SPPT
            )
            val headers = listOf("NO", "NOP", "BLOK", "THN", "NAMA WAJIB PAJAK", "SPPT")

            var pageNum = 1
            var index = 0
            while (index < records.size || pageNum == 1) {
                if (cancellationSignal?.isCanceled == true) return
                val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, pageNum).create()
                val page = document.startPage(pageInfo)
                val canvas = page.canvas
                canvas.drawColor(Color.WHITE)

                var y = if (pageNum == 1) {
                    drawReportHeader(
                        canvas = canvas,
                        logo = logoBitmap,
                        pageWidth = pageWidth,
                        margin = margin,
                        docTitle = "DATABASE PIUTANG PBB KELURAHAN MEKARSARI",
                        subtitle = "$filterLabel • Total: ${records.size} SPPT • ${nowTimestampText()}"
                    )
                } else {
                    drawCompactContinuationHeader(
                        canvas = canvas,
                        pageWidth = pageWidth,
                        margin = margin,
                        title = "DATABASE PIUTANG PBB KELURAHAN MEKARSARI (Lanjutan)"
                    )
                }

                y = drawTableHeaderRow(canvas, margin, y, colWidths, headers, headerTextPaint)

                if (records.isEmpty()) {
                    canvas.drawText(
                        "Tidak ada data Piutang PBB untuk kriteria filter saat ini.",
                        margin + 8f,
                        y + 22f,
                        cellPaint
                    )
                    drawPageFooter(canvas, pageWidth, pageHeight, margin, pageNum)
                    document.finishPage(page)
                    break
                }

                val bottomLimit = pageHeight - 36f
                var rowOnPage = 0
                while (index < records.size) {
                    val rec = records[index]
                    val rowValues = listOf(
                        rec.no.toString(),
                        rec.nop,
                        rec.blockCode.ifBlank { "-" },
                        rec.taxYear,
                        rec.taxpayerName,
                        rec.spptCount.toString()
                    )
                    val rowHeight = measureRowHeight(colWidths, rowValues, cellPaint, minHeight = 19f)
                    if (y + rowHeight > bottomLimit && rowOnPage > 0) {
                        break
                    }
                    drawTableRow(
                        canvas = canvas,
                        startX = margin,
                        startY = y,
                        colWidths = colWidths,
                        values = rowValues,
                        rowHeight = rowHeight,
                        isAlternate = rowOnPage % 2 == 1,
                        cellPaint = cellPaint,
                        boldColIndex = 4,
                        boldPaint = cellBoldPaint,
                        monoColIndex = 1,
                        monoPaint = monoPaint
                    )
                    y += rowHeight
                    index++
                    rowOnPage++
                }

                drawPageFooter(canvas, pageWidth, pageHeight, margin, pageNum)
                document.finishPage(page)
                pageNum++
                if (index >= records.size) break
            }
        } finally {
            logoBitmap?.recycle()
        }
    }

    private fun renderSinglePbbDocument(
        context: Context,
        document: PdfDocument,
        pageWidth: Int,
        pageHeight: Int,
        record: PbbReceivableRecord,
        cancellationSignal: CancellationSignal?
    ) {
        if (cancellationSignal?.isCanceled == true) return
        val margin = 46f
        val contentWidth = (pageWidth - margin * 2).toInt()
        val labelPaint = makePaint(10.5f, false)
        val valuePaint = makePaint(10.5f, false)
        val valueBoldPaint = makePaint(11f, true)
        val logoBitmap = loadLogoBitmap(context)

        try {
            val page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create())
            val canvas = page.canvas
            canvas.drawColor(Color.WHITE)

            var y = drawReportHeader(
                canvas = canvas,
                logo = logoBitmap,
                pageWidth = pageWidth,
                margin = margin,
                docTitle = "KUTIPAN DATA PIUTANG PBB-P2",
                subtitle = "Kelurahan Mekarsari • Buku 1, 2, 3 • Dicetak ${nowTimestampText()}"
            )

            y += 10f
            val fields = listOf(
                "Nomor Urut" to record.no.toString(),
                "NOP (Nomor Objek Pajak)" to record.nop,
                "Kode Blok" to (record.blockCode.takeIf { it.isNotBlank() } ?: "-"),
                "Tahun Pajak" to record.taxYear,
                "Nama Wajib Pajak" to record.taxpayerName,
                "Jumlah SPPT" to "${record.spptCount} SPPT",
                "Wilayah Administrasi" to "Kelurahan Mekarsari, Kecamatan Banjar, Kota Banjar"
            )

            fields.forEachIndexed { idx, (label, value) ->
                y = drawKeyValueBlock(
                    canvas = canvas,
                    x = margin,
                    y = y,
                    totalWidth = contentWidth,
                    label = label,
                    value = value,
                    labelPaint = labelPaint,
                    valuePaint = if (idx == 1 || idx == 4) valueBoldPaint else valuePaint
                )
            }

            drawPageFooter(canvas, pageWidth, pageHeight, margin, 1)
            document.finishPage(page)
        } finally {
            logoBitmap?.recycle()
        }
    }

    private fun renderCitizenProfileDocument(
        context: Context,
        document: PdfDocument,
        pageWidth: Int,
        pageHeight: Int,
        profile: CitizenProfile?,
        userName: String,
        userEmail: String,
        cancellationSignal: CancellationSignal?
    ) {
        if (cancellationSignal?.isCanceled == true) return
        val margin = 46f
        val contentWidth = (pageWidth - margin * 2).toInt()
        val labelPaint = makePaint(10.5f, false)
        val valuePaint = makePaint(10.5f, false)
        val valueBoldPaint = makePaint(10.8f, true)
        val logoBitmap = loadLogoBitmap(context)

        try {
            val page = document.startPage(PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create())
            val canvas = page.canvas
            canvas.drawColor(Color.WHITE)

            var y = drawReportHeader(
                canvas = canvas,
                logo = logoBitmap,
                pageWidth = pageWidth,
                margin = margin,
                docTitle = "KARTU DATA BIODATA WARGA LANTERA",
                subtitle = "Database Profil Warga Kelurahan Mekarsari • Dicetak ${nowTimestampText()}"
            )

            y += 10f
            val resolvedName = profile?.fullName?.takeIf { it.isNotBlank() }
                ?: userName.ifBlank { "Warga Mekarsari" }
            val fields = listOf(
                "Nama Lengkap" to resolvedName,
                "Email Akun Google" to userEmail.ifBlank { "-" },
                "NIK (16 Digit)" to (profile?.nik?.takeIf { it.isNotBlank() } ?: "-"),
                "RT / RW" to (profile?.rtRw?.takeIf { it.isNotBlank() } ?: "-"),
                "Alamat Lengkap" to (profile?.address?.takeIf { it.isNotBlank() } ?: "-"),
                "Nomor WhatsApp / HP" to (profile?.phone?.takeIf { it.isNotBlank() } ?: "-"),
                "Pembaruan Terakhir" to formatTimestampId(profile?.updatedAt)
            )

            fields.forEachIndexed { idx, (label, value) ->
                y = drawKeyValueBlock(
                    canvas = canvas,
                    x = margin,
                    y = y,
                    totalWidth = contentWidth,
                    label = label,
                    value = value,
                    labelPaint = labelPaint,
                    valuePaint = if (idx == 0) valueBoldPaint else valuePaint
                )
            }

            drawPageFooter(canvas, pageWidth, pageHeight, margin, 1)
            document.finishPage(page)
        } finally {
            logoBitmap?.recycle()
        }
    }

    // ---- DRAWING PRIMITIVES ----

    private fun loadLogoBitmap(context: Context): Bitmap? =
        runCatching {
            BitmapFactory.decodeResource(context.resources, R.drawable.ic_logo_kota_banjar)
        }.getOrNull()

    private fun makePaint(
        size: Float,
        bold: Boolean,
        family: Typeface = Typeface.SANS_SERIF,
        color: Int = TEXT_BLACK
    ): TextPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        this.textSize = size
        this.typeface = Typeface.create(family, if (bold) Typeface.BOLD else Typeface.NORMAL)
    }

    private fun drawReportHeader(
        canvas: Canvas,
        logo: Bitmap?,
        pageWidth: Int,
        margin: Float,
        docTitle: String,
        subtitle: String
    ): Float {
        var y = 26f
        val logoW = 42f
        val logoH = 56f
        if (logo != null) {
            val rect = RectF(margin, y, margin + logoW, y + logoH)
            canvas.drawBitmap(logo, null, rect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
        }

        val kopCenterX = (margin + logoW + 10f + (pageWidth - margin)) / 2f
        val kopMain = makePaint(12f, true).apply { textAlign = Paint.Align.CENTER }
        val kopSub = makePaint(10f, true).apply { textAlign = Paint.Align.CENTER }
        val kopSmall = makePaint(8f, false).apply { textAlign = Paint.Align.CENTER }

        canvas.drawText("PEMERINTAH KOTA BANJAR • KECAMATAN BANJAR", kopCenterX, y + 14f, kopSub)
        canvas.drawText("KELURAHAN MEKARSARI", kopCenterX, y + 29f, kopMain)
        canvas.drawText(
            "${MekarsariDirectoryData.OFFICE_ADDRESS} Telp. ${MekarsariDirectoryData.OFFICE_PHONE}",
            kopCenterX,
            y + 42f,
            kopSmall
        )
        canvas.drawText(MekarsariDirectoryData.OFFICE_WEBSITE, kopCenterX, y + 53f, kopSmall)

        y += 62f
        val lineThick = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TEXT_BLACK
            strokeWidth = 2f
        }
        val lineThin = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TEXT_BLACK
            strokeWidth = 0.7f
        }
        canvas.drawLine(margin, y, pageWidth - margin, y, lineThick)
        canvas.drawLine(margin, y + 2.8f, pageWidth - margin, y + 2.8f, lineThin)

        y += 18f
        val titlePaint = makePaint(11.5f, true).apply { textAlign = Paint.Align.CENTER }
        val subPaint = makePaint(8.5f, false, color = TEXT_MUTED).apply { textAlign = Paint.Align.CENTER }
        canvas.drawText(docTitle, pageWidth / 2f, y, titlePaint)
        y += 13f
        canvas.drawText(subtitle, pageWidth / 2f, y, subPaint)
        return y + 10f
    }

    private fun drawCompactContinuationHeader(
        canvas: Canvas,
        pageWidth: Int,
        margin: Float,
        title: String
    ): Float {
        val paint = makePaint(9.5f, true, color = TEXT_BLACK)
        canvas.drawText(title, margin, 28f, paint)
        val rulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = BORDER_GRAY
            strokeWidth = 0.8f
        }
        canvas.drawLine(margin, 34f, pageWidth - margin, 34f, rulePaint)
        return 42f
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
        isAlternate: Boolean,
        cellPaint: TextPaint,
        boldColIndex: Int = -1,
        boldPaint: TextPaint = cellPaint,
        monoColIndex: Int = -1,
        monoPaint: TextPaint = cellPaint
    ) {
        val totalW = colWidths.sum()
        if (isAlternate) {
            val fillPaint = Paint().apply {
                color = ROW_ALT_BG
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
            val paint = when (i) {
                boldColIndex -> boldPaint
                monoColIndex -> monoPaint
                else -> cellPaint
            }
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

    private fun drawKeyValueBlock(
        canvas: Canvas,
        x: Float,
        y: Float,
        totalWidth: Int,
        label: String,
        value: String,
        labelPaint: TextPaint,
        valuePaint: TextPaint
    ): Float {
        val labelW = 148f
        val colonX = x + labelW + 4f
        val valueX = colonX + 12f
        val valueW = (totalWidth - (valueX - x)).toInt().coerceAtLeast(100)

        val baseline = StaticLayout.Builder.obtain("Ag", 0, 2, labelPaint, 200)
            .setIncludePad(false)
            .build()
            .getLineBaseline(0)
            .toFloat()

        canvas.drawText(label, x, y + baseline, labelPaint)
        canvas.drawText(":", colonX, y + baseline, labelPaint)

        val layout = StaticLayout.Builder.obtain(value, 0, value.length, valuePaint, valueW)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(2f, 1.15f)
            .setIncludePad(false)
            .build()
        canvas.save()
        canvas.translate(valueX, y)
        layout.draw(canvas)
        canvas.restore()

        return y + maxOf(16f, layout.height.toFloat()) + 8f
    }

    private fun drawPageFooter(
        canvas: Canvas,
        pageWidth: Int,
        pageHeight: Int,
        margin: Float,
        pageNumber: Int
    ) {
        val footerY = pageHeight - 22f
        val footerPaint = makePaint(7.5f, false, color = TEXT_MUTED)
        canvas.drawText(
            "LANTERA Kelurahan Mekarsari • Arsip Database Terpadu",
            margin,
            footerY,
            footerPaint
        )
        val rightPaint = makePaint(7.5f, false, color = TEXT_MUTED).apply {
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText("Halaman $pageNumber", pageWidth - margin, footerY, rightPaint)
    }

    private fun nowTimestampText(): String =
        SimpleDateFormat("dd MMM yyyy HH:mm", Locale("id", "ID")).format(Date())

    private tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
}
