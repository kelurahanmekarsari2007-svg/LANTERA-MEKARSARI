package com.example.ui.screens

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Assignment
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.HourglassTop
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.data.model.CitizenReport
import com.example.data.model.LetterRequest
import com.example.data.model.LetterStatus
import com.example.data.model.LetterType
import com.example.data.model.MekarsariDirectoryData
import com.example.data.model.OfficialSigner
import com.example.data.model.ReportCategory
import com.example.data.model.ReportStatus
import com.example.data.model.ReportUrgency
import com.example.ui.components.AdminRecapSection
import com.example.ui.components.LetterStatusPill
import com.example.ui.components.ReportStatusPill
import com.example.ui.components.StatusBadge
import com.example.ui.components.UrgencyPill
import com.example.ui.components.formatTimestampId
import com.example.ui.viewmodel.UiState
import com.example.util.AttachmentPreviewDialog
import com.example.util.AttachmentThumbnailStrip
import com.example.util.LetterAttachmentPhoto
import com.example.util.LetterPdfPrinter
import com.example.util.attachmentPhotos
import kotlinx.coroutines.launch

private enum class StaffDeskTab(val label: String) {
    ANTREAN("Antrean Berkas"),
    REKAP("Rekap Layanan")
}

private enum class StaffQueueFilter(val label: String) {
    ALL("Semua"),
    LETTERS("Surat"),
    REPORTS("Pengaduan")
}

private sealed interface StaffQueueEntry {
    val sortMillis: Long
    data class Letter(val item: LetterRequest) : StaffQueueEntry {
        override val sortMillis: Long = item.createdAt?.toDate()?.time ?: 0L
    }
    data class Report(val item: CitizenReport) : StaffQueueEntry {
        override val sortMillis: Long = item.createdAt?.toDate()?.time ?: 0L
    }
}

private data class LetterProcessAction(
    val item: LetterRequest,
    val initialStatus: LetterStatus,
    val allowStatusSelection: Boolean
)

private data class ReportProcessAction(
    val item: CitizenReport,
    val initialStatus: ReportStatus,
    val allowStatusSelection: Boolean
)

