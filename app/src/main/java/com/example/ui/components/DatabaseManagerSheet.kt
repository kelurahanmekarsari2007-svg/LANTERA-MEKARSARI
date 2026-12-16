package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Assignment
import androidx.compose.material.icons.rounded.Badge
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Storage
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
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.data.model.CitizenProfile
import com.example.data.model.CitizenReport
import com.example.data.model.LetterRequest
import com.example.data.model.LetterStatus
import com.example.data.model.LetterType
import com.example.data.model.OfficialSigner
import com.example.data.model.ReportCategory
import com.example.data.model.ReportStatus
import com.example.data.model.ReportUrgency
import com.example.data.repository.PbbReceivableRecord
import com.example.data.repository.PbbReceivableStore
import com.example.ui.viewmodel.UiState
import com.example.util.DatabasePdfPrinter
import com.example.util.LetterPdfPrinter
import kotlinx.coroutines.launch

enum class DatabaseSectionTab(val label: String, val icon: ImageVector) {
    SURAT("Surat", Icons.Rounded.Assignment),
    PENGADUAN("Pengaduan", Icons.Rounded.Campaign),
    PBB("Piutang PBB", Icons.Rounded.ReceiptLong),
    BIODATA("Biodata", Icons.Rounded.Badge)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DatabaseManagerSheet(
    initialTab: DatabaseSectionTab = DatabaseSectionTab.SURAT,
    userName: String,
    userEmail: String,
    isStaffAccount: Boolean,
    profileState: UiState<CitizenProfile?>,
    lettersState: UiState<List<LetterRequest>>,
    reportsState: UiState<List<CitizenReport>>,
    isSubmitting: Boolean,
    onUpdateLetterRecord: (
        requestId: String,
        letterType: LetterType,
        applicantName: String,
        nik: String,
        rtRw: String,
        phone: String,
        purpose: String,
        notes: String?,
        birthPlaceDate: String?,
        gender: String?,
        religion: String?,
        maritalStatus: String?,
        occupation: String?,
        address: String?,
        domicileAddress: String?,
        lingkungan: String?,
        studentName: String?,
        studentNik: String?,
        studentBirthPlaceDate: String?,
        studentGender: String?,
        studentAddress: String?,
        businessField: String?,
        letterNumber: String?,
        signer: OfficialSigner?,
        status: LetterStatus?,
        onSuccess: () -> Unit
    ) -> Unit,
    onDeleteLetterRecord: (requestId: String) -> Unit,
    onUpdateReportRecord: (
        reportId: String,
        category: ReportCategory,
        title: String,
        location: String,
        description: String,
        urgency: ReportUrgency,
        status: ReportStatus?,
        adminNotes: String?,
        onSuccess: () -> Unit
    ) -> Unit,
    onDeleteReportRecord: (reportId: String) -> Unit,
    onSaveProfile: (
        fullName: String,
        nik: String,
        rtRw: String,
        address: String,
        phone: String,
        hasExistingProfile: Boolean,
        onSuccess: () -> Unit
    ) -> Unit,
    onNotifyActivity: (title: String, message: String, isError: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    var selectedTab by rememberSaveable { mutableStateOf(initialTab) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var selectedPbbBlock by rememberSaveable { mutableStateOf<String?>(null) }
    var isExportingPdf by remember { mutableStateOf(false) }

    var pbbRecords by remember { mutableStateOf<List<PbbReceivableRecord>>(emptyList()) }
    var isLoadingPbb by remember { mutableStateOf(true) }
    var hasPbbCustomEdits by remember { mutableStateOf(false) }
    val pbbVersion by PbbReceivableStore.dataVersion.collectAsStateWithLifecycle()

    LaunchedEffect(context, pbbVersion) {
        pbbRecords = PbbReceivableStore.loadRecords(context)
        hasPbbCustomEdits = PbbReceivableStore.hasCustomEdits(context)
        isLoadingPbb = false
    }

    val letters = (lettersState as? UiState.Success)?.data.orEmpty()
    val reports = (reportsState as? UiState.Success)?.data.orEmpty()
    val profile = (profileState as? UiState.Success)?.data

    val filteredLetters = remember(letters, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) letters
        else letters.filter {
            it.applicantName.contains(q, ignoreCase = true) ||
                it.nik.contains(q, ignoreCase = true) ||
                it.trackingCode.contains(q, ignoreCase = true) ||
                LetterType.fromRaw(it.letterType).title.contains(q, ignoreCase = true) ||
                it.purpose.contains(q, ignoreCase = true) ||
                it.letterNumber.orEmpty().contains(q, ignoreCase = true)
        }
    }

    val filteredReports = remember(reports, searchQuery) {
        val q = searchQuery.trim()
        if (q.isEmpty()) reports
        else reports.filter {
            it.title.contains(q, ignoreCase = true) ||
                it.ticketCode.contains(q, ignoreCase = true) ||
                it.location.contains(q, ignoreCase = true) ||
                ReportCategory.fromRaw(it.category).label.contains(q, ignoreCase = true)
        }
    }

    val pbbBlocks = remember(pbbRecords) {
        pbbRecords.map { it.blockCode }.filter { it.isNotBlank() }.distinct().sorted()
    }
    val filteredPbb = remember(pbbRecords, searchQuery, selectedPbbBlock) {
        PbbReceivableStore.filterRecords(pbbRecords, searchQuery, selectedPbbBlock)
    }

    // Dialog states
    var editingLetter by remember { mutableStateOf<LetterRequest?>(null) }
    var deletingLetter by remember { mutableStateOf<LetterRequest?>(null) }
    var editingReport by remember { mutableStateOf<CitizenReport?>(null) }
    var deletingReport by remember { mutableStateOf<CitizenReport?>(null) }
    var editingPbb by remember { mutableStateOf<PbbReceivableRecord?>(null) }
    var addingPbb by remember { mutableStateOf(false) }
    var deletingPbb by remember { mutableStateOf<PbbReceivableRecord?>(null) }
    var confirmResetPbb by remember { mutableStateOf(false) }
    var editingProfile by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.94f)
        ) {
            // Sheet Top Header
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Storage,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Pengaturan Database",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (isStaffAccount) {
                                "Mode Petugas • Edit & cetak seluruh database LANTERA"
                            } else {
                                "Edit & cetak database pribadi serta Piutang PBB 2026"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("close_database_manager_button")
                    ) {
                        Text("Tutup")
                    }
                }

                // Section Chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DatabaseSectionTab.entries.forEach { tab ->
                        val countLabel = when (tab) {
                            DatabaseSectionTab.SURAT -> " (${letters.size})"
                            DatabaseSectionTab.PENGADUAN -> " (${reports.size})"
                            DatabaseSectionTab.PBB -> " (${pbbRecords.size})"
                            DatabaseSectionTab.BIODATA -> ""
                        }
                        FilterChip(
                            selected = selectedTab == tab,
                            onClick = {
                                selectedTab = tab
                                searchQuery = ""
                                selectedPbbBlock = null
                            },
                            leadingIcon = {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                            },
                            label = { Text("${tab.label}$countLabel") },
                            modifier = Modifier.testTag("db_tab_${tab.name.lowercase()}")
                        )
                    }
                }

                if (selectedTab != DatabaseSectionTab.BIODATA) {
                    OutlinedTextField(
                        value = searchQuery,
                        onValueChange = { searchQuery = it },
                        placeholder = {
                            Text(
                                when (selectedTab) {
                                    DatabaseSectionTab.SURAT -> "Cari nama, NIK, kode lacak, atau nomor surat..."
                                    DatabaseSectionTab.PENGADUAN -> "Cari judul, kode tiket, atau lokasi..."
                                    DatabaseSectionTab.PBB -> "Cari Nama Wajib Pajak, NOP, atau nomor..."
                                    DatabaseSectionTab.BIODATA -> ""
                                }
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Rounded.Search, contentDescription = "Cari database")
                        },
                        trailingIcon = {
                            if (searchQuery.isNotEmpty()) {
                                IconButton(onClick = { searchQuery = "" }) {
                                    Icon(Icons.Rounded.Close, contentDescription = "Hapus pencarian")
                                }
                            }
                        },
                        singleLine = true,
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("db_search_input")
                    )
                }

                if (selectedTab == DatabaseSectionTab.PBB && pbbBlocks.isNotEmpty()) {
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        item {
                            FilterChip(
                                selected = selectedPbbBlock == null,
                                onClick = { selectedPbbBlock = null },
                                label = { Text("Semua Blok") }
                            )
                        }
                        items(pbbBlocks) { block ->
                            FilterChip(
                                selected = selectedPbbBlock == block,
                                onClick = {
                                    selectedPbbBlock = if (selectedPbbBlock == block) null else block
                                },
                                label = { Text("Blok $block") }
                            )
                        }
                    }
                }

                // Print / Add Toolbar
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            val ok = when (selectedTab) {
                                DatabaseSectionTab.SURAT ->
                                    DatabasePdfPrinter.printLetterTable(context, filteredLetters)
                                DatabaseSectionTab.PENGADUAN ->
                                    DatabasePdfPrinter.printReportTable(context, filteredReports)
                                DatabaseSectionTab.PBB -> {
                                    val filterDesc = selectedPbbBlock?.let { "Blok $it" } ?: "Semua Blok Mekarsari"
                                    DatabasePdfPrinter.printPbbTable(context, filteredPbb, filterDesc)
                                }
                                DatabaseSectionTab.BIODATA ->
                                    DatabasePdfPrinter.printCitizenProfile(context, profile, userName, userEmail)
                            }
                            if (ok) {
                                onNotifyActivity(
                                    "Mencetak Database ${selectedTab.label}",
                                    "Dokumen cetak database ${selectedTab.label} disiapkan melalui sistem cetak Android.",
                                    false
                                )
                            } else {
                                onNotifyActivity(
                                    "Layanan Cetak Tidak Tersedia",
                                    "Perangkat tidak mendukung layanan cetak langsung.",
                                    true
                                )
                            }
                        },
                        enabled = !isExportingPdf,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("db_print_all_button")
                    ) {
                        Icon(Icons.Rounded.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (selectedTab == DatabaseSectionTab.BIODATA) "Cetak Biodata" else "Cetak Tabel",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            if (isExportingPdf) return@OutlinedButton
                            scope.launch {
                                isExportingPdf = true
                                val res = when (selectedTab) {
                                    DatabaseSectionTab.SURAT ->
                                        DatabasePdfPrinter.shareLetterTablePdf(context, filteredLetters)
                                    DatabaseSectionTab.PENGADUAN ->
                                        DatabasePdfPrinter.shareReportTablePdf(context, filteredReports)
                                    DatabaseSectionTab.PBB -> {
                                        val filterDesc = selectedPbbBlock?.let { "Blok $it" } ?: "Semua Blok Mekarsari"
                                        DatabasePdfPrinter.sharePbbTablePdf(context, filteredPbb, filterDesc)
                                    }
                                    DatabaseSectionTab.BIODATA ->
                                        DatabasePdfPrinter.shareCitizenProfilePdf(context, profile, userName, userEmail)
                                }
                                isExportingPdf = false
                                res.onSuccess {
                                    onNotifyActivity(
                                        "PDF Database Siap",
                                        "File PDF database ${selectedTab.label} siap disimpan atau dibagikan.",
                                        false
                                    )
                                }.onFailure { err ->
                                    onNotifyActivity(
                                        "Gagal Membuat PDF",
                                        err.localizedMessage ?: "Gagal mengekspor database ke PDF.",
                                        true
                                    )
                                }
                            }
                        },
                        enabled = !isExportingPdf,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("db_share_all_button")
                    ) {
                        Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Simpan / PDF", maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                }

                if (selectedTab == DatabaseSectionTab.PBB) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedButton(
                            onClick = { addingPbb = true },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("pbb_db_add_button")
                        ) {
                            Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Tambah PBB")
                        }
                        if (hasPbbCustomEdits) {
                            OutlinedButton(
                                onClick = { confirmResetPbb = true },
                                colors = ButtonDefaults.outlinedButtonColors(
                                    contentColor = MaterialTheme.colorScheme.error
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.height(48.dp)
                            ) {
                                Icon(Icons.Rounded.RestartAlt, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Reset Asli")
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))
            HorizontalDivider()

            // Tab Body
            when (selectedTab) {
                DatabaseSectionTab.SURAT -> {
                    when {
                        lettersState is UiState.Loading -> LoadingCenter(Modifier.weight(1f))
                        filteredLetters.isEmpty() -> EmptyDbNotice(
                            "Belum ada data permohonan surat yang cocok.",
                            Modifier.weight(1f)
                        )
                        else -> LazyColumn(
                            modifier = Modifier.fillMaxWidth().weight(1f).testTag("db_letter_list"),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(filteredLetters, key = { it.id }) { item ->
                                DatabaseLetterItemCard(
                                    item = item,
                                    isAdmin = isStaffAccount,
                                    onEdit = { editingLetter = item },
                                    onPrint = {
                                        val ok = LetterPdfPrinter.printLetter(context, item)
                                        onNotifyActivity(
                                            if (ok) "Mencetak Surat Resmi" else "Gagal Mencetak",
                                            if (ok) "Surat ${item.trackingCode} disiapkan untuk dicetak." else "Layanan cetak tidak tersedia.",
                                            !ok
                                        )
                                    },
                                    onDelete = { deletingLetter = item }
                                )
                            }
                        }
                    }
                }

                DatabaseSectionTab.PENGADUAN -> {
                    when {
                        reportsState is UiState.Loading -> LoadingCenter(Modifier.weight(1f))
                        filteredReports.isEmpty() -> EmptyDbNotice(
                            "Belum ada data pengaduan warga yang cocok.",
                            Modifier.weight(1f)
                        )
                        else -> LazyColumn(
                            modifier = Modifier.fillMaxWidth().weight(1f).testTag("db_report_list"),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(filteredReports, key = { it.id }) { item ->
                                DatabaseReportItemCard(
                                    item = item,
                                    isAdmin = isStaffAccount,
                                    onEdit = { editingReport = item },
                                    onPrint = {
                                        val ok = DatabasePdfPrinter.printSingleReport(context, item)
                                        onNotifyActivity(
                                            if (ok) "Mencetak Laporan" else "Gagal Mencetak",
                                            if (ok) "Laporan ${item.ticketCode} disiapkan untuk dicetak." else "Layanan cetak tidak tersedia.",
                                            !ok
                                        )
                                    },
                                    onDelete = { deletingReport = item }
                                )
                            }
                        }
                    }
                }

                DatabaseSectionTab.PBB -> {
                    when {
                        isLoadingPbb -> LoadingCenter(Modifier.weight(1f))
                        filteredPbb.isEmpty() -> EmptyDbNotice(
                            "Tidak ada data Piutang PBB yang cocok.",
                            Modifier.weight(1f)
                        )
                        else -> LazyColumn(
                            modifier = Modifier.fillMaxWidth().weight(1f).testTag("db_pbb_list"),
                            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            items(filteredPbb, key = { it.no }) { rec ->
                                DatabasePbbItemCard(
                                    record = rec,
                                    onEdit = { editingPbb = rec },
                                    onPrint = {
                                        val ok = DatabasePdfPrinter.printSinglePbbRecord(context, rec)
                                        onNotifyActivity(
                                            if (ok) "Mencetak Data PBB" else "Gagal Mencetak",
                                            if (ok) "Data PBB No. ${rec.no} (${rec.taxpayerName}) disiapkan untuk dicetak." else "Layanan cetak tidak tersedia.",
                                            !ok
                                        )
                                    },
                                    onDelete = { deletingPbb = rec }
                                )
                            }
                        }
                    }
                }

                DatabaseSectionTab.BIODATA -> {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().weight(1f).testTag("db_biodata_view"),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        item {
                            DatabaseBiodataCard(
                                profile = profile,
                                userName = userName,
                                userEmail = userEmail,
                                onEdit = { editingProfile = true },
                                onPrint = {
                                    val ok = DatabasePdfPrinter.printCitizenProfile(
                                        context,
                                        profile,
                                        userName,
                                        userEmail
                                    )
                                    onNotifyActivity(
                                        if (ok) "Mencetak Biodata" else "Gagal Mencetak",
                                        if (ok) "Kartu biodata warga disiapkan untuk dicetak." else "Layanan cetak tidak tersedia.",
                                        !ok
                                    )
                                }
                            )
                        }
                    }
                }
            }
        }
    }

    // ---- EDIT / DELETE DIALOGS ----

    editingLetter?.let { item ->
        EditLetterDatabaseDialog(
            letter = item,
            isAdmin = isStaffAccount,
            isSubmitting = isSubmitting,
            onDismiss = { editingLetter = null },
            onSave = { applicantName, nik, rtRw, phone, purpose, notes,
                       birthPlaceDate, gender, religion, maritalStatus, occupation,
                       address, domicileAddress, lingkungan,
                       studentName, studentNik, studentBirth, studentGender, studentAddress,
                       businessField, letterNumber, signer, status ->
                onUpdateLetterRecord(
                    item.id,
                    LetterType.fromRaw(item.letterType),
                    applicantName,
                    nik,
                    rtRw,
                    phone,
                    purpose,
                    notes,
                    birthPlaceDate,
                    gender,
                    religion,
                    maritalStatus,
                    occupation,
                    address,
                    domicileAddress,
                    lingkungan,
                    studentName,
                    studentNik,
                    studentBirth,
                    studentGender,
                    studentAddress,
                    businessField,
                    letterNumber,
                    signer,
                    status
                ) {
                    editingLetter = null
                }
            }
        )
    }

    deletingLetter?.let { target ->
        ConfirmDeleteDialog(
            title = "Hapus Data Surat?",
            message = "Hapus permanen data ${target.trackingCode} atas nama ${target.applicantName} dari database?",
            onConfirm = {
                onDeleteLetterRecord(target.id)
                deletingLetter = null
            },
            onDismiss = { deletingLetter = null }
        )
    }

    editingReport?.let { item ->
        EditReportDatabaseDialog(
            report = item,
            isAdmin = isStaffAccount,
            isSubmitting = isSubmitting,
            onDismiss = { editingReport = null },
            onSave = { category, title, location, description, urgency, status, adminNotes ->
                onUpdateReportRecord(
                    item.id,
                    category,
                    title,
                    location,
                    description,
                    urgency,
                    status,
                    adminNotes
                ) {
                    editingReport = null
                }
            }
        )
    }

    deletingReport?.let { target ->
        ConfirmDeleteDialog(
            title = "Hapus Data Pengaduan?",
            message = "Hapus permanen tiket ${target.ticketCode} (${target.title}) dari database?",
            onConfirm = {
                onDeleteReportRecord(target.id)
                deletingReport = null
            },
            onDismiss = { deletingReport = null }
        )
    }

    if (addingPbb || editingPbb != null) {
        EditPbbRecordDialog(
            existingRecord = editingPbb,
            onDismiss = {
                addingPbb = false
                editingPbb = null
            },
            onSave = { nop, taxYear, taxpayerName, spptCount ->
                val targetNo = editingPbb?.no
                scope.launch {
                    PbbReceivableStore.upsertRecord(
                        context = context,
                        nop = nop,
                        taxYear = taxYear,
                        taxpayerName = taxpayerName,
                        spptCount = spptCount,
                        editingNo = targetNo
                    ).onSuccess { saved ->
                        onNotifyActivity(
                            if (targetNo == null) "Data PBB Ditambahkan" else "Data PBB Diperbarui",
                            "No. ${saved.no} — ${saved.taxpayerName} (${saved.nop}) tersimpan.",
                            false
                        )
                        addingPbb = false
                        editingPbb = null
                    }.onFailure { err ->
                        onNotifyActivity(
                            "Gagal Menyimpan Data PBB",
                            err.localizedMessage ?: "Periksa kembali isian data PBB.",
                            true
                        )
                    }
                }
            }
        )
    }

    deletingPbb?.let { target ->
        ConfirmDeleteDialog(
            title = "Hapus Data PBB?",
            message = "Hapus data PBB No. ${target.no} (${target.taxpayerName} • ${target.nop}) dari database lokal?",
            onConfirm = {
                scope.launch {
                    PbbReceivableStore.deleteRecord(context, target.no)
                        .onSuccess {
                            onNotifyActivity(
                                "Data PBB Dihapus",
                                "Data PBB No. ${target.no} (${target.taxpayerName}) dihapus.",
                                false
                            )
                        }
                        .onFailure { err ->
                            onNotifyActivity(
                                "Gagal Menghapus Data PBB",
                                err.localizedMessage ?: "Gagal menghapus baris data PBB.",
                                true
                            )
                        }
                    deletingPbb = null
                }
            },
            onDismiss = { deletingPbb = null }
        )
    }

    if (confirmResetPbb) {
        ConfirmDeleteDialog(
            title = "Kembalikan Data Awal PBB 2026?",
            message = "Semua perubahan lokal pada database Piutang PBB akan direset ke 1.318 data asli Kelurahan Mekarsari 2026.",
            confirmLabel = "Reset Data",
            onConfirm = {
                scope.launch {
                    PbbReceivableStore.resetToBundledDefault(context)
                        .onSuccess {
                            onNotifyActivity(
                                "Database PBB Direset",
                                "Data Piutang PBB kembali ke 1.318 catatan resmi tahun 2026.",
                                false
                            )
                        }
                    confirmResetPbb = false
                }
            },
            onDismiss = { confirmResetPbb = false }
        )
    }

    if (editingProfile) {
        EditProfileDatabaseDialog(
            currentProfile = profile,
            defaultUserName = userName,
            isSubmitting = isSubmitting,
            onDismiss = { editingProfile = false },
            onSave = { cleanName, cleanNik, cleanRtRw, cleanAddr, cleanPhone ->
                onSaveProfile(
                    cleanName,
                    cleanNik,
                    cleanRtRw,
                    cleanAddr,
                    cleanPhone,
                    profile != null
                ) {
                    editingProfile = false
                }
            }
        )
    }
}

