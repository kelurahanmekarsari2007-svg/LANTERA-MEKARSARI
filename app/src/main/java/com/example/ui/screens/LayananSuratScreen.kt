package com.example.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AddPhotoAlternate
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.model.CitizenProfile
import com.example.data.model.LetterType
import com.example.data.model.MekarsariDirectoryData
import com.example.ui.components.StatusBadge
import com.example.ui.theme.StatusInfoBg
import com.example.ui.theme.StatusInfoFg
import com.example.ui.theme.StatusSuccessBg
import com.example.ui.theme.StatusSuccessFg
import com.example.ui.viewmodel.UiState
import com.example.util.AttachmentPreviewDialog
import com.example.util.Base64PhotoThumbnail
import com.example.util.DocumentPhotoHelper
import com.example.util.LetterAttachmentPhoto
import kotlinx.coroutines.launch

private enum class DocumentUploadSlot {
    KTP,
    PENGANTAR,
    USAHA,
    OPTIONAL
}

@Composable
fun LayananSuratScreen(
    defaultUserName: String,
    profileState: UiState<CitizenProfile?>,
    isSubmitting: Boolean,
    onSubmitLetter: (
        letterType: LetterType,
        applicantName: String,
        nik: String,
        rtRw: String?,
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
        ktpPhotoBase64: String,
        pengantarPhotoBase64: String,
        usahaPhotoBase64: String?,
        optionalPhotoBase64: String?,
        onSuccess: (String) -> Unit
    ) -> Unit,
    onNavigateToHistory: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedType by rememberSaveable { mutableStateOf(LetterType.DOMISILI) }
    var applicantName by rememberSaveable { mutableStateOf(defaultUserName) }
    var nik by rememberSaveable { mutableStateOf("") }
    var profileRtRw by rememberSaveable { mutableStateOf("") }
    var phone by rememberSaveable { mutableStateOf("") }
    var birthPlaceDate by rememberSaveable { mutableStateOf("") }
    var gender by rememberSaveable { mutableStateOf(MekarsariDirectoryData.genderOptions.first()) }
    var religion by rememberSaveable { mutableStateOf(MekarsariDirectoryData.religionOptions.first()) }
    var maritalStatus by rememberSaveable { mutableStateOf("Kawin") }
    var occupation by rememberSaveable { mutableStateOf("") }
    var address by rememberSaveable { mutableStateOf("") }
    var domicileAddress by rememberSaveable { mutableStateOf("") }
    var lingkungan by rememberSaveable { mutableStateOf("") }
    var studentName by rememberSaveable { mutableStateOf("") }
    var studentNik by rememberSaveable { mutableStateOf("") }
    var studentBirthPlaceDate by rememberSaveable { mutableStateOf("") }
    var studentGender by rememberSaveable { mutableStateOf(MekarsariDirectoryData.genderOptions.first()) }
    var studentAddress by rememberSaveable { mutableStateOf("") }
    var businessField by rememberSaveable { mutableStateOf("") }
    var purpose by rememberSaveable { mutableStateOf("") }
    var ktpPhotoBase64 by rememberSaveable { mutableStateOf<String?>(null) }
    var pengantarPhotoBase64 by rememberSaveable { mutableStateOf<String?>(null) }
    var usahaPhotoBase64 by rememberSaveable { mutableStateOf<String?>(null) }
    var optionalPhotoBase64 by rememberSaveable { mutableStateOf<String?>(null) }
    var pendingSlotName by rememberSaveable { mutableStateOf<String?>(null) }
    var encodingSlot by remember { mutableStateOf<DocumentUploadSlot?>(null) }
    var previewPhoto by remember { mutableStateOf<LetterAttachmentPhoto?>(null) }
    var validationError by remember { mutableStateOf<String?>(null) }
    var submittedCode by remember { mutableStateOf<String?>(null) }
    var profileHydrated by rememberSaveable { mutableStateOf(false) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri: Uri? ->
        val slot = pendingSlotName?.let { name ->
            DocumentUploadSlot.entries.firstOrNull { it.name == name }
        }
        pendingSlotName = null
        if (uri == null || slot == null) return@rememberLauncherForActivityResult
        scope.launch {
            encodingSlot = slot
            validationError = null
            DocumentPhotoHelper.encodeUriToBase64Jpeg(context, uri).fold(
                onSuccess = { encoded ->
                    when (slot) {
                        DocumentUploadSlot.KTP -> ktpPhotoBase64 = encoded
                        DocumentUploadSlot.PENGANTAR -> pengantarPhotoBase64 = encoded
                        DocumentUploadSlot.USAHA -> usahaPhotoBase64 = encoded
                        DocumentUploadSlot.OPTIONAL -> optionalPhotoBase64 = encoded
                    }
                },
                onFailure = { error ->
                    validationError = error.localizedMessage ?: "Gagal memproses foto yang dipilih."
                }
            )
            encodingSlot = null
        }
    }

    fun launchPhotoPicker(slot: DocumentUploadSlot) {
        if (encodingSlot != null || isSubmitting) return
        pendingSlotName = slot.name
        photoPickerLauncher.launch(
            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
        )
    }

    LaunchedEffect(profileState) {
        val profile = (profileState as? UiState.Success)?.data
        if (profile != null && !profileHydrated) {
            if (profile.fullName.isNotBlank()) applicantName = profile.fullName
            if (profile.nik.isNotBlank()) nik = profile.nik
            if (profile.rtRw.isNotBlank()) profileRtRw = profile.rtRw
            if (profile.phone.isNotBlank()) phone = profile.phone
            if (profile.address.isNotBlank()) {
                address = profile.address
                if (domicileAddress.isBlank()) domicileAddress = profile.address
            }
            profileHydrated = true
        }
    }

    LaunchedEffect(selectedType) {
        validationError = null
        if (selectedType == LetterType.BELUM_MENIKAH) {
            maritalStatus = "Belum Kawin"
        } else if (selectedType == LetterType.SKTM && maritalStatus == "Belum Kawin") {
            maritalStatus = "Kawin"
        }
    }

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .align(Alignment.TopCenter),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Column {
                    Text(
                        text = "Pengajuan Surat Kelurahan",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Pilih jenis surat yang dibutuhkan, periksa dokumen syaratnya, lalu isi formulir pengajuan.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Letter Type Picker
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "1. Pilih Jenis Surat",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    LetterType.entries.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            pair.forEach { type ->
                                val isSelected = selectedType == type
                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (isSelected) {
                                            MaterialTheme.colorScheme.primaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerLowest
                                        }
                                    ),
                                    border = if (isSelected) {
                                        BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                                    } else {
                                        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable { selectedType = type }
                                        .testTag("letter_type_${type.name.lowercase()}")
                                ) {
                                    Column(modifier = Modifier.padding(14.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            StatusBadge(
                                                label = type.shortCode,
                                                backgroundColor = if (isSelected) {
                                                    MaterialTheme.colorScheme.primary
                                                } else {
                                                    MaterialTheme.colorScheme.surfaceContainerHigh
                                                },
                                                textColor = if (isSelected) {
                                                    MaterialTheme.colorScheme.onPrimary
                                                } else {
                                                    MaterialTheme.colorScheme.onSurfaceVariant
                                                }
                                            )
                                            if (isSelected) {
                                                Icon(
                                                    imageVector = Icons.Rounded.CheckCircle,
                                                    contentDescription = "Terpilih",
                                                    tint = MaterialTheme.colorScheme.primary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.height(8.dp))
                                        Text(
                                            text = type.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Text(
                                            text = "Estimasi: ${type.estimatedDays}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Requirements Checklist Card
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.55f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.Info,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Persyaratan ${selectedType.shortCode}",
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = selectedType.summary,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        selectedType.requirements.forEach { req ->
                            Row(
                                modifier = Modifier.padding(vertical = 2.dp),
                                verticalAlignment = Alignment.Top
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Description,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier
                                        .padding(top = 2.dp)
                                        .size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = req,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer
                                )
                            }
                        }
                    }
                }
            }

            // Form Inputs
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
                    ),
                    elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "2. Data Pemohon",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        OutlinedTextField(
                            value = applicantName,
                            onValueChange = { applicantName = it; validationError = null },
                            label = {
                                Text(
                                    if (selectedType == LetterType.SKTM) {
                                        "Nama Lengkap Orang Tua / Wali (Sesuai KTP)"
                                    } else {
                                        "Nama Lengkap Sesuai KTP"
                                    }
                                )
                            },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("letter_name_input")
                        )

                        OutlinedTextField(
                            value = nik,
                            onValueChange = { input ->
                                val digits = input.filter { it.isDigit() }.take(16)
                                nik = digits
                                validationError = null
                            },
                            label = {
                                Text(
                                    if (selectedType == LetterType.SKTM) {
                                        "NIK Orang Tua / Wali (16 Digit)"
                                    } else {
                                        "NIK (16 Digit)"
                                    }
                                )
                            },
                            supportingText = { Text("${nik.length}/16 digit") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("letter_nik_input")
                        )

                        OutlinedTextField(
                            value = phone,
                            onValueChange = { phone = it.take(25); validationError = null },
                            label = { Text("Nomor WhatsApp / HP Aktif") },
                            placeholder = { Text("Contoh: 081234567890") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("letter_phone_input")
                        )

                        if (selectedType.requiresExtendedIdentity) {
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = when (selectedType) {
                                            LetterType.SKU -> "Kelengkapan Template Surat Keterangan Usaha (SKU)"
                                            LetterType.BELUM_MENIKAH -> "Kelengkapan Template Surat Keterangan Belum Menikah"
                                            LetterType.DOMISILI -> "Kelengkapan Template Surat Keterangan Domisili Penduduk"
                                            LetterType.SKTM -> "Kelengkapan Identitas Orang Tua / Wali (SKTM Sekolah)"
                                            else -> "Kelengkapan Identitas Surat"
                                        },
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )

                                    OutlinedTextField(
                                        value = birthPlaceDate,
                                        onValueChange = { birthPlaceDate = it.take(80); validationError = null },
                                        label = { Text("Tempat / Tanggal Lahir") },
                                        placeholder = { Text("Contoh: Banjar, 14 Mei 1988") },
                                        singleLine = true,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("sku_birth_place_date_input")
                                    )

                                    Column {
                                        Text(
                                            text = "Jenis Kelamin",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            MekarsariDirectoryData.genderOptions.forEach { option ->
                                                FilterChip(
                                                    selected = gender == option,
                                                    onClick = { gender = option },
                                                    label = { Text(option) }
                                                )
                                            }
                                        }
                                    }

                                    Column {
                                        Text(
                                            text = "Agama",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Row(
                                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            MekarsariDirectoryData.religionOptions.forEach { option ->
                                                FilterChip(
                                                    selected = religion == option,
                                                    onClick = { religion = option },
                                                    label = { Text(option) }
                                                )
                                            }
                                        }
                                    }

                                    Column {
                                        Text(
                                            text = "Status Perkawinan",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Row(
                                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            MekarsariDirectoryData.maritalStatusOptions.forEach { option ->
                                                FilterChip(
                                                    selected = maritalStatus == option,
                                                    onClick = { maritalStatus = option },
                                                    label = { Text(option) }
                                                )
                                            }
                                        }
                                    }

                                    OutlinedTextField(
                                        value = occupation,
                                        onValueChange = { occupation = it.take(80); validationError = null },
                                        label = { Text("Pekerjaan") },
                                        placeholder = {
                                            Text(
                                                if (selectedType == LetterType.SKU) {
                                                    "Contoh: Wiraswasta / Pedagang"
                                                } else {
                                                    "Contoh: Karyawan Swasta / Pelajar / Ibu Rumah Tangga"
                                                }
                                            )
                                        },
                                        singleLine = true,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("sku_occupation_input")
                                    )

                                    OutlinedTextField(
                                        value = address,
                                        onValueChange = { address = it.take(200); validationError = null },
                                        label = {
                                            Text(
                                                if (selectedType == LetterType.DOMISILI) {
                                                    "Alamat Asal (Sesuai KTP)"
                                                } else {
                                                    "Alamat Lengkap"
                                                }
                                            )
                                        },
                                        placeholder = { Text("Contoh: Jl. Tentara Pelajar No. 12 RT 001 / RW 001") },
                                        supportingText = {
                                            if (selectedType != LetterType.DOMISILI) {
                                                Text("Kelurahan Mekarsari Kecamatan Banjar Kota Banjar")
                                            }
                                        },
                                        minLines = 2,
                                        maxLines = 3,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("sku_address_input")
                                    )

                                    if (selectedType == LetterType.DOMISILI) {
                                        if (address.isNotBlank() && domicileAddress != address) {
                                            TextButton(
                                                onClick = { domicileAddress = address; validationError = null },
                                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                            ) {
                                                Text("Salin dari alamat KTP ke alamat domisili")
                                            }
                                        }

                                        OutlinedTextField(
                                            value = domicileAddress,
                                            onValueChange = { domicileAddress = it.take(200); validationError = null },
                                            label = { Text("Alamat Domisili Saat Ini") },
                                            placeholder = { Text("Contoh: Lingkungan Sukarame RT 002 / RW 001") },
                                            supportingText = {
                                                Text("Kelurahan Mekarsari Kecamatan Banjar Kota Banjar.")
                                            },
                                            minLines = 2,
                                            maxLines = 3,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("domisili_address_input")
                                        )

                                        OutlinedTextField(
                                            value = lingkungan,
                                            onValueChange = { lingkungan = it.take(80); validationError = null },
                                            label = { Text("Lingkungan") },
                                            placeholder = { Text("Contoh: Sukarame / Mekarsari") },
                                            singleLine = true,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("domisili_lingkungan_input")
                                        )

                                        OutlinedTextField(
                                            value = profileRtRw,
                                            onValueChange = { profileRtRw = it.take(30); validationError = null },
                                            label = { Text("RT / RW Domisili") },
                                            placeholder = { Text("Contoh: RT 002 / RW 001") },
                                            singleLine = true,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("domisili_rtrw_input")
                                        )

                                        Row(
                                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            MekarsariDirectoryData.rtRwPresets.forEach { preset ->
                                                FilterChip(
                                                    selected = profileRtRw == preset,
                                                    onClick = { profileRtRw = preset; validationError = null },
                                                    label = { Text(preset) }
                                                )
                                            }
                                        }
                                    }

                                    if (selectedType == LetterType.SKU) {
                                        OutlinedTextField(
                                            value = businessField,
                                            onValueChange = { businessField = it.take(150); validationError = null },
                                            label = { Text("Bidang Usaha") },
                                            placeholder = { Text("Contoh: Perdagangan Warung Sembako / Jasa Jahit") },
                                            singleLine = true,
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .testTag("sku_business_field_input")
                                        )
                                    }
                                }
                            }
                        }

                        if (selectedType == LetterType.SKTM) {
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Text(
                                        text = "Kelengkapan Data Siswa / Anak (SKTM Sekolah)",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.SemiBold
                                    )

                                    OutlinedTextField(
                                        value = studentName,
                                        onValueChange = { studentName = it.take(100); validationError = null },
                                        label = { Text("Nama Lengkap Siswa / Anak") },
                                        placeholder = { Text("Contoh: Ahmad Fauzan") },
                                        singleLine = true,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("sktm_student_name_input")
                                    )

                                    OutlinedTextField(
                                        value = studentNik,
                                        onValueChange = { input ->
                                            studentNik = input.filter { it.isDigit() }.take(16)
                                            validationError = null
                                        },
                                        label = { Text("NIK Siswa / Anak (16 Digit)") },
                                        supportingText = { Text("${studentNik.length}/16 digit") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        singleLine = true,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("sktm_student_nik_input")
                                    )

                                    OutlinedTextField(
                                        value = studentBirthPlaceDate,
                                        onValueChange = { studentBirthPlaceDate = it.take(80); validationError = null },
                                        label = { Text("Tempat / Tanggal Lahir Siswa") },
                                        placeholder = { Text("Contoh: Banjar, 12 Maret 2012") },
                                        singleLine = true,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("sktm_student_ttl_input")
                                    )

                                    Column {
                                        Text(
                                            text = "Jenis Kelamin Siswa",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Spacer(modifier = Modifier.height(4.dp))
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            MekarsariDirectoryData.genderOptions.forEach { option ->
                                                FilterChip(
                                                    selected = studentGender == option,
                                                    onClick = { studentGender = option },
                                                    label = { Text(option) }
                                                )
                                            }
                                        }
                                    }

                                    if (address.isNotBlank() && studentAddress != address) {
                                        TextButton(
                                            onClick = { studentAddress = address; validationError = null },
                                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                                        ) {
                                            Text("Sama dengan alamat orang tua")
                                        }
                                    }

                                    OutlinedTextField(
                                        value = studentAddress,
                                        onValueChange = { studentAddress = it.take(200); validationError = null },
                                        label = { Text("Alamat Siswa / Anak") },
                                        placeholder = { Text("Contoh: Jl. Tentara Pelajar No. 12 RT 001 / RW 001") },
                                        supportingText = {
                                            Text("Kelurahan Mekarsari Kecamatan Banjar Kota Banjar.")
                                        },
                                        minLines = 2,
                                        maxLines = 3,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .testTag("sktm_student_address_input")
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = purpose,
                            onValueChange = { purpose = it.take(500); validationError = null },
                            label = { Text("Keperluan Pengajuan Surat (Tujuan)") },
                            placeholder = {
                                Text(
                                    when (selectedType) {
                                        LetterType.SKTM -> "Contoh: SMPN 1 Banjar, SMAN 1 Banjar, Beasiswa Kuliah"
                                        LetterType.DOMISILI -> "Contoh: Bank BJB, Melamar Pekerjaan, Administrasi Sekolah"
                                        LetterType.BELUM_MENIKAH -> "Contoh: KUA Kec. Banjar, Melamar Pekerjaan"
                                        else -> "Contoh: Bank BJB, BRI unit Mekarsari, FIF Banjar"
                                    }
                                )
                            },
                            supportingText = {
                                Text("Pada surat otomatis tertulis: \"Melengkapi Persyaratan Administrasi ke ...\"")
                            },
                            minLines = 2,
                            maxLines = 4,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("letter_purpose_input")
                        )

                        Spacer(modifier = Modifier.height(4.dp))

                        Text(
                            text = "3. Unggah Dokumen Persyaratan",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Pastikan tulisan pada KTP dan surat pengantar terbaca dengan jelas.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        DocumentUploadCard(
                            title = "Foto e-KTP Pemohon",
                            subtitle = "Unggah foto e-KTP asli yang jelas",
                            isRequired = true,
                            base64 = ktpPhotoBase64,
                            isEncoding = encodingSlot == DocumentUploadSlot.KTP,
                            enabled = encodingSlot == null && !isSubmitting,
                            onPickClick = { launchPhotoPicker(DocumentUploadSlot.KTP) },
                            onPreviewClick = {
                                ktpPhotoBase64?.let {
                                    previewPhoto = LetterAttachmentPhoto("Foto e-KTP", it)
                                }
                            },
                            onRemoveClick = null,
                            testTag = "upload_button_ktp"
                        )

                        DocumentUploadCard(
                            title = "Foto Pengantar RT / RW Setempat",
                            subtitle = "Unggah foto surat pengantar dari Ketua RT & RW",
                            isRequired = true,
                            base64 = pengantarPhotoBase64,
                            isEncoding = encodingSlot == DocumentUploadSlot.PENGANTAR,
                            enabled = encodingSlot == null && !isSubmitting,
                            onPickClick = { launchPhotoPicker(DocumentUploadSlot.PENGANTAR) },
                            onPreviewClick = {
                                pengantarPhotoBase64?.let {
                                    previewPhoto = LetterAttachmentPhoto("Pengantar RT/RW", it)
                                }
                            },
                            onRemoveClick = null,
                            testTag = "upload_button_pengantar"
                        )

                        if (selectedType == LetterType.SKU) {
                            DocumentUploadCard(
                                title = "Foto Tempat / Aktivitas Usaha",
                                subtitle = "Khusus SKU: foto lokasi warung, toko, atau kegiatan usaha",
                                isRequired = true,
                                base64 = usahaPhotoBase64,
                                isEncoding = encodingSlot == DocumentUploadSlot.USAHA,
                                enabled = encodingSlot == null && !isSubmitting,
                                onPickClick = { launchPhotoPicker(DocumentUploadSlot.USAHA) },
                                onPreviewClick = {
                                    usahaPhotoBase64?.let {
                                        previewPhoto = LetterAttachmentPhoto("Foto Usaha", it)
                                    }
                                },
                                onRemoveClick = { usahaPhotoBase64 = null },
                                testTag = "upload_button_usaha"
                            )
                        }

                        DocumentUploadCard(
                            title = "Dokumen Pendukung Tambahan",
                            subtitle = "Kartu Keluarga (KK), pas foto, surat pernyataan, dll.",
                            isRequired = false,
                            base64 = optionalPhotoBase64,
                            isEncoding = encodingSlot == DocumentUploadSlot.OPTIONAL,
                            enabled = encodingSlot == null && !isSubmitting,
                            onPickClick = { launchPhotoPicker(DocumentUploadSlot.OPTIONAL) },
                            onPreviewClick = {
                                optionalPhotoBase64?.let {
                                    previewPhoto = LetterAttachmentPhoto("Dokumen Pendukung", it)
                                }
                            },
                            onRemoveClick = { optionalPhotoBase64 = null },
                            testTag = "upload_button_optional"
                        )

                        if (validationError != null) {
                            Surface(
                                color = MaterialTheme.colorScheme.errorContainer,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = validationError ?: "",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onErrorContainer,
                                    modifier = Modifier.padding(12.dp)
                                )
                            }
                        }

                        Button(
                            onClick = {
                                val cleanName = applicantName.trim()
                                val cleanNik = nik.trim()
                                val cleanRtRw = profileRtRw.trim().takeIf { it.length >= 2 }
                                val cleanPhone = phone.trim()
                                val cleanPurpose = purpose.trim()
                                val isExtended = selectedType.requiresExtendedIdentity
                                val isSku = selectedType == LetterType.SKU
                                val isDomisili = selectedType == LetterType.DOMISILI
                                val isSktm = selectedType == LetterType.SKTM
                                val cleanBirthPlaceDate = if (isExtended) birthPlaceDate.trim() else null
                                val cleanGender = if (isExtended) gender.trim() else null
                                val cleanReligion = if (isExtended) religion.trim() else null
                                val cleanMaritalStatus = if (isExtended) maritalStatus.trim() else null
                                val cleanOccupation = if (isExtended) occupation.trim() else null
                                val cleanAddress = if (isExtended) address.trim() else null
                                val cleanDomicileAddress = if (isDomisili) domicileAddress.trim() else null
                                val cleanLingkungan = if (isDomisili) lingkungan.trim() else null
                                val cleanStudentName = if (isSktm) studentName.trim() else null
                                val cleanStudentNik = if (isSktm) studentNik.trim() else null
                                val cleanStudentBirthPlaceDate = if (isSktm) studentBirthPlaceDate.trim() else null
                                val cleanStudentGender = if (isSktm) studentGender.trim() else null
                                val cleanStudentAddress = if (isSktm) studentAddress.trim() else null
                                val cleanBusinessField = if (isSku) businessField.trim() else null
                                val cleanKtp = ktpPhotoBase64
                                val cleanPengantar = pengantarPhotoBase64
                                val cleanUsaha = if (isSku) usahaPhotoBase64 else null

                                validationError = when {
                                    cleanName.length < 2 -> "Nama lengkap minimal 2 karakter."
                                    !cleanNik.matches(Regex("^[0-9]{16}$")) -> "NIK harus tepat 16 digit angka."
                                    cleanPhone.length < 6 -> "Nomor WhatsApp / HP minimal 6 digit."
                                    isExtended && (cleanBirthPlaceDate?.length ?: 0) < 3 ->
                                        "Tempat / Tanggal Lahir wajib diisi untuk ${selectedType.shortCode}."
                                    isExtended && (cleanOccupation?.length ?: 0) < 2 ->
                                        "Pekerjaan wajib diisi untuk ${selectedType.shortCode}."
                                    isExtended && (cleanAddress?.length ?: 0) < 5 ->
                                        "Alamat lengkap wajib diisi untuk ${selectedType.shortCode}."
                                    isDomisili && (cleanDomicileAddress?.length ?: 0) < 5 ->
                                        "Alamat domisili saat ini wajib diisi untuk Domisili."
                                    isDomisili && (cleanLingkungan?.length ?: 0) < 2 ->
                                        "Lingkungan domisili wajib diisi untuk Domisili."
                                    isDomisili && cleanRtRw.isNullOrBlank() ->
                                        "RT / RW domisili wajib diisi untuk Domisili."
                                    isSktm && (cleanStudentName?.length ?: 0) < 2 ->
                                        "Nama siswa/anak wajib diisi untuk SKTM Sekolah."
                                    isSktm && !(cleanStudentNik ?: "").matches(Regex("^[0-9]{16}$")) ->
                                        "NIK siswa/anak harus tepat 16 digit angka."
                                    isSktm && (cleanStudentBirthPlaceDate?.length ?: 0) < 3 ->
                                        "Tempat / Tanggal Lahir siswa wajib diisi untuk SKTM Sekolah."
                                    isSktm && (cleanStudentAddress?.length ?: 0) < 5 ->
                                        "Alamat siswa/anak wajib diisi untuk SKTM Sekolah."
                                    isSku && (cleanBusinessField?.length ?: 0) < 2 ->
                                        "Bidang usaha wajib diisi untuk SKU."
                                    cleanPurpose.length < 2 -> "Keperluan / tujuan surat minimal 2 karakter."
                                    cleanKtp.isNullOrBlank() -> "Foto e-KTP wajib diunggah terlebih dahulu."
                                    cleanPengantar.isNullOrBlank() -> "Foto Pengantar RT/RW setempat wajib diunggah."
                                    isSku && cleanUsaha.isNullOrBlank() ->
                                        "Foto tempat/aktivitas usaha wajib diunggah untuk permohonan SKU."
                                    else -> null
                                }
                                if (validationError == null && cleanKtp != null && cleanPengantar != null) {
                                    onSubmitLetter(
                                        selectedType,
                                        cleanName,
                                        cleanNik,
                                        cleanRtRw,
                                        cleanPhone,
                                        cleanPurpose,
                                        null,
                                        cleanBirthPlaceDate,
                                        cleanGender,
                                        cleanReligion,
                                        cleanMaritalStatus,
                                        cleanOccupation,
                                        cleanAddress,
                                        cleanDomicileAddress,
                                        cleanLingkungan,
                                        cleanStudentName,
                                        cleanStudentNik,
                                        cleanStudentBirthPlaceDate,
                                        cleanStudentGender,
                                        cleanStudentAddress,
                                        cleanBusinessField,
                                        cleanKtp,
                                        cleanPengantar,
                                        cleanUsaha,
                                        optionalPhotoBase64
                                    ) { code ->
                                        submittedCode = code
                                        purpose = ""
                                        businessField = ""
                                        studentName = ""
                                        studentNik = ""
                                        studentBirthPlaceDate = ""
                                        studentAddress = ""
                                        ktpPhotoBase64 = null
                                        pengantarPhotoBase64 = null
                                        usahaPhotoBase64 = null
                                        optionalPhotoBase64 = null
                                    }
                                }
                            },
                            enabled = !isSubmitting && encodingSlot == null,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("submit_letter_button")
                        ) {
                            if (isSubmitting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text("Mengirim Pengajuan...")
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Send,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Kirim Pengajuan Surat")
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(8.dp)) }
        }
    }

    submittedCode?.let { code ->
        AlertDialog(
            onDismissRequest = { submittedCode = null },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text("Pengajuan Terkirim") },
            text = {
                Column {
                    Text("Permohonan ${selectedType.title} Anda telah masuk ke antrean Kelurahan Mekarsari.")
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Kode Lacak: $code",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "Siapkan dokumen persyaratan fisik saat mengambil surat di loket kelurahan.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    submittedCode = null
                    onNavigateToHistory()
                }) {
                    Text("Lihat Riwayat")
                }
            },
            dismissButton = {
                TextButton(onClick = { submittedCode = null }) {
                    Text("Tutup")
                }
            }
        )
    }

    previewPhoto?.let { photo ->
        AttachmentPreviewDialog(
            photo = photo,
            onDismiss = { previewPhoto = null }
        )
    }
}

@Composable
private fun DocumentUploadCard(
    title: String,
    subtitle: String,
    isRequired: Boolean,
    base64: String?,
    isEncoding: Boolean,
    enabled: Boolean,
    onPickClick: () -> Unit,
    onPreviewClick: () -> Unit,
    onRemoveClick: (() -> Unit)?,
    testTag: String
) {
    val isUploaded = !base64.isNullOrBlank()
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (isUploaded) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.28f)
        } else {
            MaterialTheme.colorScheme.surfaceContainerLow
        },
        border = BorderStroke(
            width = 1.dp,
            color = if (isUploaded) {
                MaterialTheme.colorScheme.primary.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        ),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.SemiBold
                    )
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                StatusBadge(
                    label = when {
                        isUploaded -> "Terunggah"
                        isRequired -> "Wajib"
                        else -> "Opsional"
                    },
                    backgroundColor = when {
                        isUploaded -> StatusSuccessBg
                        isRequired -> MaterialTheme.colorScheme.errorContainer
                        else -> StatusInfoBg
                    },
                    textColor = when {
                        isUploaded -> StatusSuccessFg
                        isRequired -> MaterialTheme.colorScheme.onErrorContainer
                        else -> StatusInfoFg
                    }
                )
            }

            if (isEncoding) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp
                    )
                    Text(
                        text = "Memproses & mengompresi foto...",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            } else if (isUploaded && base64 != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Base64PhotoThumbnail(
                        base64 = base64,
                        contentDescription = title,
                        modifier = Modifier
                            .size(56.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(onClick = onPreviewClick)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Foto siap dilampirkan",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.primary,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "Ketuk gambar untuk perbesar",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    TextButton(
                        onClick = onPickClick,
                        enabled = enabled,
                        modifier = Modifier.testTag(testTag)
                    ) {
                        Text("Ganti")
                    }
                    if (onRemoveClick != null) {
                        IconButton(
                            onClick = onRemoveClick,
                            enabled = enabled
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.DeleteOutline,
                                contentDescription = "Hapus $title",
                                tint = MaterialTheme.colorScheme.error
                            )
                        }
                    }
                }
            } else {
                OutlinedButton(
                    onClick = onPickClick,
                    enabled = enabled,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag(testTag)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.AddPhotoAlternate,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(if (isRequired) "Pilih Foto (Wajib)" else "Pilih Foto (Opsional)")
                }
            }
        }
    }
}

