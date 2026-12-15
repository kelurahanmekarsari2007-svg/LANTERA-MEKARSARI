package com.example.ui.screens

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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CleaningServices
import androidx.compose.material.icons.rounded.HealthAndSafety
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.model.MekarsariDirectoryData
import com.example.data.model.ReportCategory
import com.example.data.model.ReportUrgency

@Composable
fun PengaduanScreen(
    isSubmitting: Boolean,
    onSubmitReport: (
        category: ReportCategory,
        title: String,
        location: String,
        description: String,
        urgency: ReportUrgency,
        onSuccess: (String) -> Unit
    ) -> Unit,
    onNavigateToHistory: () -> Unit
) {
    var selectedCategory by rememberSaveable { mutableStateOf(ReportCategory.INFRASTRUKTUR) }
    var selectedUrgency by rememberSaveable { mutableStateOf(ReportUrgency.BIASA) }
    var title by rememberSaveable { mutableStateOf("") }
    var location by rememberSaveable { mutableStateOf("") }
    var description by rememberSaveable { mutableStateOf("") }
    var validationError by remember { mutableStateOf<String?>(null) }
    var submittedTicket by remember { mutableStateOf<String?>(null) }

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
                        text = "Lapor & Aspirasi Warga",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Sampaikan laporan kondisi lingkungan atau aspirasi pelayanan di Kelurahan Mekarsari.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Category Selection
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        text = "1. Kategori Laporan",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    ReportCategory.entries.chunked(2).forEach { pair ->
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            pair.forEach { category ->
                                val isSelected = selectedCategory == category
                                Card(
                                    shape = RoundedCornerShape(16.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (isSelected) {
                                            MaterialTheme.colorScheme.secondaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.surfaceContainerLowest
                                        }
                                    ),
                                    border = if (isSelected) {
                                        BorderStroke(1.5.dp, MaterialTheme.colorScheme.secondary)
                                    } else {
                                        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                                    },
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(16.dp))
                                        .clickable { selectedCategory = category }
                                        .testTag("report_cat_${category.name.lowercase()}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Icon(
                                            imageVector = categoryIcon(category),
                                            contentDescription = category.label,
                                            tint = if (isSelected) {
                                                MaterialTheme.colorScheme.onSecondaryContainer
                                            } else {
                                                MaterialTheme.colorScheme.primary
                                            },
                                            modifier = Modifier.size(22.dp)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = category.label,
                                            style = MaterialTheme.typography.titleSmall,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }
                            }
                        }
                    }
                    Text(
                        text = "Contoh: ${selectedCategory.hint}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // Report Form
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
                            text = "2. Detail Laporan",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )

                        Column {
                            Text(
                                text = "Tingkat Urgensi",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                ReportUrgency.entries.forEach { urgency ->
                                    FilterChip(
                                        selected = selectedUrgency == urgency,
                                        onClick = { selectedUrgency = urgency },
                                        label = { Text(urgency.label) },
                                        modifier = Modifier.testTag("urgency_${urgency.name.lowercase()}")
                                    )
                                }
                            }
                        }

                        OutlinedTextField(
                            value = title,
                            onValueChange = { title = it.take(120); validationError = null },
                            label = { Text("Judul Laporan") },
                            placeholder = { Text("Contoh: Lampu jalan mati di depan Posyandu") },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("report_title_input")
                        )

                        Column {
                            Text(
                                text = "Sisipkan Wilayah RT / RW Cepat",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            Row(
                                modifier = Modifier.horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                MekarsariDirectoryData.rtRwPresets.forEach { preset ->
                                    FilterChip(
                                        selected = location.contains(preset),
                                        onClick = {
                                            if (!location.contains(preset)) {
                                                location = if (location.isBlank()) preset else "$location, $preset"
                                            }
                                        },
                                        label = { Text(preset) }
                                    )
                                }
                            }
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedTextField(
                                value = location,
                                onValueChange = { location = it.take(150); validationError = null },
                                label = { Text("Lokasi Kejadian / Patokan") },
                                placeholder = { Text("Contoh: Jl. Kenanga RT 003 / RW 002") },
                                singleLine = true,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("report_location_input")
                            )
                        }

                        OutlinedTextField(
                            value = description,
                            onValueChange = { description = it.take(800); validationError = null },
                            label = { Text("Deskripsi Lengkap") },
                            placeholder = { Text("Jelaskan kondisi di lapangan, perkiraan waktu kejadian, dan dampaknya.") },
                            supportingText = { Text("${description.length}/800 karakter (minimal 10)") },
                            minLines = 4,
                            maxLines = 6,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("report_description_input")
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
                                val cleanTitle = title.trim()
                                val cleanLocation = location.trim()
                                val cleanDescription = description.trim()
                                validationError = when {
                                    cleanTitle.length < 4 -> "Judul laporan minimal 4 karakter."
                                    cleanLocation.length < 3 -> "Lokasi kejadian minimal 3 karakter."
                                    cleanDescription.length < 10 -> "Deskripsi laporan minimal 10 karakter."
                                    else -> null
                                }
                                if (validationError == null) {
                                    onSubmitReport(
                                        selectedCategory,
                                        cleanTitle,
                                        cleanLocation,
                                        cleanDescription,
                                        selectedUrgency
                                    ) { ticketCode ->
                                        submittedTicket = ticketCode
                                        title = ""
                                        location = ""
                                        description = ""
                                    }
                                }
                            },
                            enabled = !isSubmitting,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp)
                                .testTag("submit_report_button")
                        ) {
                            if (isSubmitting) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(20.dp),
                                    color = MaterialTheme.colorScheme.onPrimary,
                                    strokeWidth = 2.dp
                                )
                                Spacer(modifier = Modifier.width(10.dp))
                                Text("Mengirim Laporan...")
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.Send,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Kirim Laporan Warga")
                            }
                        }
                    }
                }
            }

            item { Spacer(modifier = Modifier.height(8.dp)) }
        }
    }

    submittedTicket?.let { code ->
        AlertDialog(
            onDismissRequest = { submittedTicket = null },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary
                )
            },
            title = { Text("Laporan Diterima") },
            text = {
                Column {
                    Text("Terima kasih atas kepedulian Anda terhadap lingkungan Kelurahan Mekarsari.")
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "Nomor Tiket: $code",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    submittedTicket = null
                    onNavigateToHistory()
                }) {
                    Text("Pantau Laporan")
                }
            },
            dismissButton = {
                TextButton(onClick = { submittedTicket = null }) {
                    Text("Tutup")
                }
            }
        )
    }
}

private fun categoryIcon(category: ReportCategory): ImageVector = when (category) {
    ReportCategory.INFRASTRUKTUR -> Icons.Rounded.Build
    ReportCategory.KEBERSIHAN -> Icons.Rounded.CleaningServices
    ReportCategory.PENERANGAN -> Icons.Rounded.Lightbulb
    ReportCategory.KEAMANAN -> Icons.Rounded.Security
    ReportCategory.SOSIAL -> Icons.Rounded.HealthAndSafety
    ReportCategory.ADMINISTRASI -> Icons.Rounded.SupportAgent
}
