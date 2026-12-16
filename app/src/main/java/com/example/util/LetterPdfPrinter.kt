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
import android.text.SpannableString
import android.text.Spanned
import android.text.StaticLayout
import android.text.TextPaint
import android.text.style.LeadingMarginSpan
import android.text.style.StyleSpan
import androidx.core.content.FileProvider
import com.example.R
import com.example.data.model.LetterRequest
import com.example.data.model.LetterStatus
import com.example.data.model.LetterType
import com.example.data.model.MekarsariDirectoryData
import com.example.data.model.OfficialSigner
import com.example.ui.components.formatTimestampId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

object LetterPdfPrinter {

    private const val A4_WIDTH_PT = 595
    private const val A4_HEIGHT_PT = 842
    private const val TEXT_BLACK = 0xFF111111.toInt()
    private const val TEXT_MUTED = 0xFF555555.toInt()
    private const val BORDER_LIGHT = 0xFFDADADA.toInt()

    fun defaultLetterNumberTemplate(letterType: LetterType): String {
        val year = Calendar.getInstance().get(Calendar.YEAR)
        return when (letterType) {
            LetterType.SKU -> "B/517/        /Kel.Mks/$year"
            LetterType.BELUM_MENIKAH -> "B/138/        /Kel.Mkrs/$year"
            LetterType.DOMISILI -> "B/470/        /Kel.Mks/$year"
            LetterType.SKTM -> "B/460/        /Kel.Mks/$year"
            else -> "B/        /Kel.Mks/$year"
        }
    }

    fun formatOfficialPurpose(rawPurpose: String): String {
        val trimmed = rawPurpose.trim()
        if (trimmed.isEmpty()) {
            return "Melengkapi Persyaratan Administrasi ke ..........................."
        }
        val lower = trimmed.lowercase(Locale("id", "ID"))
        if (lower.startsWith("melengkapi persyaratan administrasi") ||
            lower.startsWith("melengkapi persyarakat administrasi")
        ) {
            return trimmed
        }
        val target = if (lower.startsWith("ke ")) {
            trimmed.substring(3).trimStart()
        } else {
            trimmed
        }
        return "Melengkapi Persyaratan Administrasi ke $target"
    }

    fun printLetter(
        context: Context,
        request: LetterRequest,
        signer: OfficialSigner = OfficialSigner.fromRaw(request.signerRole),
        letterNumber: String? = request.letterNumber
    ): Boolean {
        val activity = context.findActivity() ?: return false
        val printManager = activity.getSystemService(Context.PRINT_SERVICE) as? PrintManager
            ?: return false
        val safeCode = request.trackingCode.replace(Regex("[^A-Za-z0-9_-]"), "_")
        val jobName = "LANTERA_Surat_$safeCode"
        val attributes = PrintAttributes.Builder()
            .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
            .setColorMode(PrintAttributes.COLOR_MODE_COLOR)
            .build()
        printManager.print(
            jobName,
            LanteraLetterPrintAdapter(
                context = activity,
                request = request,
                signer = signer,
                letterNumber = letterNumber,
                fileName = "$jobName.pdf"
            ),
            attributes
        )
        return true
    }