private data class LetterPrintAction(
    val item: LetterRequest,
    val shareAfterConfig: Boolean
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PetugasScreen(
    staffEmail: String,
    allLetterRequestsState: UiState<List<LetterRequest>>,
    allCitizenReportsState: UiState<List<CitizenReport>>,
    isSubmitting: Boolean,
    onProcessLetter: (requestId: String, newStatus: LetterStatus, notes: String?, onSuccess: () -> Unit) -> Unit,
    onProcessReport: (reportId: String, newStatus: ReportStatus, adminNotes: String?, onSuccess: () -> Unit) -> Unit,
    onSaveSigningMetadata: (requestId: String, letterNumber: String?, signer: OfficialSigner) -> Unit,
    onCopiedMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var activeDeskTab by rememberSaveable { mutableStateOf(StaffDeskTab.ANTREAN) }
    var filter by rememberSaveable { mutableStateOf(StaffQueueFilter.ALL) }
    var onlyPending by rememberSaveable { mutableStateOf(false) }
    var isPreparingPdf by remember { mutableStateOf(false) }
    var previewAttachment by remember { mutableStateOf<LetterAttachmentPhoto?>(null) }
    var letterAction by remember { mutableStateOf<LetterProcessAction?>(null) }
    var reportAction by remember { mutableStateOf<ReportProcessAction?>(null) }
    var printConfigAction by remember { mutableStateOf<LetterPrintAction?>(null) }

    val isLoading = allLetterRequestsState is UiState.Loading || allCitizenReportsState is UiState.Loading
    val errorMsg = (allLetterRequestsState as? UiState.Error)?.message
        ?: (allCitizenReportsState as? UiState.Error)?.message

    val letters = (allLetterRequestsState as? UiState.Success)?.data.orEmpty()
    val reports = (allCitizenReportsState as? UiState.Success)?.data.orEmpty()

    val pendingLettersCount = letters.count {
        it.status == LetterStatus.DIAJUKAN.name || it.status == LetterStatus.DIPROSES.name
    }
    val pendingReportsCount = reports.count {
        it.status == ReportStatus.TERKIRIM.name || it.status == ReportStatus.DITINDAKLANJUTI.name
    }
    val completedCount = letters.count { it.status == LetterStatus.SELESAI.name } +
        reports.count { it.status == ReportStatus.SELESAI.name }
    val pendingTotal = pendingLettersCount + pendingReportsCount

    val entries = remember(filter, onlyPending, letters, reports) {
        val list = buildList {
            if (filter != StaffQueueFilter.REPORTS) {
                letters.filter {
                    !onlyPending || it.status == LetterStatus.DIAJUKAN.name || it.status == LetterStatus.DIPROSES.name
                }.forEach { add(StaffQueueEntry.Letter(it)) }
            }
            if (filter != StaffQueueFilter.LETTERS) {
                reports.filter {
                    !onlyPending || it.status == ReportStatus.TERKIRIM.name || it.status == ReportStatus.DITINDAKLANJUTI.name
                }.forEach { add(StaffQueueEntry.Report(it)) }
            }
        }
        list.sortedByDescending { it.sortMillis }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 720.dp)
                    .testTag("staff_desk_mode_switch")
            ) {
                StaffDeskTab.entries.forEachIndexed { index, tab ->
                    SegmentedButton(
                        selected = activeDeskTab == tab,
                        onClick = { activeDeskTab = tab },
                        shape = SegmentedButtonDefaults.itemShape(
                            index = index,
                            count = StaffDeskTab.entries.size
                        ),
                        icon = {
                            Icon(
                                imageVector = if (tab == StaffDeskTab.ANTREAN) {
                                    Icons.Rounded.Assignment
                                } else {
                                    Icons.Rounded.BarChart
                                },
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                        },
                        modifier = Modifier.testTag("staff_tab_${tab.name.lowercase()}")
                    ) {
                        Text(tab.label)
                    }
                }
            }
        }

        if (activeDeskTab == StaffDeskTab.REKAP) {
            AdminRecapSection(
                staffEmail = staffEmail.ifBlank { MekarsariDirectoryData.OFFICE_EMAIL },
                letters = letters,
                reports = reports,
                onNotifyMessage = onCopiedMessage,
                modifier = Modifier.weight(1f)
            )
        } else {
            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .widthIn(max = 720.dp)
                        .align(Alignment.TopCenter),
                    contentPadding = PaddingValues(horizontal = 20.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(18.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.AdminPanelSettings,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(26.dp)
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Loket Petugas Kelurahan",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = staffEmail.ifBlank { MekarsariDirectoryData.OFFICE_EMAIL },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            StaffStatTile(
                                value = pendingLettersCount,
                                label = "Surat Antre",
                                modifier = Modifier.weight(1f)
                            )
                            StaffStatTile(
                                value = pendingReportsCount,
                                label = "Aduan Aktif",
                                modifier = Modifier.weight(1f)
                            )
                            StaffStatTile(
                                value = completedCount,
                                label = "Selesai",
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StaffQueueFilter.entries.forEach { itemFilter ->
                        FilterChip(
                            selected = filter == itemFilter,
                            onClick = { filter = itemFilter },
                            label = { Text(itemFilter.label) },
                            modifier = Modifier.testTag("staff_filter_${itemFilter.name.lowercase()}")
                        )
                    }
                    FilterChip(
                        selected = onlyPending,
                        onClick = { onlyPending = !onlyPending },
                        leadingIcon = {
                            Icon(
                                imageVector = Icons.Rounded.HourglassTop,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp)
                            )
                        },
                        label = { Text("Perlu Diproses ($pendingTotal)") },
                        modifier = Modifier.testTag("staff_filter_pending")
                    )
                }
            }

            if (isLoading) {
                item {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 48.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator()
                    }
                }
            } else if (errorMsg != null) {
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.ErrorOutline,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onErrorContainer
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                text = errorMsg,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onErrorContainer
                            )
                        }
                    }
                }
            } else if (entries.isEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(20.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = if (onlyPending) "Semua Berkas Sudah Diproses" else "Belum Ada Berkas Masuk",
                                style = MaterialTheme.typography.titleMedium,
                                textAlign = TextAlign.Center
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = "Pengajuan surat dan laporan warga yang baru dikirim akan muncul otomatis di sini secara real-time.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                items(
                    items = entries,
                    key = { entry ->
                        when (entry) {
                            is StaffQueueEntry.Letter -> "SL_${entry.item.id}"
                            is StaffQueueEntry.Report -> "SR_${entry.item.id}"
                        }
                    }
                ) { entry ->
                    when (entry) {
                        is StaffQueueEntry.Letter -> StaffLetterCard(
                            item = entry.item,
                            isSubmitting = isSubmitting || isPreparingPdf,
                            onCopyPhone = { phone ->
                                copyText(context, "Nomor HP Pemohon", phone)
                                onCopiedMessage("Nomor HP $phone disalin")
                            },
                            onPreviewAttachment = { photo ->
                                previewAttachment = photo
                            },
                            onPrintPdf = {
                                printConfigAction = LetterPrintAction(
                                    item = entry.item,
                                    shareAfterConfig = false
                                )
                            },
                            onSharePdf = {
                                if (!isPreparingPdf) {
                                    printConfigAction = LetterPrintAction(
                                        item = entry.item,
                                        shareAfterConfig = true
                                    )
                                }
                            },
                            onStartProcess = {
                                letterAction = LetterProcessAction(
                                    item = entry.item,
                                    initialStatus = LetterStatus.DIPROSES,
                                    allowStatusSelection = false
                                )
                            },
                            onComplete = {
                                letterAction = LetterProcessAction(
                                    item = entry.item,
                                    initialStatus = LetterStatus.SELESAI,
                                    allowStatusSelection = false
                                )
                            },
                            onCancel = {
                                letterAction = LetterProcessAction(
                                    item = entry.item,
                                    initialStatus = LetterStatus.DIBATALKAN,
                                    allowStatusSelection = false
                                )
                            },
                            onRevise = {
                                letterAction = LetterProcessAction(
                                    item = entry.item,
                                    initialStatus = LetterStatus.fromRaw(entry.item.status),
                                    allowStatusSelection = true
                                )
                            }
                        )
                        is StaffQueueEntry.Report -> StaffReportCard(
                            item = entry.item,
                            isSubmitting = isSubmitting,
                            onFollowUp = {
                                reportAction = ReportProcessAction(
                                    item = entry.item,
                                    initialStatus = ReportStatus.DITINDAKLANJUTI,
                                    allowStatusSelection = false
                                )
                            },
                            onComplete = {
                                reportAction = ReportProcessAction(
                                    item = entry.item,
                                    initialStatus = ReportStatus.SELESAI,
                                    allowStatusSelection = false
                                )
                            },
                            onCancel = {
                                reportAction = ReportProcessAction(
                                    item = entry.item,
                                    initialStatus = ReportStatus.DIBATALKAN,
                                    allowStatusSelection = false
                                )
                            },
                            onRevise = {
                                reportAction = ReportProcessAction(
                                    item = entry.item,
                                    initialStatus = ReportStatus.fromRaw(entry.item.status),
                                    allowStatusSelection = true
                                )
                            }
                        )
                    }
                }
            }

                    item { Spacer(modifier = Modifier.height(8.dp)) }
                }
            }
        }
    }

    letterAction?.let { action ->
        LetterProcessDialog(
            action = action,
            isSubmitting = isSubmitting,
            onDismiss = { letterAction = null },
            onConfirm = { targetStatus, notes ->
                onProcessLetter(action.item.id, targetStatus, notes) {
                    letterAction = null
                }
            }
        )
    }

    reportAction?.let { action ->
        ReportProcessDialog(
            action = action,
            isSubmitting = isSubmitting,
            onDismiss = { reportAction = null },
            onConfirm = { targetStatus, adminNotes ->
                onProcessReport(action.item.id, targetStatus, adminNotes) {
                    reportAction = null
                }
            }
        )
    }

    previewAttachment?.let { photo ->
        AttachmentPreviewDialog(
            photo = photo,
            onDismiss = { previewAttachment = null }
        )
    }

    printConfigAction?.let { action ->
        PrintConfigDialog(
            action = action,
            isBusy = isPreparingPdf,
            onDismiss = { printConfigAction = null },
            onConfirm = { letterNumber, selectedSigner ->
                val targetItem = action.item
                val cleanNumber = letterNumber.trim().takeIf { it.isNotEmpty() }
                onSaveSigningMetadata(targetItem.id, cleanNumber, selectedSigner)
                printConfigAction = null
                if (action.shareAfterConfig) {
                    scope.launch {
                        isPreparingPdf = true
                        LetterPdfPrinter.createAndSharePdf(
                            context = context,
                            request = targetItem,
                            signer = selectedSigner,
                            letterNumber = cleanNumber
                        ).onFailure { error ->
                            onCopiedMessage(
                                error.localizedMessage ?: "Gagal menyiapkan file PDF surat"
                            )
                        }
                        isPreparingPdf = false
                    }
                } else {
                    if (!LetterPdfPrinter.printLetter(
                            context = context,
                            request = targetItem,
                            signer = selectedSigner,
                            letterNumber = cleanNumber
                        )
                    ) {
                        onCopiedMessage("Layanan cetak tidak tersedia pada perangkat ini")
                    }
                }
            }
        )
    }
}

