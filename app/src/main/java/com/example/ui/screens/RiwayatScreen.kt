package com.example.ui.screens

import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.Assignment
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.ErrorOutline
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
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.model.CitizenReport
import com.example.data.model.LetterRequest
import com.example.data.model.LetterStatus
import com.example.data.model.LetterType
import com.example.data.model.ReportCategory
import com.example.data.model.ReportStatus
import com.example.data.model.ReportUrgency
import com.example.ui.components.LetterStatusPill
import com.example.ui.components.ReportStatusPill
import com.example.ui.components.StatusBadge
import com.example.ui.components.StatusTimelineStepper
import com.example.ui.components.UrgencyPill
import com.example.ui.components.formatTimestampId
import com.example.ui.viewmodel.UiState
import com.example.util.AttachmentPreviewDialog
import com.example.util.AttachmentThumbnailStrip
import com.example.util.LetterAttachmentPhoto
import com.example.util.attachmentPhotos

private enum class HistoryFilter(val label: String) {
    ALL("Semua"),
    LETTERS("Surat"),
    REPORTS("Pengaduan")
}

private sealed interface HistoryEntry {
    val sortMillis: Long
    data class Letter(val item: LetterRequest) : HistoryEntry {
        override val sortMillis: Long = item.createdAt?.toDate()?.time ?: 0L
    }
    data class Report(val item: CitizenReport) : HistoryEntry {
        override val sortMillis: Long = item.createdAt?.toDate()?.time ?: 0L
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RiwayatScreen(
    letterRequestsState: UiState<List<LetterRequest>>,
    citizenReportsState: UiState<List<CitizenReport>>,
    isSubmitting: Boolean,
    onUpdateLetter: (requestId: String, purpose: String?, notes: String?, phone: String, rtRw: String?, onSuccess: () -> Unit) -> Unit,
    onCancelLetter: (requestId: String, reason: String?) -> Unit,
    onDeleteLetter: (requestId: String) -> Unit,
    onCancelReport: (reportId: String) -> Unit,
    onDeleteReport: (reportId: String) -> Unit,
    onNavigateToLetters: () -> Unit,
    onNavigateToReports: () -> Unit
) {
    var filter by rememberSaveable { mutableStateOf(HistoryFilter.ALL) }
    var selectedLetter by remember { mutableStateOf<LetterRequest?>(null) }
    var selectedReport by remember { mutableStateOf<CitizenReport?>(null) }
    var editingLetter by remember { mutableStateOf<LetterRequest?>(null) }
    var previewAttachment by remember { mutableStateOf<LetterAttachmentPhoto?>(null) }

    val isLoading = letterRequestsState is UiState.Loading || citizenReportsState is UiState.Loading
    val errorMsg = (letterRequestsState as? UiState.Error)?.message
        ?: (citizenReportsState as? UiState.Error)?.message

    val letters = (letterRequestsState as? UiState.Success)?.data.orEmpty()
    val reports = (citizenReportsState as? UiState.Success)?.data.orEmpty()

    val entries = remember(filter, letters, reports) {
        val list = buildList {
            if (filter != HistoryFilter.REPORTS) {
                addAll(letters.map { HistoryEntry.Letter(it) })
            }
            if (filter != HistoryFilter.LETTERS) {
                addAll(reports.map { HistoryEntry.Report(it) })
            }
        }
        list.sortedByDescending { it.sortMillis }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Column {
                    Text(
                        text = "Riwayat & Pelacakan",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Ketuk kartu untuk melihat progres status, mengubah catatan, atau membatalkan pengajuan.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        HistoryFilter.entries.forEach { itemFilter ->
                            FilterChip(
                                selected = filter == itemFilter,
                                onClick = { filter = itemFilter },
                                label = { Text(itemFilter.label) },
                                modifier = Modifier.testTag("filter_${itemFilter.name.lowercase()}")
                            )
                        }
                    }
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
                    EmptyHistoryCard(
                        onNavigateToLetters = onNavigateToLetters,
                        onNavigateToReports = onNavigateToReports
                    )
                }
            } else {
                items(
                    items = entries,
                    key = { entry ->
                        when (entry) {
                            is HistoryEntry.Letter -> "L_${entry.item.id}"
                            is HistoryEntry.Report -> "R_${entry.item.id}"
                        }
                    }
                ) { entry ->
                    when (entry) {
                        is HistoryEntry.Letter -> LetterHistoryCard(
                            item = entry.item,
                            onClick = { selectedLetter = entry.item }
                        )
                        is HistoryEntry.Report -> ReportHistoryCard(
                            item = entry.item,
                            onClick = { selectedReport = entry.item }
                        )
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(8.dp)) }
        }
    }