    suspend fun createAndSharePdf(
        context: Context,
        request: LetterRequest,
        signer: OfficialSigner = OfficialSigner.fromRaw(request.signerRole),
        letterNumber: String? = request.letterNumber
    ): Result<Unit> {
        return runCatching {
            val pdfFile = withContext(Dispatchers.IO) {
                val pdfDir = File(context.cacheDir, "pdfs").apply { mkdirs() }
                pdfDir.listFiles()?.forEach { old ->
                    if (System.currentTimeMillis() - old.lastModified() > 24 * 60 * 60 * 1000L) {
                        old.delete()
                    }
                }
                val safeCode = request.trackingCode.replace(Regex("[^A-Za-z0-9_-]"), "_")
                val outFile = File(pdfDir, "Surat_$safeCode.pdf")
                val document = PdfDocument()
                try {
                    val pageInfo = PdfDocument.PageInfo.Builder(A4_WIDTH_PT, A4_HEIGHT_PT, 1).create()
                    val page = document.startPage(pageInfo)
                    drawLetterPage(
                        context = context,
                        canvas = page.canvas,
                        pageWidth = A4_WIDTH_PT,
                        pageHeight = A4_HEIGHT_PT,
                        request = request,
                        signer = signer,
                        letterNumber = letterNumber
                    )
                    document.finishPage(page)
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
            val letterType = LetterType.fromRaw(request.letterType)
            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                type = "application/pdf"
                putExtra(Intent.EXTRA_STREAM, uri)
                putExtra(
                    Intent.EXTRA_SUBJECT,
                    "${letterType.title} - ${request.applicantName} (${request.trackingCode})"
                )
                putExtra(
                    Intent.EXTRA_TEXT,
                    "Dokumen ${letterType.title} atas nama ${request.applicantName} (${request.trackingCode}) dari Kelurahan Mekarsari Kota Banjar."
                )
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
            val chooser = Intent.createChooser(shareIntent, "Bagikan Dokumen Surat (PDF)")
            if (context.findActivity() == null) {
                chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(chooser)
        }
    }

    private class LanteraLetterPrintAdapter(
        private val context: Context,
        private val request: LetterRequest,
        private val signer: OfficialSigner,
        private val letterNumber: String?,
        private val fileName: String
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
                .setPageCount(1)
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
                val page = pdfDocument.startPage(0)
                if (cancellationSignal?.isCanceled == true) {
                    pdfDocument.close()
                    callback.onWriteCancelled()
                    return
                }
                drawLetterPage(
                    context = context,
                    canvas = page.canvas,
                    pageWidth = page.info.pageWidth,
                    pageHeight = page.info.pageHeight,
                    request = request,
                    signer = signer,
                    letterNumber = letterNumber
                )
                pdfDocument.finishPage(page)
                FileOutputStream(destination.fileDescriptor).use { out ->
                    pdfDocument.writeTo(out)
                }
                callback.onWriteFinished(arrayOf(PageRange.ALL_PAGES))
            } catch (e: Exception) {
                callback.onWriteFailed(e.localizedMessage ?: "Gagal menyiapkan dokumen cetak")
            } finally {
                pdfDocument.close()
            }
        }
    }

    private fun drawLetterPage(
        context: Context,
        canvas: Canvas,
        pageWidth: Int,
        pageHeight: Int,
        request: LetterRequest,
        signer: OfficialSigner,
        letterNumber: String?
    ) {
        canvas.drawColor(Color.WHITE)

        val margin = 52f
        val contentWidth = (pageWidth - margin * 2).toInt().coerceAtLeast(240)
        val letterType = LetterType.fromRaw(request.letterType)
        val idLocale = Locale("id", "ID")

        // Kop Surat Paints (matching official Kota Banjar Kelurahan Mekarsari template)
        val kopPemdaPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TEXT_BLACK
            textSize = 14.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val kopKecPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TEXT_BLACK
            textSize = 12.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val kopKelPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TEXT_BLACK
            textSize = 15.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
        }
        val kopInfoPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TEXT_BLACK
            textSize = 8.8f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
        }