@Composable
private fun StaffStatTile(
    value: Int,
    label: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.85f),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value.toString(),
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun StaffLetterCard(
    item: LetterRequest,
    isSubmitting: Boolean,
    onCopyPhone: (String) -> Unit,
    onPreviewAttachment: (LetterAttachmentPhoto) -> Unit,
    onPrintPdf: () -> Unit,
    onSharePdf: () -> Unit,
    onStartProcess: () -> Unit,
    onComplete: () -> Unit,
    onCancel: () -> Unit,
    onRevise: () -> Unit
) {
    val type = LetterType.fromRaw(item.letterType)
    val status = LetterStatus.fromRaw(item.status)
    val attachments = remember(
        item.id,
        item.ktpPhotoBase64,
        item.pengantarPhotoBase64,
        item.usahaPhotoBase64,
        item.optionalPhotoBase64
    ) { item.attachmentPhotos() }
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Assignment,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = item.trackingCode,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
                LetterStatusPill(status)
            }

            Text(
                text = type.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold
            )

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val applicantDisplay = if (item.rtRw.isNotBlank()) {
                        "${item.applicantName} (${item.rtRw})"
                    } else {
                        item.applicantName
                    }
                    StaffMetaLine("Pemohon", applicantDisplay)
                    StaffMetaLine("NIK", item.nik)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .clickable { onCopyPhone(item.phone) }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "No. HP/WA: ",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = item.phone,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = "Salin nomor HP",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(14.dp)
                        )
                    }
                    if (item.purpose.isNotBlank()) {
                        StaffMetaLine("Keperluan", item.purpose)
                    }
                    if (type.requiresExtendedIdentity) {
                        if (!item.birthPlaceDate.isNullOrBlank()) {
                            StaffMetaLine("Tempat/Tgl. Lahir", item.birthPlaceDate)
                        }
                        if (!item.gender.isNullOrBlank()) {
                            StaffMetaLine("Jenis Kelamin", item.gender)
                        }
                        if (!item.religion.isNullOrBlank()) {
                            StaffMetaLine("Agama", item.religion)
                        }
                        if (!item.maritalStatus.isNullOrBlank()) {
                            StaffMetaLine("Status Perkawinan", item.maritalStatus)
                        }
                        if (!item.occupation.isNullOrBlank()) {
                            StaffMetaLine("Pekerjaan", item.occupation)
                        }
                        if (!item.address.isNullOrBlank()) {
                            StaffMetaLine(
                                if (type == LetterType.DOMISILI) "Alamat Asal (KTP)" else "Alamat",
                                item.address
                            )
                        }
                        if (type == LetterType.DOMISILI) {
                            if (!item.domicileAddress.isNullOrBlank()) {
                                StaffMetaLine("Alamat Domisili", item.domicileAddress)
                            }
                            if (!item.lingkungan.isNullOrBlank()) {
                                StaffMetaLine("Lingkungan", item.lingkungan)
                            }
                        }
                        if (type == LetterType.SKTM) {
                            if (!item.studentName.isNullOrBlank()) {
                                StaffMetaLine("Nama Siswa / Anak", item.studentName)
                            }
                            if (!item.studentNik.isNullOrBlank()) {
                                StaffMetaLine("NIK Siswa", item.studentNik)
                            }
                            if (!item.studentBirthPlaceDate.isNullOrBlank()) {
                                StaffMetaLine("Tempat/Tgl. Lahir Siswa", item.studentBirthPlaceDate)
                            }
                            if (!item.studentGender.isNullOrBlank()) {
                                StaffMetaLine("Jenis Kelamin Siswa", item.studentGender)
                            }
                            if (!item.studentAddress.isNullOrBlank()) {
                                StaffMetaLine("Alamat Siswa", item.studentAddress)
                            }
                        }
                        if (type == LetterType.SKU && !item.businessField.isNullOrBlank()) {
                            StaffMetaLine("Bidang Usaha", item.businessField)
                        }
                    }
                    if (!item.letterNumber.isNullOrBlank()) {
                        StaffMetaLine("Nomor Surat", item.letterNumber)
                    }
                    if (!item.signerRole.isNullOrBlank()) {
                        val savedSigner = OfficialSigner.fromRaw(item.signerRole)
                        StaffMetaLine(
                            "Penanda Tangan",
                            "${savedSigner.displayTitle} (${savedSigner.officialName})"
                        )
                    }
                    if (!item.notes.isNullOrBlank()) {
                        StaffMetaLine("Catatan", item.notes)
                    }
                }
            }

            if (attachments.isNotEmpty()) {
                AttachmentThumbnailStrip(
                    attachments = attachments,
                    onPhotoClick = onPreviewAttachment
                )
            }

            Text(
                text = "Diajukan ${formatTimestampId(item.createdAt)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onPrintPdf,
                    enabled = !isSubmitting,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("staff_letter_print_${item.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Print,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Cetak / PDF")
                }
                OutlinedButton(
                    onClick = onSharePdf,
                    enabled = !isSubmitting,
                    modifier = Modifier
                        .weight(1f)
                        .testTag("staff_letter_share_pdf_${item.id}")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Bagikan PDF")
                }
            }

            when (status) {
                LetterStatus.DIAJUKAN -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onStartProcess,
                            enabled = !isSubmitting,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("staff_letter_process_${item.id}")
                        ) {
                            Text("Proses")
                        }
                        OutlinedButton(
                            onClick = onComplete,
                            enabled = !isSubmitting,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("staff_letter_complete_${item.id}")
                        ) {
                            Text("Selesai")
                        }
                        TextButton(
                            onClick = onCancel,
                            enabled = !isSubmitting,
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            )
                        ) {
                            Text("Tolak")
                        }
                    }
                }
                LetterStatus.DIPROSES -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onComplete,
                            enabled = !isSubmitting,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("staff_letter_complete_${item.id}")
                        ) {
                            Text("Tandai Selesai")
                        }
                        OutlinedButton(
                            onClick = onCancel,
                            enabled = !isSubmitting,
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            )
                        ) {
                            Text("Batalkan")
                        }
                    }
                }
                LetterStatus.SELESAI, LetterStatus.DIBATALKAN -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = onRevise,
                            enabled = !isSubmitting
                        ) {
                            Text("Ubah Status / Catatan")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StaffReportCard(
    item: CitizenReport,
    isSubmitting: Boolean,
    onFollowUp: () -> Unit,
    onComplete: () -> Unit,
    onCancel: () -> Unit,
    onRevise: () -> Unit
) {
    val category = ReportCategory.fromRaw(item.category)
    val urgency = ReportUrgency.fromRaw(item.urgency)
    val status = ReportStatus.fromRaw(item.status)

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = Icons.Rounded.Campaign,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = item.ticketCode,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.secondary,
                        fontWeight = FontWeight.Bold
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (urgency == ReportUrgency.MENDESAK) {
                        UrgencyPill(urgency)
                    }
                    ReportStatusPill(status)
                }
            }

            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.SemiBold
            )

            StatusBadge(
                label = category.label,
                backgroundColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                textColor = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLow,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    StaffMetaLine("Lokasi", item.location)
                    StaffMetaLine("Deskripsi", item.description)
                    if (!item.adminNotes.isNullOrBlank()) {
                        StaffMetaLine("Tanggapan Petugas", item.adminNotes)
                    }
                }
            }

            Text(
                text = "Dikirim ${formatTimestampId(item.createdAt)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            HorizontalDivider()

            when (status) {
                ReportStatus.TERKIRIM -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onFollowUp,
                            enabled = !isSubmitting,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("staff_report_process_${item.id}")
                        ) {
                            Text("Tindaklanjuti")
                        }
                        OutlinedButton(
                            onClick = onComplete,
                            enabled = !isSubmitting,
                            modifier = Modifier.testTag("staff_report_complete_${item.id}")
                        ) {
                            Text("Selesai")
                        }
                        TextButton(
                            onClick = onCancel,
                            enabled = !isSubmitting,
                            colors = ButtonDefaults.textButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            )
                        ) {
                            Text("Tolak")
                        }
                    }
                }
                ReportStatus.DITINDAKLANJUTI -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Button(
                            onClick = onComplete,
                            enabled = !isSubmitting,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("staff_report_complete_${item.id}")
                        ) {
                            Text("Tandai Selesai")
                        }
                        OutlinedButton(
                            onClick = onCancel,
                            enabled = !isSubmitting,
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error
                            )
                        ) {
                            Text("Batalkan")
                        }
                    }
                }
                ReportStatus.SELESAI, ReportStatus.DIBATALKAN -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.End
                    ) {
                        TextButton(
                            onClick = onRevise,
                            enabled = !isSubmitting
                        ) {
                            Text("Ubah Tanggapan")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StaffMetaLine(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun LetterProcessDialog(
    action: LetterProcessAction,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (LetterStatus, String?) -> Unit
) {
    var selectedStatus by remember(action) { mutableStateOf(action.initialStatus) }
    var notesText by remember(action) { mutableStateOf(action.item.notes ?: "") }

    val dialogTitle = if (action.allowStatusSelection) {
        "Perbarui Status Surat"
    } else {
        when (selectedStatus) {
            LetterStatus.DIPROSES -> "Proses Permohonan Surat"
            LetterStatus.SELESAI -> "Selesaikan Permohonan Surat"
            LetterStatus.DIBATALKAN -> "Batalkan Permohonan Surat"
            LetterStatus.DIAJUKAN -> "Kembalikan ke Antrean"
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(dialogTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "${action.item.trackingCode} • ${action.item.applicantName}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                if (action.allowStatusSelection) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        LetterStatus.entries.forEach { st ->
                            FilterChip(
                                selected = selectedStatus == st,
                                onClick = { selectedStatus = st },
                                label = { Text(st.label) }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = notesText,
                    onValueChange = { notesText = it.take(300) },
                    label = { Text("Catatan untuk Pemohon (opsional)") },
                    placeholder = {
                        Text(
                            when (selectedStatus) {
                                LetterStatus.DIPROSES -> "Misal: Berkas sedang diverifikasi & ditandatangani Lurah"
                                LetterStatus.SELESAI -> "Misal: Surat sudah jadi, silakan ambil di Loket 1"
                                LetterStatus.DIBATALKAN -> "Misal: Pengantar RT/RW belum dilampirkan"
                                LetterStatus.DIAJUKAN -> "Catatan tambahan"
                            }
                        )
                    },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(selectedStatus, notesText.trim().takeIf { it.isNotEmpty() }) },
                enabled = !isSubmitting,
                colors = if (selectedStatus == LetterStatus.DIBATALKAN) {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                } else {
                    ButtonDefaults.buttonColors()
                }
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}

@Composable
private fun ReportProcessDialog(
    action: ReportProcessAction,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (ReportStatus, String?) -> Unit
) {
    var selectedStatus by remember(action) { mutableStateOf(action.initialStatus) }
    var notesText by remember(action) { mutableStateOf(action.item.adminNotes ?: "") }

    val dialogTitle = if (action.allowStatusSelection) {
        "Perbarui Tindak Lanjut Laporan"
    } else {
        when (selectedStatus) {
            ReportStatus.DITINDAKLANJUTI -> "Tindaklanjuti Laporan Warga"
            ReportStatus.SELESAI -> "Selesaikan Laporan Warga"
            ReportStatus.DIBATALKAN -> "Tolak / Batalkan Laporan"
            ReportStatus.TERKIRIM -> "Kembalikan Status Terkirim"
        }
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(dialogTitle) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "${action.item.ticketCode} • ${action.item.title}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.secondary
                )
                if (action.allowStatusSelection) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        ReportStatus.entries.forEach { st ->
                            FilterChip(
                                selected = selectedStatus == st,
                                onClick = { selectedStatus = st },
                                label = { Text(st.label) }
                            )
                        }
                    }
                }
                OutlinedTextField(
                    value = notesText,
                    onValueChange = { notesText = it.take(300) },
                    label = { Text("Tanggapan Petugas (opsional)") },
                    placeholder = {
                        Text(
                            when (selectedStatus) {
                                ReportStatus.DITINDAKLANJUTI -> "Misal: Tim lapangan sedang menuju lokasi pengecekan"
                                ReportStatus.SELESAI -> "Misal: Perbaikan sudah selesai dikerjakan"
                                ReportStatus.DIBATALKAN -> "Misal: Lokasi berada di luar wilayah Kelurahan Mekarsari"
                                ReportStatus.TERKIRIM -> "Catatan petugas"
                            }
                        )
                    },
                    minLines = 2,
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(selectedStatus, notesText.trim().takeIf { it.isNotEmpty() }) },
                enabled = !isSubmitting,
                colors = if (selectedStatus == ReportStatus.DIBATALKAN) {
                    ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError
                    )
                } else {
                    ButtonDefaults.buttonColors()
                }
            ) {
                Text("Simpan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}

@Composable
private fun PrintConfigDialog(
    action: LetterPrintAction,
    isBusy: Boolean,
    onDismiss: () -> Unit,
    onConfirm: (letterNumber: String, signer: OfficialSigner) -> Unit
) {
    val letterType = LetterType.fromRaw(action.item.letterType)
    var letterNumberText by remember(action.item.id) {
        mutableStateOf(
            action.item.letterNumber?.takeIf { it.isNotBlank() }
                ?: LetterPdfPrinter.defaultLetterNumberTemplate(letterType)
        )
    }
    var selectedSigner by remember(action.item.id) {
        mutableStateOf(OfficialSigner.fromRaw(action.item.signerRole))
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (action.shareAfterConfig) "Pengaturan Penandatangan & PDF"
                else "Pengaturan Cetak Surat"
            )
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "${letterType.title} • ${action.item.applicantName}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )

                OutlinedTextField(
                    value = letterNumberText,
                    onValueChange = { letterNumberText = it.take(80) },
                    label = { Text("Nomor Surat Resmi") },
                    placeholder = { Text(LetterPdfPrinter.defaultLetterNumberTemplate(letterType)) },
                    supportingText = {
                        Text("Sesuaikan nomor agenda sebelum mencetak atau membagikan PDF.")
                    },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("staff_letter_number_input")
                )

                Text(
                    text = "Pilih Pejabat Penanda Tangan",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )

                OfficialSigner.entries.forEach { signerOption ->
                    val isSelected = selectedSigner == signerOption
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primary
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            }
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { selectedSigner = signerOption }
                            .testTag("staff_signer_${signerOption.name.lowercase()}")
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = isSelected,
                                onClick = { selectedSigner = signerOption }
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = signerOption.displayTitle,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    text = signerOption.signatureHeaderLines.joinToString(" / "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = signerOption.officialName,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "NIP. ${signerOption.nip}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(letterNumberText, selectedSigner) },
                enabled = !isBusy,
                modifier = Modifier.testTag("staff_print_config_confirm")
            ) {
                Text(if (action.shareAfterConfig) "Buat & Bagikan PDF" else "Lanjut Cetak")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}

private fun copyText(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
    clipboard?.setPrimaryClip(ClipData.newPlainText(label, text))
}