    selectedLetter?.let { item ->
        val status = LetterStatus.fromRaw(item.status)
        val type = LetterType.fromRaw(item.letterType)
        val attachments = remember(
            item.id,
            item.ktpPhotoBase64,
            item.pengantarPhotoBase64,
            item.usahaPhotoBase64,
            item.optionalPhotoBase64
        ) { item.attachmentPhotos() }
        ModalBottomSheet(onDismissRequest = { selectedLetter = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = item.trackingCode,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                    LetterStatusPill(status)
                }
                Text(
                    text = type.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                StatusTimelineStepper(
                    steps = listOf("Diajukan", "Diproses", "Selesai"),
                    currentStepIndex = when (status) {
                        LetterStatus.DIAJUKAN -> 0
                        LetterStatus.DIPROSES -> 1
                        LetterStatus.SELESAI -> 2
                        LetterStatus.DIBATALKAN -> 0
                    },
                    isCancelled = status == LetterStatus.DIBATALKAN
                )
                HorizontalDivider()
                DetailInfoLine("Pemohon", item.applicantName)
                DetailInfoLine("NIK", item.nik)
                if (item.rtRw.isNotBlank()) {
                    DetailInfoLine("RT / RW", item.rtRw)
                }
                DetailInfoLine("No. HP/WA", item.phone)
                if (type.requiresExtendedIdentity) {
                    if (!item.birthPlaceDate.isNullOrBlank()) {
                        DetailInfoLine("Tempat/Tgl. Lahir", item.birthPlaceDate)
                    }
                    if (!item.gender.isNullOrBlank()) {
                        DetailInfoLine("Jenis Kelamin", item.gender)
                    }
                    if (!item.religion.isNullOrBlank()) {
                        DetailInfoLine("Agama", item.religion)
                    }
                    if (!item.maritalStatus.isNullOrBlank()) {
                        DetailInfoLine("Status Perkawinan", item.maritalStatus)
                    }
                    if (!item.occupation.isNullOrBlank()) {
                        DetailInfoLine("Pekerjaan", item.occupation)
                    }
                    if (!item.address.isNullOrBlank()) {
                        DetailInfoLine(
                            if (type == LetterType.DOMISILI) "Alamat Asal (KTP)" else "Alamat",
                            item.address
                        )
                    }
                    if (type == LetterType.DOMISILI) {
                        if (!item.domicileAddress.isNullOrBlank()) {
                            DetailInfoLine("Alamat Domisili", item.domicileAddress)
                        }
                        if (!item.lingkungan.isNullOrBlank()) {
                            DetailInfoLine("Lingkungan", item.lingkungan)
                        }
                    }
                    if (type == LetterType.SKTM) {
                        if (!item.studentName.isNullOrBlank()) {
                            DetailInfoLine("Nama Siswa / Anak", item.studentName)
                        }
                        if (!item.studentNik.isNullOrBlank()) {
                            DetailInfoLine("NIK Siswa", item.studentNik)
                        }
                        if (!item.studentBirthPlaceDate.isNullOrBlank()) {
                            DetailInfoLine("Tempat/Tgl. Lahir Siswa", item.studentBirthPlaceDate)
                        }
                        if (!item.studentGender.isNullOrBlank()) {
                            DetailInfoLine("Jenis Kelamin Siswa", item.studentGender)
                        }
                        if (!item.studentAddress.isNullOrBlank()) {
                            DetailInfoLine("Alamat Siswa", item.studentAddress)
                        }
                    }
                    if (type == LetterType.SKU && !item.businessField.isNullOrBlank()) {
                        DetailInfoLine("Bidang Usaha", item.businessField)
                    }
                }
                if (item.purpose.isNotBlank()) {
                    DetailInfoLine("Keperluan", item.purpose)
                }
                if (!item.letterNumber.isNullOrBlank()) {
                    DetailInfoLine("Nomor Surat", item.letterNumber)
                }
                if (!item.notes.isNullOrBlank()) {
                    DetailInfoLine("Catatan", item.notes)
                }
                if (attachments.isNotEmpty()) {
                    AttachmentThumbnailStrip(
                        attachments = attachments,
                        onPhotoClick = { previewAttachment = it }
                    )
                }
                DetailInfoLine("Diajukan pada", formatTimestampId(item.createdAt))

                if (status == LetterStatus.DIAJUKAN) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                selectedLetter = null
                                editingLetter = item
                            },
                            enabled = !isSubmitting,
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Ubah")
                        }
                        Button(
                            onClick = {
                                onCancelLetter(item.id, "Dibatalkan oleh pemohon")
                                selectedLetter = null
                            },
                            enabled = !isSubmitting,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError
                            ),
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("Batalkan")
                        }
                    }
                }
                if (status == LetterStatus.DIAJUKAN || status == LetterStatus.DIBATALKAN) {
                    TextButton(
                        onClick = {
                            onDeleteLetter(item.id)
                            selectedLetter = null
                        },
                        enabled = !isSubmitting,
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Hapus Riwayat")
                    }
                }
            }
        }
    }

    selectedReport?.let { item ->
        val status = ReportStatus.fromRaw(item.status)
        val category = ReportCategory.fromRaw(item.category)
        val urgency = ReportUrgency.fromRaw(item.urgency)
        ModalBottomSheet(onDismissRequest = { selectedReport = null }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = item.ticketCode,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.secondary,
                        fontWeight = FontWeight.Bold
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        UrgencyPill(urgency)
                        ReportStatusPill(status)
                    }
                }
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface
                )
                StatusTimelineStepper(
                    steps = listOf("Terkirim", "Ditindaklanjuti", "Selesai"),
                    currentStepIndex = when (status) {
                        ReportStatus.TERKIRIM -> 0
                        ReportStatus.DITINDAKLANJUTI -> 1
                        ReportStatus.SELESAI -> 2
                        ReportStatus.DIBATALKAN -> 0
                    },
                    isCancelled = status == ReportStatus.DIBATALKAN
                )
                HorizontalDivider()
                DetailInfoLine("Kategori", category.label)
                DetailInfoLine("Lokasi", item.location)
                DetailInfoLine("Deskripsi", item.description)
                if (!item.adminNotes.isNullOrBlank()) {
                    DetailInfoLine("Tanggapan Petugas", item.adminNotes)
                }
                DetailInfoLine("Dikirim pada", formatTimestampId(item.createdAt))

                if (status == ReportStatus.TERKIRIM) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Button(
                        onClick = {
                            onCancelReport(item.id)
                            selectedReport = null
                        },
                        enabled = !isSubmitting,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Batalkan Laporan")
                    }
                }
                if (status == ReportStatus.TERKIRIM || status == ReportStatus.DIBATALKAN) {
                    TextButton(
                        onClick = {
                            onDeleteReport(item.id)
                            selectedReport = null
                        },
                        enabled = !isSubmitting,
                        modifier = Modifier.align(Alignment.End)
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Hapus Riwayat")
                    }
                }
            }
        }
    }

    editingLetter?.let { target ->
        var editPurpose by remember(target.id) { mutableStateOf(target.purpose) }
        var editPhone by remember(target.id) { mutableStateOf(target.phone) }
        var editError by remember { mutableStateOf<String?>(null) }

        AlertDialog(
            onDismissRequest = { editingLetter = null },
            title = { Text("Perbarui Pengajuan") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = editPhone,
                        onValueChange = { editPhone = it.take(25); editError = null },
                        label = { Text("Nomor WhatsApp/HP") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = editPurpose,
                        onValueChange = { editPurpose = it.take(500); editError = null },
                        label = { Text("Keperluan Pengajuan Surat (Tujuan)") },
                        placeholder = { Text("Contoh: Bank BJB, BRI unit Mekarsari, FIF Banjar") },
                        supportingText = {
                            Text("Pada surat otomatis tertulis: \"Melengkapi Persyaratan Administrasi ke ...\"")
                        },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                    if (editError != null) {
                        Text(
                            text = editError ?: "",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (editPhone.trim().length < 6) {
                            editError = "Nomor HP minimal 6 karakter."
                        } else if (editPurpose.trim().length < 2) {
                            editError = "Keperluan / tujuan surat minimal 2 karakter."
                        } else {
                            onUpdateLetter(
                                target.id,
                                editPurpose.trim(),
                                null,
                                editPhone.trim(),
                                null
                            ) {
                                editingLetter = null
                            }
                        }
                    },
                    enabled = !isSubmitting
                ) {
                    Text("Simpan")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingLetter = null }) {
                    Text("Batal")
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
}

@Composable
private fun LetterHistoryCard(
    item: LetterRequest,
    onClick: () -> Unit
) {
    val type = LetterType.fromRaw(item.letterType)
    val status = LetterStatus.fromRaw(item.status)
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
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
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.Bold
                    )
                }
                LetterStatusPill(status)
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = type.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            val cardSummary = item.businessField?.takeIf { it.isNotBlank() }?.let { "Usaha: $it" }
                ?: item.studentName?.takeIf { it.isNotBlank() }?.let { "Siswa: $it" }
                ?: item.lingkungan?.takeIf { it.isNotBlank() }?.let { "Lingkungan $it" }
                ?: item.purpose.takeIf { it.isNotBlank() }
                ?: "Pemohon: ${item.applicantName}"
            Text(
                text = cardSummary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = if (item.rtRw.isNotBlank()) {
                    "${item.rtRw} • ${formatTimestampId(item.createdAt)}"
                } else {
                    formatTimestampId(item.createdAt)
                },
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun ReportHistoryCard(
    item: CitizenReport,
    onClick: () -> Unit
) {
    val category = ReportCategory.fromRaw(item.category)
    val status = ReportStatus.fromRaw(item.status)
    val urgency = ReportUrgency.fromRaw(item.urgency)
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onClick)
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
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
                        style = MaterialTheme.typography.labelMedium,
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
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(4.dp))
            StatusBadge(
                label = category.label,
                backgroundColor = MaterialTheme.colorScheme.surfaceContainerHigh,
                textColor = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = "${item.location} • ${formatTimestampId(item.createdAt)}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun EmptyHistoryCard(
    onNavigateToLetters: () -> Unit,
    onNavigateToReports: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(24.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Image(
                painter = painterResource(id = R.drawable.img_empty_riwayat_1797262992205),
                contentDescription = "Ilustrasi belum ada riwayat layanan",
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .size(160.dp)
                    .clip(RoundedCornerShape(24.dp))
            )
            Spacer(modifier = Modifier.height(16.dp))
            Text(
                text = "Belum Ada Pengajuan atau Laporan",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Semua pengajuan surat dan laporan warga Anda akan muncul di sini beserta status tindak lanjutnya.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Button(onClick = onNavigateToLetters) {
                    Text("Ajukan Surat")
                }
                OutlinedButton(onClick = onNavigateToReports) {
                    Text("Buat Laporan")
                }
            }
        }
    }
}

@Composable
private fun DetailInfoLine(label: String, value: String) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}