        val docTitlePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TEXT_BLACK
            textSize = 12.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.CENTER
            isUnderlineText = true
        }
        val nomorPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TEXT_BLACK
            textSize = 10.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            textAlign = Paint.Align.CENTER
        }
        val bodyPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TEXT_BLACK
            textSize = 10.8f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
        val bodyBoldPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TEXT_BLACK
            textSize = 10.8f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val mutedPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TEXT_MUTED
            textSize = 8f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }

        var y = 38f

        // Official Kota Banjar Emblem on top-left
        val logoWidth = 52f
        val logoHeight = 71f
        val rawLogo = BitmapFactory.decodeResource(
            context.resources,
            R.drawable.ic_logo_kota_banjar
        )
        if (rawLogo != null) {
            val destRect = RectF(margin + 4f, y, margin + 4f + logoWidth, y + logoHeight)
            canvas.drawBitmap(rawLogo, null, destRect, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            rawLogo.recycle()
        }

        // Centered Kop Surat lines to the right of the emblem
        val kopCenterX = (margin + logoWidth + 14f + (pageWidth - margin)) / 2f
        canvas.drawText("PEMERINTAH KOTA BANJAR", kopCenterX, y + 15f, kopPemdaPaint)
        canvas.drawText("KECAMATAN BANJAR", kopCenterX, y + 30f, kopKecPaint)
        canvas.drawText("KELURAHAN MEKARSARI", kopCenterX, y + 46f, kopKelPaint)
        canvas.drawText(
            "${MekarsariDirectoryData.OFFICE_ADDRESS} Telepon ${MekarsariDirectoryData.OFFICE_PHONE}",
            kopCenterX,
            y + 59f,
            kopInfoPaint
        )
        canvas.drawText(
            "Website : ${MekarsariDirectoryData.OFFICE_WEBSITE}",
            kopCenterX,
            y + 70f,
            kopInfoPaint
        )

        y += 79f

        // Official black double Kop line
        val thickKopLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TEXT_BLACK
            strokeWidth = 2.6f
        }
        val thinKopLine = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TEXT_BLACK
            strokeWidth = 0.8f
        }
        canvas.drawLine(margin, y, pageWidth - margin, y, thickKopLine)
        canvas.drawLine(margin, y + 3.2f, pageWidth - margin, y + 3.2f, thinKopLine)

        y += 28f

        // Document title & official Nomor line
        val centerX = pageWidth / 2f
        val resolvedNomor = letterNumber?.trim()?.takeIf { it.isNotEmpty() }
            ?: defaultLetterNumberTemplate(letterType)
        val titleUpper = letterType.officialDocumentTitle
        canvas.drawText(titleUpper, centerX, y, docTitlePaint)
        y += 15f
        canvas.drawText("Nomor : $resolvedNomor", centerX, y, nomorPaint)

        y += if (letterType == LetterType.SKTM) 18f else 24f

        y = when (letterType) {
            LetterType.SKU -> drawSkuBody(
                canvas = canvas,
                margin = margin,
                pageWidth = pageWidth,
                contentWidth = contentWidth,
                startY = y,
                request = request,
                bodyPaint = bodyPaint,
                bodyBoldPaint = bodyBoldPaint
            )
            LetterType.BELUM_MENIKAH -> drawBelumMenikahBody(
                canvas = canvas,
                margin = margin,
                pageWidth = pageWidth,
                contentWidth = contentWidth,
                startY = y,
                request = request,
                bodyPaint = bodyPaint,
                bodyBoldPaint = bodyBoldPaint
            )
            LetterType.DOMISILI -> drawDomisiliBody(
                canvas = canvas,
                margin = margin,
                pageWidth = pageWidth,
                contentWidth = contentWidth,
                startY = y,
                request = request,
                bodyPaint = bodyPaint,
                bodyBoldPaint = bodyBoldPaint
            )
            LetterType.SKTM -> drawSktmSekolahBody(
                canvas = canvas,
                margin = margin,
                pageWidth = pageWidth,
                contentWidth = contentWidth,
                startY = y,
                request = request,
                bodyPaint = bodyPaint,
                bodyBoldPaint = bodyBoldPaint
            )
            else -> drawGeneralLetterBody(
                canvas = canvas,
                margin = margin,
                pageWidth = pageWidth,
                contentWidth = contentWidth,
                startY = y,
                request = request,
                letterType = letterType,
                bodyPaint = bodyPaint
            )
        }

        // Official Signer Block (positioned on the right side, left-aligned with 'M' in Mekarsari)
        val dateFormatted = SimpleDateFormat("dd MMMM yyyy", idLocale).format(Date())
        val sigBlockTop = (y + if (letterType == LetterType.SKTM) 14f else 22f)
            .coerceAtMost(pageHeight - 160f)

        val sigHeaderPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TEXT_BLACK
            textSize = 10.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            textAlign = Paint.Align.LEFT
        }
        val sigNamePaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TEXT_BLACK
            textSize = 10.5f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            textAlign = Paint.Align.LEFT
        }
        val sigNipPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TEXT_BLACK
            textSize = 10f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
            textAlign = Paint.Align.LEFT
        }

        val maxAllowedSigWidth = (contentWidth * 0.52f).coerceAtLeast(220f)
        val measuredNameWidth = sigNamePaint.measureText(signer.officialName)
        if (measuredNameWidth > maxAllowedSigWidth - 6f) {
            val scale = ((maxAllowedSigWidth - 6f) / measuredNameWidth).coerceIn(0.82f, 1f)
            sigNamePaint.textSize = 10.5f * scale
        }

        val dateLine = "Mekarsari, $dateFormatted"
        val headerLines = signer.signatureHeaderLines
        val nipLine = "NIP. ${signer.nip}"
        val maxLineWidth = maxOf(
            sigHeaderPaint.measureText(dateLine),
            headerLines.maxOf { sigHeaderPaint.measureText(it) },
            sigNamePaint.measureText(signer.officialName),
            sigNipPaint.measureText(nipLine)
        )

        val sigBlockWidth = maxOf(216f, maxLineWidth + 4f)
            .coerceAtMost(maxAllowedSigWidth)
        val sigLeftX = pageWidth - margin - sigBlockWidth

        canvas.drawText(dateLine, sigLeftX, sigBlockTop, sigHeaderPaint)
        var sigLineY = sigBlockTop + 15f
        headerLines.forEachIndexed { index, line ->
            canvas.drawText(line, sigLeftX, sigLineY, sigHeaderPaint)
            if (index < headerLines.lastIndex) {
                sigLineY += 14f
            }
        }

        val nameBaselineY = sigLineY + 56f
        canvas.drawText(signer.officialName, sigLeftX, nameBaselineY, sigNamePaint)

        val finalNameWidth = sigNamePaint.measureText(signer.officialName)
        val underlinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = TEXT_BLACK
            strokeWidth = 0.9f
        }
        canvas.drawLine(
            sigLeftX,
            nameBaselineY + 2.5f,
            sigLeftX + finalNameWidth,
            nameBaselineY + 2.5f,
            underlinePaint
        )

        canvas.drawText(nipLine, sigLeftX, nameBaselineY + 14.5f, sigNipPaint)

        // Subtle footer with registration code for archive traceability
        val footerLineY = pageHeight - 36f
        val footerRulePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = BORDER_LIGHT
            strokeWidth = 0.7f
        }
        canvas.drawLine(margin, footerLineY, pageWidth - margin, footerLineY, footerRulePaint)
        canvas.drawText(
            "Registrasi LANTERA Kelurahan Mekarsari • ${request.trackingCode}",
            margin,
            footerLineY + 13f,
            mutedPaint
        )
    }

    private fun drawSkuBody(
        canvas: Canvas,
        margin: Float,
        pageWidth: Int,
        contentWidth: Int,
        startY: Float,
        request: LetterRequest,
        bodyPaint: TextPaint,
        bodyBoldPaint: TextPaint
    ): Float {
        var y = drawWrappedText(
            canvas = canvas,
            text = "Yang bertanda tangan di bawah ini, Lurah Mekarsari Kecamatan Banjar Kota Banjar, menerangkan bahwa :",
            paint = bodyPaint,
            x = margin,
            y = startY,
            width = contentWidth,
            firstLineIndentPx = 28
        )
        y += 14f

        val labelX = margin + 28f
        val colonX = margin + 148f
        val valueX = colonX + 12f
        val valueWidth = (pageWidth - margin - valueX).toInt().coerceAtLeast(120)

        val resolvedAddress = request.address?.trim()?.takeIf { it.isNotEmpty() }
            ?: request.rtRw.takeIf { it.isNotBlank() }
            ?: "-"

        val skuFields = listOf(
            "Nama" to request.applicantName,
            "Tempat/Tgl. Lahir" to (request.birthPlaceDate?.takeIf { it.isNotBlank() } ?: "-"),
            "Jenis Kelamin" to (request.gender?.takeIf { it.isNotBlank() } ?: "-"),
            "Agama" to (request.religion?.takeIf { it.isNotBlank() } ?: "-"),
            "Status Perkawinan" to (request.maritalStatus?.takeIf { it.isNotBlank() } ?: "-"),
            "Pekerjaan" to (request.occupation?.takeIf { it.isNotBlank() } ?: "-"),
            "Alamat" to resolvedAddress
        )

        val firstBaselineOffset = computeFirstLineBaseline(bodyPaint)
        skuFields.forEach { (label, value) ->
            val rowTop = y
            canvas.drawText(label, labelX, rowTop + firstBaselineOffset, bodyPaint)
            canvas.drawText(":", colonX, rowTop + firstBaselineOffset, bodyPaint)
            val nextY = drawWrappedText(
                canvas = canvas,
                text = value,
                paint = if (label == "Nama") bodyBoldPaint else bodyPaint,
                x = valueX,
                y = rowTop,
                width = valueWidth
            )
            y = maxOf(rowTop + 15f, nextY) + 4f
        }

        // Fixed Kelurahan line directly under Alamat matching the official template
        y = drawWrappedText(
            canvas = canvas,
            text = "Kelurahan Mekarsari Kecamatan Banjar Kota Banjar.",
            paint = bodyPaint,
            x = valueX,
            y = y,
            width = valueWidth
        ) + 14f

        val businessFieldText = request.businessField?.trim()?.takeIf { it.isNotEmpty() } ?: "-"
        val businessPrefix = "Benar yang bersangkutan adalah penduduk/warga sesuai alamat di atas, serta berdasarkan keterangan dari Ketua RT/RW setempat dan keterangan dari yang bersangkutan mempunyai usaha dibidang : "
        val businessQuoted = "\u201C$businessFieldText\u201D"
        val businessSpan = SpannableString("$businessPrefix$businessQuoted").apply {
            setSpan(
                StyleSpan(Typeface.BOLD),
                businessPrefix.length,
                length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
        y = drawWrappedText(
            canvas = canvas,
            text = businessSpan,
            paint = bodyPaint,
            x = margin,
            y = y,
            width = contentWidth,
            firstLineIndentPx = 28
        ) + 10f

        y = drawWrappedText(
            canvas = canvas,
            text = "Surat keterangan ini akan dipergunakan untuk keperluan :",
            paint = bodyPaint,
            x = margin,
            y = y,
            width = contentWidth,
            firstLineIndentPx = 28
        ) + 6f

        val formattedPurpose = formatOfficialPurpose(request.purpose)

        y = drawWrappedText(
            canvas = canvas,
            text = "\u201C$formattedPurpose\u201D",
            paint = bodyBoldPaint,
            x = margin,
            y = y,
            width = contentWidth,
            alignment = Layout.Alignment.ALIGN_CENTER
        ) + 12f

        y = drawWrappedText(
            canvas = canvas,
            text = "Demikian, surat keterangan ini kami buat dengan sebenarnya untuk dipergunakan sebagaimana mestinya.",
            paint = bodyPaint,
            x = margin,
            y = y,
            width = contentWidth,
            firstLineIndentPx = 28
        )

        return y
    }

    private fun drawBelumMenikahBody(
        canvas: Canvas,
        margin: Float,
        pageWidth: Int,
        contentWidth: Int,
        startY: Float,
        request: LetterRequest,
        bodyPaint: TextPaint,
        bodyBoldPaint: TextPaint
    ): Float {
        var y = drawWrappedText(
            canvas = canvas,
            text = "Yang bertanda tangan di bawah ini Lurah Mekarsari Kecamatan Banjar Kota Banjar menerangkan seseorang di bawah ini :",
            paint = bodyPaint,
            x = margin,
            y = startY,
            width = contentWidth,
            firstLineIndentPx = 28
        ) + 14f

        val labelX = margin + 28f
        val colonX = margin + 148f
        val valueX = colonX + 12f
        val valueWidth = (pageWidth - margin - valueX).toInt().coerceAtLeast(120)

        val resolvedAddress = request.address?.trim()?.takeIf { it.isNotEmpty() }
            ?: request.rtRw.takeIf { it.isNotBlank() }
            ?: "-"

        val fields = listOf(
            "Nama" to request.applicantName,
            "Tempat, Tgl. Lahir" to (request.birthPlaceDate?.takeIf { it.isNotBlank() } ?: "-"),
            "Jenis Kelamin" to (request.gender?.takeIf { it.isNotBlank() } ?: "-"),
            "Agama" to (request.religion?.takeIf { it.isNotBlank() } ?: "-"),
            "Status Perkawinan" to (request.maritalStatus?.takeIf { it.isNotBlank() } ?: "Belum Kawin"),
            "Pekerjaan" to (request.occupation?.takeIf { it.isNotBlank() } ?: "-"),
            "Alamat" to resolvedAddress
        )

        y = drawKeyValueRows(
            canvas = canvas,
            fields = fields,
            labelX = labelX,
            colonX = colonX,
            valueX = valueX,
            valueWidth = valueWidth,
            startY = y,
            bodyPaint = bodyPaint,
            bodyBoldPaint = bodyBoldPaint
        )

        y = drawWrappedText(
            canvas = canvas,
            text = "Kelurahan Mekarsari Kecamatan Banjar Kota Banjar",
            paint = bodyPaint,
            x = valueX,
            y = y,
            width = valueWidth
        ) + 14f

        val stmtPrefix = "Benar yang bersangkutan adalah penduduk/warga Kelurahan Mekarsari yang bertempat tinggal di alamat tersebut di atas serta berdasarkan keterangan dari ketua RT/RW setempat, dan menurut pengakuan dari yang bersangkutan sampai dengan saat ini "
        val stmtBold = "belum pernah menikah."
        val stmtSpan = SpannableString("$stmtPrefix$stmtBold").apply {
            setSpan(
                StyleSpan(Typeface.BOLD),
                stmtPrefix.length,
                length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
        y = drawWrappedText(
            canvas = canvas,
            text = stmtSpan,
            paint = bodyPaint,
            x = margin,
            y = y,
            width = contentWidth,
            firstLineIndentPx = 28
        ) + 10f

        y = drawWrappedText(
            canvas = canvas,
            text = "Surat keterangan ini akan dipergunakan untuk keperluan :",
            paint = bodyPaint,
            x = margin,
            y = y,
            width = contentWidth,
            firstLineIndentPx = 28
        ) + 6f

        val formattedPurpose = formatOfficialPurpose(request.purpose)
        y = drawWrappedText(
            canvas = canvas,
            text = "\u201C$formattedPurpose\u201D",
            paint = bodyBoldPaint,
            x = margin,
            y = y,
            width = contentWidth,
            alignment = Layout.Alignment.ALIGN_CENTER
        ) + 12f

        y = drawWrappedText(
            canvas = canvas,
            text = "Demikian, surat keterangan ini kami buat dengan sebenarnya untuk dipergunakan sebagaimana mestinya.",
            paint = bodyPaint,
            x = margin,
            y = y,
            width = contentWidth,
            firstLineIndentPx = 28
        )

        return y
    }

    private fun drawDomisiliBody(
        canvas: Canvas,
        margin: Float,
        pageWidth: Int,
        contentWidth: Int,
        startY: Float,
        request: LetterRequest,
        bodyPaint: TextPaint,
        bodyBoldPaint: TextPaint
    ): Float {
        var y = drawWrappedText(
            canvas = canvas,
            text = "Yang bertanda tangan di bawah ini, Lurah Mekarsari Kecamatan Banjar Kota Banjar, menerangkan seseorang :",
            paint = bodyPaint,
            x = margin,
            y = startY,
            width = contentWidth,
            firstLineIndentPx = 28
        ) + 14f

        val labelX = margin + 28f
        val colonX = margin + 148f
        val valueX = colonX + 12f
        val valueWidth = (pageWidth - margin - valueX).toInt().coerceAtLeast(120)

        val resolvedOriginAddress = request.address?.trim()?.takeIf { it.isNotEmpty() } ?: "-"
        val resolvedDomicileAddress = request.domicileAddress?.trim()?.takeIf { it.isNotEmpty() }
            ?: resolvedOriginAddress

        val fields = listOf(
            "Nama" to request.applicantName,
            "Tempat/Tgl. Lahir" to (request.birthPlaceDate?.takeIf { it.isNotBlank() } ?: "-"),
            "Jenis Kelamin" to (request.gender?.takeIf { it.isNotBlank() } ?: "-"),
            "Agama" to (request.religion?.takeIf { it.isNotBlank() } ?: "-"),
            "Status Perkawinan" to (request.maritalStatus?.takeIf { it.isNotBlank() } ?: "-"),
            "Pekerjaan" to (request.occupation?.takeIf { it.isNotBlank() } ?: "-"),
            "Alamat" to resolvedOriginAddress,
            "Alamat Domisili" to resolvedDomicileAddress
        )

        y = drawKeyValueRows(
            canvas = canvas,
            fields = fields,
            labelX = labelX,
            colonX = colonX,
            valueX = valueX,
            valueWidth = valueWidth,
            startY = y,
            bodyPaint = bodyPaint,
            bodyBoldPaint = bodyBoldPaint,
            minRowStep = 14f,
            rowGap = 3.5f
        )

        y = drawWrappedText(
            canvas = canvas,
            text = "Kelurahan Mekarsari Kecamatan Banjar Kota Banjar.",
            paint = bodyPaint,
            x = valueX,
            y = y,
            width = valueWidth
        ) + 12f

        val lingkunganText = request.lingkungan?.trim()?.takeIf { it.isNotEmpty() } ?: "............"
        val (rtPart, rwPart) = extractRtRwParts(request.rtRw)
        val stmtText = "Bahwa orang tersebut menurut keterangan dari Ketua RT/RW setempat, benar saat ini tinggal/berdomisili di Lingkungan $lingkunganText RT $rtPart RW $rwPart Kelurahan Mekarsari Kecamatan Banjar Kota Banjar."
        y = drawWrappedText(
            canvas = canvas,
            text = stmtText,
            paint = bodyPaint,
            x = margin,
            y = y,
            width = contentWidth,
            firstLineIndentPx = 28
        ) + 10f

        y = drawWrappedText(
            canvas = canvas,
            text = "Surat keterangan ini akan dipergunakan untuk keperluan :",
            paint = bodyPaint,
            x = margin,
            y = y,
            width = contentWidth,
            firstLineIndentPx = 28
        ) + 6f

        val formattedPurpose = formatOfficialPurpose(request.purpose)
        y = drawWrappedText(
            canvas = canvas,
            text = "\u201C$formattedPurpose\u201D",
            paint = bodyBoldPaint,
            x = margin,
            y = y,
            width = contentWidth,
            alignment = Layout.Alignment.ALIGN_CENTER
        ) + 12f

        y = drawWrappedText(
            canvas = canvas,
            text = "Demikian surat keterangan ini kami buat dengan sebenarnya untuk dipergunakan sebagaimana mestinya.",
            paint = bodyPaint,
            x = margin,
            y = y,
            width = contentWidth,
            firstLineIndentPx = 28
        )

        return y
    }

    private fun drawSktmSekolahBody(
        canvas: Canvas,
        margin: Float,
        pageWidth: Int,
        contentWidth: Int,
        startY: Float,
        request: LetterRequest,
        bodyPaint: TextPaint,
        bodyBoldPaint: TextPaint
    ): Float {
        var y = drawWrappedText(
            canvas = canvas,
            text = "Yang bertanda tangan di bawah ini Lurah Mekarsari Kecamatan Banjar Kota Banjar, menerangkan dengan sebenarnya bahwa :",
            paint = bodyPaint,
            x = margin,
            y = startY,
            width = contentWidth,
            firstLineIndentPx = 28
        ) + 10f

        val labelX = margin + 28f
        val colonX = margin + 148f
        val valueX = colonX + 12f
        val valueWidth = (pageWidth - margin - valueX).toInt().coerceAtLeast(120)

        val resolvedParentAddress = request.address?.trim()?.takeIf { it.isNotEmpty() }
            ?: request.rtRw.takeIf { it.isNotBlank() }
            ?: "-"

        val parentFields = listOf(
            "Nama" to request.applicantName,
            "Tempat / Tgl. Lahir" to (request.birthPlaceDate?.takeIf { it.isNotBlank() } ?: "-"),
            "Jenis Kelamin" to (request.gender?.takeIf { it.isNotBlank() } ?: "-"),
            "Agama" to (request.religion?.takeIf { it.isNotBlank() } ?: "-"),
            "Status Perkawinan" to (request.maritalStatus?.takeIf { it.isNotBlank() } ?: "-"),
            "Pekerjaan" to (request.occupation?.takeIf { it.isNotBlank() } ?: "-"),
            "Alamat" to resolvedParentAddress
        )

        y = drawKeyValueRows(
            canvas = canvas,
            fields = parentFields,
            labelX = labelX,
            colonX = colonX,
            valueX = valueX,
            valueWidth = valueWidth,
            startY = y,
            bodyPaint = bodyPaint,
            bodyBoldPaint = bodyBoldPaint,
            minRowStep = 13.5f,
            rowGap = 2f
        )

        y = drawWrappedText(
            canvas = canvas,
            text = "Kelurahan Mekarsari Kecamatan Banjar Kota Banjar.",
            paint = bodyPaint,
            x = valueX,
            y = y,
            width = valueWidth
        ) + 9f

        val midPrefix = "Berdasarkan surat keterangan yang bersangkutan dan diketahui RT/RW setempat orang tersebut di atas adalah benar warga penduduk Kelurahan Mekarsari Kecamatan Banjar Kota Banjar, dan yang bersangkutan benar pada saat ini merupakan keluarga "
        val midBold = "TIDAK MAMPU"
        val midSuffix = ", dan merupakan orang tua/wali dari :"
        val midSpan = SpannableString("$midPrefix$midBold$midSuffix").apply {
            setSpan(
                StyleSpan(Typeface.BOLD),
                midPrefix.length,
                midPrefix.length + midBold.length,
                Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
            )
        }
        y = drawWrappedText(
            canvas = canvas,
            text = midSpan,
            paint = bodyPaint,
            x = margin,
            y = y,
            width = contentWidth,
            firstLineIndentPx = 28
        ) + 8f

        val resolvedStudentAddress = request.studentAddress?.trim()?.takeIf { it.isNotEmpty() }
            ?: resolvedParentAddress

        val studentFields = listOf(
            "Nama" to (request.studentName?.takeIf { it.isNotBlank() } ?: "-"),
            "NIK" to (request.studentNik?.takeIf { it.isNotBlank() } ?: "-"),
            "Tempat Tgl. Lahir" to (request.studentBirthPlaceDate?.takeIf { it.isNotBlank() } ?: "-"),
            "Jenis Kelamin" to (request.studentGender?.takeIf { it.isNotBlank() } ?: "-"),
            "Alamat" to resolvedStudentAddress
        )

        y = drawKeyValueRows(
            canvas = canvas,
            fields = studentFields,
            labelX = labelX,
            colonX = colonX,
            valueX = valueX,
            valueWidth = valueWidth,
            startY = y,
            bodyPaint = bodyPaint,
            bodyBoldPaint = bodyBoldPaint,
            minRowStep = 13.5f,
            rowGap = 2f
        )

        y = drawWrappedText(
            canvas = canvas,
            text = "Kelurahan Mekarsari Kecamatan Banjar Kota Banjar.",
            paint = bodyPaint,
            x = valueX,
            y = y,
            width = valueWidth
        ) + 9f

        y = drawWrappedText(
            canvas = canvas,
            text = "Surat keterangan ini untuk dipergunakan untuk :",
            paint = bodyPaint,
            x = margin,
            y = y,
            width = contentWidth,
            firstLineIndentPx = 28
        ) + 4f

        val formattedPurpose = formatOfficialPurpose(request.purpose)
        y = drawWrappedText(
            canvas = canvas,
            text = "\u201C$formattedPurpose\u201D",
            paint = bodyBoldPaint,
            x = margin,
            y = y,
            width = contentWidth,
            alignment = Layout.Alignment.ALIGN_CENTER
        ) + 8f

        y = drawWrappedText(
            canvas = canvas,
            text = "Demikian Surat Keterangan ini kami buat dengan sebenarnya untuk dipergunakan sebagaimana mestinya.",
            paint = bodyPaint,
            x = margin,
            y = y,
            width = contentWidth,
            firstLineIndentPx = 28
        )

        return y
    }

    private fun drawKeyValueRows(
        canvas: Canvas,
        fields: List<Pair<String, String>>,
        labelX: Float,
        colonX: Float,
        valueX: Float,
        valueWidth: Int,
        startY: Float,
        bodyPaint: TextPaint,
        bodyBoldPaint: TextPaint,
        minRowStep: Float = 15f,
        rowGap: Float = 4f
    ): Float {
        var y = startY
        val firstBaselineOffset = computeFirstLineBaseline(bodyPaint)
        fields.forEach { (label, value) ->
            val rowTop = y
            canvas.drawText(label, labelX, rowTop + firstBaselineOffset, bodyPaint)
            canvas.drawText(":", colonX, rowTop + firstBaselineOffset, bodyPaint)
            val nextY = drawWrappedText(
                canvas = canvas,
                text = value,
                paint = if (label == "Nama") bodyBoldPaint else bodyPaint,
                x = valueX,
                y = rowTop,
                width = valueWidth
            )
            y = maxOf(rowTop + minRowStep, nextY) + rowGap
        }
        return y
    }

    private fun extractRtRwParts(rawRtRw: String): Pair<String, String> {
        val trimmed = rawRtRw.trim()
        if (trimmed.isEmpty()) return "..." to "..."
        val rtMatch = Regex("(?i)rt\\s*[:.]?\\s*([0-9]+)").find(trimmed)
        val rwMatch = Regex("(?i)rw\\s*[:.]?\\s*([0-9]+)").find(trimmed)
        if (rtMatch != null && rwMatch != null) {
            return rtMatch.groupValues[1] to rwMatch.groupValues[1]
        }
        val slashNumbers = Regex("([0-9]+)\\s*/\\s*([0-9]+)").find(trimmed)
        if (slashNumbers != null) {
            return slashNumbers.groupValues[1] to slashNumbers.groupValues[2]
        }
        return trimmed to "..."
    }

    private fun drawGeneralLetterBody(
        canvas: Canvas,
        margin: Float,
        pageWidth: Int,
        contentWidth: Int,
        startY: Float,
        request: LetterRequest,
        letterType: LetterType,
        bodyPaint: TextPaint
    ): Float {
        val letterStatus = LetterStatus.fromRaw(request.status)
        var y = drawWrappedText(
            canvas = canvas,
            text = "Yang bertanda tangan di bawah ini, Lurah Mekarsari Kecamatan Banjar Kota Banjar, menerangkan bahwa :",
            paint = bodyPaint,
            x = margin,
            y = startY,
            width = contentWidth,
            firstLineIndentPx = 28
        ) + 14f

        val labelX = margin + 24f
        val colonX = margin + 148f
        val valueX = colonX + 12f
        val valueWidth = (pageWidth - margin - valueX).toInt().coerceAtLeast(120)

        val resolvedPurpose = request.purpose.trim().takeIf { it.isNotEmpty() }

        val fields = buildList {
            add("Nama Lengkap" to request.applicantName)
            add("NIK" to request.nik)
            if (request.rtRw.isNotBlank()) {
                add("RT / RW" to request.rtRw)
            }
            if (!request.address.isNullOrBlank()) {
                add("Alamat" to request.address)
            }
            add("No. Telepon / WA" to request.phone)
            add("Jenis Layanan" to letterType.title)
            if (!resolvedPurpose.isNullOrBlank()) {
                add("Keperluan" to formatOfficialPurpose(resolvedPurpose))
            }
            add("Tanggal Pengajuan" to formatTimestampId(request.createdAt))
            add("Status Layanan" to letterStatus.label)
            if (!request.notes.isNullOrBlank()) {
                add("Catatan Petugas" to request.notes)
            }
        }

        val firstBaselineOffset = computeFirstLineBaseline(bodyPaint)
        fields.forEach { (label, value) ->
            val rowTop = y
            canvas.drawText(label, labelX, rowTop + firstBaselineOffset, bodyPaint)
            canvas.drawText(":", colonX, rowTop + firstBaselineOffset, bodyPaint)
            val nextY = drawWrappedText(
                canvas = canvas,
                text = value,
                paint = bodyPaint,
                x = valueX,
                y = rowTop,
                width = valueWidth
            )
            y = maxOf(rowTop + 15f, nextY) + 5f
        }

        y += 10f
        y = drawWrappedText(
            canvas = canvas,
            text = "Demikian surat keterangan ini dibuat dengan sebenarnya untuk dapat dipergunakan sebagaimana mestinya.",
            paint = bodyPaint,
            x = margin,
            y = y,
            width = contentWidth,
            firstLineIndentPx = 28
        )
        return y
    }

    private fun computeFirstLineBaseline(paint: TextPaint): Float {
        return StaticLayout.Builder.obtain("Ag", 0, 2, paint, 200)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(2f, 1.2f)
            .setIncludePad(false)
            .build()
            .getLineBaseline(0)
            .toFloat()
    }

    private fun drawWrappedText(
        canvas: Canvas,
        text: CharSequence,
        paint: TextPaint,
        x: Float,
        y: Float,
        width: Int,
        firstLineIndentPx: Int = 0,
        alignment: Layout.Alignment = Layout.Alignment.ALIGN_NORMAL
    ): Float {
        val formattedText: CharSequence = if (firstLineIndentPx > 0) {
            SpannableString(text).apply {
                setSpan(
                    LeadingMarginSpan.Standard(firstLineIndentPx, 0),
                    0,
                    length,
                    Spanned.SPAN_EXCLUSIVE_EXCLUSIVE
                )
            }
        } else {
            text
        }
        val layout = StaticLayout.Builder.obtain(formattedText, 0, formattedText.length, paint, width)
            .setAlignment(alignment)
            .setLineSpacing(2f, 1.2f)
            .setIncludePad(false)
            .build()
        canvas.save()
        canvas.translate(x, y)
        layout.draw(canvas)
        canvas.restore()
        return y + layout.height
    }

    private tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }
}
