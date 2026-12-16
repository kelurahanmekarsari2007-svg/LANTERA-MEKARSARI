package com.example.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.CitizenProfile
import com.example.data.model.CitizenReport
import com.example.data.model.LetterRequest
import com.example.data.model.LetterStatus
import com.example.data.model.LetterType
import com.example.data.model.MekarsariDirectoryData
import com.example.data.model.OfficialSigner
import com.example.data.model.ReportCategory
import com.example.data.model.ReportStatus
import com.example.data.model.ReportUrgency
import com.example.data.repository.PbbReceivableRecord
import com.example.util.LetterPdfPrinter

@Composable
fun EditLetterDatabaseDialog(
    letter: LetterRequest,
    isAdmin: Boolean,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSave: (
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
        status: LetterStatus?
    ) -> Unit
) {
    val letterType = LetterType.fromRaw(letter.letterType)
    val canEdit = isAdmin || letter.status == LetterStatus.DIAJUKAN.name

    var applicantName by remember(letter.id) { mutableStateOf(letter.applicantName) }
    var nik by remember(letter.id) { mutableStateOf(letter.nik) }
    var rtRw by remember(letter.id) { mutableStateOf(letter.rtRw) }
    var phone by remember(letter.id) { mutableStateOf(letter.phone) }
    var purpose by remember(letter.id) { mutableStateOf(letter.purpose) }
    var notes by remember(letter.id) { mutableStateOf(letter.notes.orEmpty()) }

    var birthPlaceDate by remember(letter.id) { mutableStateOf(letter.birthPlaceDate.orEmpty()) }
    var gender by remember(letter.id) {
        mutableStateOf(letter.gender?.takeIf { it.isNotBlank() } ?: MekarsariDirectoryData.genderOptions.first())
    }
    var religion by remember(letter.id) {
        mutableStateOf(letter.religion?.takeIf { it.isNotBlank() } ?: MekarsariDirectoryData.religionOptions.first())
    }
    var maritalStatus by remember(letter.id) {
        mutableStateOf(letter.maritalStatus?.takeIf { it.isNotBlank() } ?: MekarsariDirectoryData.maritalStatusOptions.first())
    }
    var occupation by remember(letter.id) { mutableStateOf(letter.occupation.orEmpty()) }
    var address by remember(letter.id) { mutableStateOf(letter.address.orEmpty()) }
    var domicileAddress by remember(letter.id) { mutableStateOf(letter.domicileAddress.orEmpty()) }
    var lingkungan by remember(letter.id) { mutableStateOf(letter.lingkungan.orEmpty()) }

    var studentName by remember(letter.id) { mutableStateOf(letter.studentName.orEmpty()) }
    var studentNik by remember(letter.id) { mutableStateOf(letter.studentNik.orEmpty()) }
    var studentBirth by remember(letter.id) { mutableStateOf(letter.studentBirthPlaceDate.orEmpty()) }
    var studentGender by remember(letter.id) {
        mutableStateOf(letter.studentGender?.takeIf { it.isNotBlank() } ?: MekarsariDirectoryData.genderOptions.first())
    }
    var studentAddress by remember(letter.id) { mutableStateOf(letter.studentAddress.orEmpty()) }
    var businessField by remember(letter.id) { mutableStateOf(letter.businessField.orEmpty()) }

    var letterNumber by remember(letter.id) {
        mutableStateOf(
            letter.letterNumber?.takeIf { it.isNotBlank() }
                ?: LetterPdfPrinter.defaultLetterNumberTemplate(letterType)
        )
    }
    var signer by remember(letter.id) { mutableStateOf(OfficialSigner.fromRaw(letter.signerRole)) }
    var status by remember(letter.id) { mutableStateOf(LetterStatus.fromRaw(letter.status)) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Edit Data Surat")
                Text(
                    text = "${letter.trackingCode} • ${letterType.shortCode}",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!canEdit) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Pengajuan berstatus ${status.label} sudah dikunci untuk edit warga. Anda masih dapat mencetak atau membagikan PDF.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                OutlinedTextField(
                    value = applicantName,
                    onValueChange = { applicantName = it.take(100); errorMsg = null },
                    label = { Text("Nama Pemohon") },
                    enabled = canEdit,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_letter_name_input")
                )
                OutlinedTextField(
                    value = nik,
                    onValueChange = { nik = it.filter(Char::isDigit).take(16); errorMsg = null },
                    label = { Text("NIK (16 Digit)") },
                    enabled = canEdit,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = rtRw,
                        onValueChange = { rtRw = it.take(30); errorMsg = null },
                        label = { Text("RT / RW") },
                        enabled = canEdit,
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it.take(25); errorMsg = null },
                        label = { Text("No. HP/WA") },
                        enabled = canEdit,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }

                if (letterType.requiresExtendedIdentity) {
                    HorizontalDivider()
                    Text(
                        text = "Identitas Pada Surat",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    OutlinedTextField(
                        value = birthPlaceDate,
                        onValueChange = { birthPlaceDate = it.take(80); errorMsg = null },
                        label = { Text("Tempat / Tgl. Lahir") },
                        enabled = canEdit,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = gender,
                        onValueChange = { gender = it.take(25); errorMsg = null },
                        label = { Text("Jenis Kelamin") },
                        enabled = canEdit,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = religion,
                            onValueChange = { religion = it.take(30); errorMsg = null },
                            label = { Text("Agama") },
                            enabled = canEdit,
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = maritalStatus,
                            onValueChange = { maritalStatus = it.take(30); errorMsg = null },
                            label = { Text("Status Perkawinan") },
                            enabled = canEdit,
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    OutlinedTextField(
                        value = occupation,
                        onValueChange = { occupation = it.take(80); errorMsg = null },
                        label = { Text("Pekerjaan") },
                        enabled = canEdit,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = address,
                        onValueChange = { address = it.take(200); errorMsg = null },
                        label = { Text(if (letterType == LetterType.DOMISILI) "Alamat Asal (KTP)" else "Alamat") },
                        enabled = canEdit,
                        minLines = 2,
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (letterType == LetterType.SKU) {
                    OutlinedTextField(
                        value = businessField,
                        onValueChange = { businessField = it.take(150); errorMsg = null },
                        label = { Text("Bidang Usaha") },
                        enabled = canEdit,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (letterType == LetterType.DOMISILI) {
                    OutlinedTextField(
                        value = domicileAddress,
                        onValueChange = { domicileAddress = it.take(200); errorMsg = null },
                        label = { Text("Alamat Domisili") },
                        enabled = canEdit,
                        minLines = 2,
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = lingkungan,
                        onValueChange = { lingkungan = it.take(80); errorMsg = null },
                        label = { Text("Lingkungan") },
                        enabled = canEdit,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (letterType == LetterType.SKTM) {
                    HorizontalDivider()
                    Text(
                        text = "Data Siswa / Anak",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    OutlinedTextField(
                        value = studentName,
                        onValueChange = { studentName = it.take(100); errorMsg = null },
                        label = { Text("Nama Siswa / Anak") },
                        enabled = canEdit,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = studentNik,
                        onValueChange = { studentNik = it.filter(Char::isDigit).take(16); errorMsg = null },
                        label = { Text("NIK Siswa (16 Digit)") },
                        enabled = canEdit,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = studentBirth,
                        onValueChange = { studentBirth = it.take(80); errorMsg = null },
                        label = { Text("Tempat / Tgl. Lahir Siswa") },
                        enabled = canEdit,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = studentGender,
                        onValueChange = { studentGender = it.take(25); errorMsg = null },
                        label = { Text("Jenis Kelamin Siswa") },
                        enabled = canEdit,
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = studentAddress,
                        onValueChange = { studentAddress = it.take(200); errorMsg = null },
                        label = { Text("Alamat Siswa") },
                        enabled = canEdit,
                        minLines = 2,
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                OutlinedTextField(
                    value = purpose,
                    onValueChange = { purpose = it.take(500); errorMsg = null },
                    label = { Text("Keperluan / Tujuan Surat") },
                    enabled = canEdit,
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it.take(300); errorMsg = null },
                    label = { Text("Catatan") },
                    enabled = canEdit,
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                if (isAdmin) {
                    HorizontalDivider()
                    Text(
                        text = "Administrasi Petugas Kelurahan",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    OutlinedTextField(
                        value = letterNumber,
                        onValueChange = { letterNumber = it.take(60) },
                        label = { Text("Nomor Surat Resmi") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text(
                        text = "Status Pengajuan",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        LetterStatus.entries.forEach { st ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { status = st }
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(selected = status == st, onClick = { status = st })
                                Text(st.label, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                    Text(
                        text = "Penanda Tangan",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        OfficialSigner.entries.forEach { sig ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { signer = sig }
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(selected = signer == sig, onClick = { signer = sig })
                                Column {
                                    Text(sig.displayTitle, style = MaterialTheme.typography.bodyMedium)
                                    Text(
                                        sig.officialName,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }

                if (errorMsg != null) {
                    Text(
                        text = errorMsg ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanName = applicantName.trim()
                    val cleanNik = nik.trim()
                    val cleanPhone = phone.trim()
                    val cleanPurpose = purpose.trim()
                    errorMsg = when {
                        cleanName.length !in 2..100 -> "Nama pemohon minimal 2 karakter."
                        !cleanNik.matches(Regex("^[0-9]{16}$")) -> "NIK pemohon harus 16 digit angka."
                        cleanPhone.length !in 6..25 -> "Nomor HP minimal 6 karakter."
                        cleanPurpose.length !in 2..500 -> "Keperluan surat minimal 2 karakter."
                        letterType.requiresExtendedIdentity && birthPlaceDate.trim().length !in 3..80 ->
                            "Tempat/Tgl. Lahir wajib diisi (min 3 karakter)."
                        letterType.requiresExtendedIdentity && address.trim().length !in 5..200 ->
                            "Alamat lengkap wajib diisi (min 5 karakter)."
                        letterType == LetterType.SKU && businessField.trim().length !in 2..150 ->
                            "Bidang usaha wajib diisi."
                        letterType == LetterType.DOMISILI && domicileAddress.trim().length !in 5..200 ->
                            "Alamat domisili wajib diisi."
                        letterType == LetterType.DOMISILI && lingkungan.trim().length !in 2..80 ->
                            "Lingkungan wajib diisi."
                        letterType == LetterType.SKTM && !studentNik.trim().matches(Regex("^[0-9]{16}$")) ->
                            "NIK siswa harus 16 digit angka."
                        else -> null
                    }
                    if (errorMsg == null) {
                        onSave(
                            cleanName,
                            cleanNik,
                            rtRw.trim(),
                            cleanPhone,
                            cleanPurpose,
                            notes.trim(),
                            birthPlaceDate.trim().takeIf { letterType.requiresExtendedIdentity },
                            gender.trim().takeIf { letterType.requiresExtendedIdentity },
                            religion.trim().takeIf { letterType.requiresExtendedIdentity },
                            maritalStatus.trim().takeIf { letterType.requiresExtendedIdentity },
                            occupation.trim().takeIf { letterType.requiresExtendedIdentity },
                            address.trim().takeIf { letterType.requiresExtendedIdentity },
                            domicileAddress.trim().takeIf { letterType == LetterType.DOMISILI },
                            lingkungan.trim().takeIf { letterType == LetterType.DOMISILI },
                            studentName.trim().takeIf { letterType == LetterType.SKTM },
                            studentNik.trim().takeIf { letterType == LetterType.SKTM },
                            studentBirth.trim().takeIf { letterType == LetterType.SKTM },
                            studentGender.trim().takeIf { letterType == LetterType.SKTM },
                            studentAddress.trim().takeIf { letterType == LetterType.SKTM },
                            businessField.trim().takeIf { letterType == LetterType.SKU },
                            letterNumber.trim().takeIf { isAdmin },
                            signer.takeIf { isAdmin },
                            status.takeIf { isAdmin }
                        )
                    }
                },
                enabled = canEdit && !isSubmitting,
                modifier = Modifier.testTag("save_edit_letter_database_button")
            ) {
                Text("Simpan Perubahan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Tutup")
            }
        }
    )
}

@Composable
fun EditReportDatabaseDialog(
    report: CitizenReport,
    isAdmin: Boolean,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSave: (
        category: ReportCategory,
        title: String,
        location: String,
        description: String,
        urgency: ReportUrgency,
        status: ReportStatus?,
        adminNotes: String?
    ) -> Unit
) {
    val canEdit = isAdmin || report.status == ReportStatus.TERKIRIM.name
    var category by remember(report.id) { mutableStateOf(ReportCategory.fromRaw(report.category)) }
    var title by remember(report.id) { mutableStateOf(report.title) }
    var location by remember(report.id) { mutableStateOf(report.location) }
    var description by remember(report.id) { mutableStateOf(report.description) }
    var urgency by remember(report.id) { mutableStateOf(ReportUrgency.fromRaw(report.urgency)) }
    var status by remember(report.id) { mutableStateOf(ReportStatus.fromRaw(report.status)) }
    var adminNotes by remember(report.id) { mutableStateOf(report.adminNotes.orEmpty()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Column {
                Text("Edit Data Pengaduan")
                Text(
                    text = report.ticketCode,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary
                )
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (!canEdit) {
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Laporan berstatus ${status.label} sudah dikunci untuk edit warga. Anda tetap dapat mencetak atau membagikan PDF.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                Text(
                    text = "Kategori Laporan",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    ReportCategory.entries.forEach { cat ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(8.dp))
                                .clickable(enabled = canEdit) { category = cat }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = category == cat,
                                onClick = { if (canEdit) category = cat },
                                enabled = canEdit
                            )
                            Text(cat.label, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }

                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it.take(120); errorMsg = null },
                    label = { Text("Judul Laporan") },
                    enabled = canEdit,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_report_title_input")
                )
                OutlinedTextField(
                    value = location,
                    onValueChange = { location = it.take(150); errorMsg = null },
                    label = { Text("Lokasi Kejadian") },
                    enabled = canEdit,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = description,
                    onValueChange = { description = it.take(800); errorMsg = null },
                    label = { Text("Deskripsi Lengkap") },
                    enabled = canEdit,
                    minLines = 3,
                    maxLines = 5,
                    modifier = Modifier.fillMaxWidth()
                )

                Text(
                    text = "Tingkat Urgensi",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReportUrgency.entries.forEach { item ->
                        FilterChip(
                            selected = urgency == item,
                            onClick = { if (canEdit) urgency = item },
                            enabled = canEdit,
                            label = { Text(item.label) }
                        )
                    }
                }

                if (isAdmin) {
                    HorizontalDivider()
                    Text(
                        text = "Status & Tindak Lanjut Petugas",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        ReportStatus.entries.forEach { st ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { status = st }
                                    .padding(vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(selected = status == st, onClick = { status = st })
                                Text(st.label, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                    OutlinedTextField(
                        value = adminNotes,
                        onValueChange = { adminNotes = it.take(300) },
                        label = { Text("Tanggapan Petugas") },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (errorMsg != null) {
                    Text(
                        text = errorMsg ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanTitle = title.trim()
                    val cleanLocation = location.trim()
                    val cleanDescription = description.trim()
                    errorMsg = when {
                        cleanTitle.length !in 4..120 -> "Judul laporan harus 4–120 karakter."
                        cleanLocation.length !in 3..150 -> "Lokasi minimal 3 karakter."
                        cleanDescription.length !in 10..800 -> "Deskripsi minimal 10 karakter."
                        else -> null
                    }
                    if (errorMsg == null) {
                        onSave(
                            category,
                            cleanTitle,
                            cleanLocation,
                            cleanDescription,
                            urgency,
                            status.takeIf { isAdmin },
                            adminNotes.trim().takeIf { isAdmin }
                        )
                    }
                },
                enabled = canEdit && !isSubmitting,
                modifier = Modifier.testTag("save_edit_report_database_button")
            ) {
                Text("Simpan Perubahan")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Tutup")
            }
        }
    )
}

@Composable
fun EditPbbRecordDialog(
    existingRecord: PbbReceivableRecord?,
    onDismiss: () -> Unit,
    onSave: (nop: String, taxYear: String, taxpayerName: String, spptCount: Int) -> Unit
) {
    var nop by remember(existingRecord?.no) {
        mutableStateOf(existingRecord?.nop ?: "32.79-010.006-001.0001.0")
    }
    var taxpayerName by remember(existingRecord?.no) {
        mutableStateOf(existingRecord?.taxpayerName.orEmpty())
    }
    var taxYear by remember(existingRecord?.no) {
        mutableStateOf(existingRecord?.taxYear ?: "2026")
    }
    var spptCountText by remember(existingRecord?.no) {
        mutableStateOf((existingRecord?.spptCount ?: 1).toString())
    }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                text = if (existingRecord == null) {
                    "Tambah Data Piutang PBB"
                } else {
                    "Edit Data PBB (No. ${existingRecord.no})"
                }
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = taxpayerName,
                    onValueChange = { taxpayerName = it.take(100); errorMsg = null },
                    label = { Text("Nama Wajib Pajak") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("pbb_edit_name_input")
                )
                OutlinedTextField(
                    value = nop,
                    onValueChange = { nop = it.take(32); errorMsg = null },
                    label = { Text("NOP (Nomor Objek Pajak)") },
                    placeholder = { Text("32.79-010.006-001.0001.0") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("pbb_edit_nop_input")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = taxYear,
                        onValueChange = { taxYear = it.filter(Char::isDigit).take(4); errorMsg = null },
                        label = { Text("Tahun Pajak") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = spptCountText,
                        onValueChange = { spptCountText = it.filter(Char::isDigit).take(3); errorMsg = null },
                        label = { Text("Jumlah SPPT") },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                if (errorMsg != null) {
                    Text(
                        text = errorMsg ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanName = taxpayerName.trim()
                    val cleanNop = nop.trim()
                    val cleanYear = taxYear.trim()
                    val spptCount = spptCountText.toIntOrNull() ?: 0
                    errorMsg = when {
                        cleanName.length < 2 -> "Nama Wajib Pajak minimal 2 karakter."
                        cleanNop.filter(Char::isDigit).length < 10 -> "NOP minimal 10 digit angka."
                        !cleanYear.matches(Regex("^[0-9]{4}$")) -> "Tahun Pajak harus 4 digit angka."
                        spptCount < 1 -> "Jumlah SPPT minimal 1."
                        else -> null
                    }
                    if (errorMsg == null) {
                        onSave(cleanNop, cleanYear, cleanName, spptCount)
                    }
                },
                modifier = Modifier.testTag("pbb_edit_save_button")
            ) {
                Text("Simpan Data PBB")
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
fun EditProfileDatabaseDialog(
    currentProfile: CitizenProfile?,
    defaultUserName: String,
    isSubmitting: Boolean,
    onDismiss: () -> Unit,
    onSave: (fullName: String, nik: String, rtRw: String, address: String, phone: String) -> Unit
) {
    var fullName by remember(currentProfile?.id) {
        mutableStateOf(currentProfile?.fullName?.takeIf { it.isNotBlank() } ?: defaultUserName)
    }
    var nik by remember(currentProfile?.id) { mutableStateOf(currentProfile?.nik.orEmpty()) }
    var rtRw by remember(currentProfile?.id) { mutableStateOf(currentProfile?.rtRw.orEmpty()) }
    var address by remember(currentProfile?.id) { mutableStateOf(currentProfile?.address.orEmpty()) }
    var phone by remember(currentProfile?.id) { mutableStateOf(currentProfile?.phone.orEmpty()) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit Database Biodata Warga") },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = fullName,
                    onValueChange = { fullName = it.take(100); errorMsg = null },
                    label = { Text("Nama Lengkap") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("edit_profile_db_name_input")
                )
                OutlinedTextField(
                    value = nik,
                    onValueChange = { nik = it.filter(Char::isDigit).take(16); errorMsg = null },
                    label = { Text("NIK (16 Digit, Opsional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = rtRw,
                    onValueChange = { rtRw = it.take(30); errorMsg = null },
                    label = { Text("RT / RW") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it.take(200); errorMsg = null },
                    label = { Text("Alamat Lengkap") },
                    minLines = 2,
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it.take(25); errorMsg = null },
                    label = { Text("Nomor WhatsApp / HP") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (errorMsg != null) {
                    Text(
                        text = errorMsg ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val cleanName = fullName.trim()
                    val cleanNik = nik.trim()
                    errorMsg = when {
                        cleanName.length !in 2..100 -> "Nama lengkap minimal 2 karakter."
                        cleanNik.isNotEmpty() && !cleanNik.matches(Regex("^[0-9]{16}$")) ->
                            "NIK harus 16 digit angka atau kosongkan."
                        else -> null
                    }
                    if (errorMsg == null) {
                        onSave(cleanName, cleanNik, rtRw.trim(), address.trim(), phone.trim())
                    }
                },
                enabled = !isSubmitting,
                modifier = Modifier.testTag("save_profile_db_button")
            ) {
                Text("Simpan Biodata")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Batal")
            }
        }
    )
}