@Composable
private fun DatabaseLetterItemCard(
    item: LetterRequest,
    isAdmin: Boolean,
    onEdit: () -> Unit,
    onPrint: () -> Unit,
    onDelete: () -> Unit
) {
    val type = LetterType.fromRaw(item.letterType)
    val status = LetterStatus.fromRaw(item.status)
    val canEdit = isAdmin || item.status == LetterStatus.DIAJUKAN.name
    val canDelete = isAdmin || item.status == LetterStatus.DIAJUKAN.name || item.status == LetterStatus.DIBATALKAN.name

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${item.trackingCode} • ${type.shortCode}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                LetterStatusPill(status)
            }
            Text(
                text = item.applicantName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "NIK: ${item.nik} • ${item.purpose}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!item.letterNumber.isNullOrBlank()) {
                Text(
                    text = "No. Surat: ${item.letterNumber}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            HorizontalDivider()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onEdit,
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (canEdit) "Edit" else "Lihat")
                }
                Button(
                    onClick = onPrint,
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Icon(Icons.Rounded.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Print")
                }
                if (canDelete) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = "Hapus data surat ${item.trackingCode}",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DatabaseReportItemCard(
    item: CitizenReport,
    isAdmin: Boolean,
    onEdit: () -> Unit,
    onPrint: () -> Unit,
    onDelete: () -> Unit
) {
    val category = ReportCategory.fromRaw(item.category)
    val status = ReportStatus.fromRaw(item.status)
    val canEdit = isAdmin || item.status == ReportStatus.TERKIRIM.name
    val canDelete = isAdmin || item.status == ReportStatus.TERKIRIM.name || item.status == ReportStatus.DIBATALKAN.name

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${item.ticketCode} • ${category.label}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.secondary,
                    fontWeight = FontWeight.Bold
                )
                ReportStatusPill(status)
            }
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Lokasi: ${item.location}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            HorizontalDivider()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onEdit,
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (canEdit) "Edit" else "Lihat")
                }
                Button(
                    onClick = onPrint,
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Icon(Icons.Rounded.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Print")
                }
                if (canDelete) {
                    IconButton(
                        onClick = onDelete,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = "Hapus laporan ${item.ticketCode}",
                            tint = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun DatabasePbbItemCard(
    record: PbbReceivableRecord,
    onEdit: () -> Unit,
    onPrint: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "No. ${record.no}" + if (record.blockCode.isNotBlank()) " • Blok ${record.blockCode}" else "",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                StatusBadge(
                    label = "${record.taxYear} • ${record.spptCount} SPPT",
                    backgroundColor = MaterialTheme.colorScheme.secondaryContainer,
                    textColor = MaterialTheme.colorScheme.onSecondaryContainer
                )
            }
            Text(
                text = record.taxpayerName,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = record.nop,
                style = MaterialTheme.typography.bodySmall,
                fontFamily = FontFamily.Monospace,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            HorizontalDivider()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onEdit,
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Edit")
                }
                Button(
                    onClick = onPrint,
                    modifier = Modifier.weight(1f).height(48.dp)
                ) {
                    Icon(Icons.Rounded.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Print")
                }
                IconButton(
                    onClick = onDelete,
                    modifier = Modifier.size(48.dp)
                ) {
                    Icon(
                        Icons.Rounded.DeleteOutline,
                        contentDescription = "Hapus data PBB No. ${record.no}",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
private fun DatabaseBiodataCard(
    profile: CitizenProfile?,
    userName: String,
    userEmail: String,
    onEdit: () -> Unit,
    onPrint: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLowest),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Rekord Biodata Warga (Firestore)",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            HorizontalDivider()
            BiodataRow("Nama Lengkap", profile?.fullName?.takeIf { it.isNotBlank() } ?: userName.ifBlank { "-" })
            BiodataRow("Email Google", userEmail.ifBlank { "-" })
            BiodataRow("NIK", profile?.nik?.takeIf { it.isNotBlank() } ?: "-")
            BiodataRow("RT / RW", profile?.rtRw?.takeIf { it.isNotBlank() } ?: "-")
            BiodataRow("Alamat", profile?.address?.takeIf { it.isNotBlank() } ?: "-")
            BiodataRow("No. HP/WA", profile?.phone?.takeIf { it.isNotBlank() } ?: "-")
            BiodataRow("Pembaruan Terakhir", formatTimestampId(profile?.updatedAt))
            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onEdit,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("db_edit_biodata_button")
                ) {
                    Icon(Icons.Rounded.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Edit Biodata")
                }
                Button(
                    onClick = onPrint,
                    modifier = Modifier.weight(1f).height(48.dp).testTag("db_print_biodata_button")
                ) {
                    Icon(Icons.Rounded.Print, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Print Biodata")
                }
            }
        }
    }
}

@Composable
private fun BiodataRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(120.dp)
        )
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun ConfirmDeleteDialog(
    title: String,
    message: String,
    confirmLabel: String = "Hapus",
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(message) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
            ) {
                Text(confirmLabel)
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
private fun LoadingCenter(modifier: Modifier = Modifier) {
    Box(modifier = modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        CircularProgressIndicator()
    }
}

@Composable
private fun EmptyDbNotice(message: String, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.fillMaxWidth().padding(28.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
