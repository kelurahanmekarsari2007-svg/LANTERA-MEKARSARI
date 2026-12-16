package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Assignment
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.ExpandLess
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Today
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.data.model.CitizenReport
import com.example.data.model.LetterRequest
import com.example.data.model.LetterStatus
import com.example.data.model.LetterType
import com.example.data.model.ReportCategory
import com.example.data.model.ReportStatus
import com.example.util.AdminRecapCalculator
import com.example.util.AdminRecapPdfPrinter
import com.example.util.RecapCategoryRow
import com.example.util.RecapPeriodMode
import com.example.util.RecapServiceScope
import com.example.util.RecapTimeBucketRow
import kotlinx.coroutines.launch
import java.util.Calendar
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminRecapSection(
    staffEmail: String,
    letters: List<LetterRequest>,
    reports: List<CitizenReport>,
    onNotifyMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val todayTriple = remember { AdminRecapCalculator.currentDateTriple() }
    var periodMode by rememberSaveable { mutableStateOf(RecapPeriodMode.BULANAN) }
    var serviceScope by rememberSaveable { mutableStateOf(RecapServiceScope.SEMUA) }
    var selectedYear by rememberSaveable { mutableIntStateOf(todayTriple.first) }
    var selectedMonth by rememberSaveable { mutableIntStateOf(todayTriple.second) }
    var selectedDay by rememberSaveable { mutableIntStateOf(todayTriple.third) }

    var showDailyPicker by remember { mutableStateOf(false) }
    var showMonthYearPicker by remember { mutableStateOf(false) }
    var showYearPicker by remember { mutableStateOf(false) }
    var isExportingPdf by remember { mutableStateOf(false) }
    var expandedCategoryKey by rememberSaveable { mutableStateOf<String?>(null) }

    val availableYears = remember(letters, reports, todayTriple.first) {
        AdminRecapCalculator.availableYears(letters, reports, todayTriple.first)
    }

    val recap = remember(
        letters,
        reports,
        periodMode,
        serviceScope,
        selectedYear,
        selectedMonth,
        selectedDay
    ) {
        AdminRecapCalculator.buildRecap(
            letters = letters,
            reports = reports,
            mode = periodMode,
            scope = serviceScope,
            year = selectedYear,
            monthZeroBased = selectedMonth,
            dayOfMonth = selectedDay
        )
    }

    Box(modifier = modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .widthIn(max = 720.dp)
                .align(Alignment.TopCenter)
                .testTag("admin_recap_list"),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Period & Scope Controls Card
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
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    imageVector = Icons.Rounded.BarChart,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Periode Rekap Admin",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            TextButton(
                                onClick = {
                                    val now = AdminRecapCalculator.currentDateTriple()
                                    selectedYear = now.first
                                    selectedMonth = now.second
                                    selectedDay = now.third
                                },
                                modifier = Modifier.testTag("recap_reset_today_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Today,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    when (periodMode) {
                                        RecapPeriodMode.HARIAN -> "Hari Ini"
                                        RecapPeriodMode.BULANAN -> "Bulan Ini"
                                        RecapPeriodMode.TAHUNAN -> "Tahun Ini"
                                    }
                                )
                            }
                        }

                        // Granularity Chips: Per Hari / Per Bulan / Per Tahun
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            RecapPeriodMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = periodMode == mode,
                                    onClick = { periodMode = mode },
                                    label = { Text(mode.label) },
                                    modifier = Modifier.testTag("recap_mode_${mode.name.lowercase()}")
                                )
                            }
                        }

                        // Period Stepper & Picker Trigger
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 4.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                IconButton(
                                    onClick = {
                                        val shifted = AdminRecapCalculator.shiftPeriod(
                                            periodMode,
                                            selectedYear,
                                            selectedMonth,
                                            selectedDay,
                                            delta = -1
                                        )
                                        selectedYear = shifted.first
                                        selectedMonth = shifted.second
                                        selectedDay = shifted.third
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("recap_prev_period_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                        contentDescription = "Periode sebelumnya"
                                    )
                                }

                                Row(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable {
                                            when (periodMode) {
                                                RecapPeriodMode.HARIAN -> showDailyPicker = true
                                                RecapPeriodMode.BULANAN -> showMonthYearPicker = true
                                                RecapPeriodMode.TAHUNAN -> showYearPicker = true
                                            }
                                        }
                                        .padding(horizontal = 8.dp, vertical = 10.dp)
                                        .testTag("recap_pick_period_button"),
                                    horizontalArrangement = Arrangement.Center,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.CalendarMonth,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = recap.periodTitle,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }

                                IconButton(
                                    onClick = {
                                        val shifted = AdminRecapCalculator.shiftPeriod(
                                            periodMode,
                                            selectedYear,
                                            selectedMonth,
                                            selectedDay,
                                            delta = 1
                                        )
                                        selectedYear = shifted.first
                                        selectedMonth = shifted.second
                                        selectedDay = shifted.third
                                    },
                                    modifier = Modifier
                                        .size(48.dp)
                                        .testTag("recap_next_period_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                        contentDescription = "Periode berikutnya"
                                    )
                                }
                            }
                        }

                        // Service Scope Filter (Semua / Surat / Pengaduan)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            RecapServiceScope.entries.forEach { itemScope ->
                                FilterChip(
                                    selected = serviceScope == itemScope,
                                    onClick = { serviceScope = itemScope },
                                    label = { Text(itemScope.label) },
                                    modifier = Modifier.testTag("recap_scope_${itemScope.name.lowercase()}")
                                )
                            }
                        }

                        // Print & PDF Share Buttons
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    val ok = AdminRecapPdfPrinter.printRecap(context, recap, staffEmail)
                                    onNotifyMessage(
                                        if (ok) "Dokumen rekap ${recap.mode.noun.lowercase()} (${recap.periodTitle}) siap dicetak."
                                        else "Layanan cetak tidak tersedia pada perangkat ini."
                                    )
                                },
                                enabled = !isExportingPdf,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("recap_print_button")
                            ) {
                                Icon(Icons.Rounded.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Cetak Rekap")
                            }
                            OutlinedButton(
                                onClick = {
                                    if (isExportingPdf) return@OutlinedButton
                                    scope.launch {
                                        isExportingPdf = true
                                        AdminRecapPdfPrinter.shareRecapPdf(context, recap, staffEmail)
                                            .onSuccess {
                                                onNotifyMessage("PDF rekap ${recap.periodTitle} siap disimpan atau dibagikan.")
                                            }
                                            .onFailure { err ->
                                                onNotifyMessage(err.localizedMessage ?: "Gagal mengekspor PDF rekap.")
                                            }
                                        isExportingPdf = false
                                    }
                                },
                                enabled = !isExportingPdf,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("recap_share_pdf_button")
                            ) {
                                Icon(Icons.Rounded.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Simpan / PDF")
                            }
                        }
                    }
                }
            }

            // KPI Summary Card
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Ringkasan ${recap.mode.noun}",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                            StatusBadge(
                                label = "Selesai ${recap.completionRatePercent}%",
                                backgroundColor = MaterialTheme.colorScheme.surface,
                                textColor = MaterialTheme.colorScheme.primary
                            )
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            RecapKpiTile(
                                value = recap.totalAll,
                                label = "Total Masuk",
                                modifier = Modifier.weight(1f)
                            )
                            if (serviceScope != RecapServiceScope.PENGADUAN) {
                                RecapKpiTile(
                                    value = recap.totalLetters,
                                    label = "Surat",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (serviceScope != RecapServiceScope.SURAT) {
                                RecapKpiTile(
                                    value = recap.totalReports,
                                    label = "Pengaduan",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            RecapKpiTile(
                                value = recap.totalCompleted,
                                label = "Selesai",
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // Section A: Letter Types Recap
            if (serviceScope != RecapServiceScope.PENGADUAN) {
                item {
                    RecapSectionHeader(
                        icon = Icons.Rounded.Assignment,
                        title = "Rekap Layanan Surat per Jenis",
                        subtitle = "${recap.totalLetters} berkas pada ${recap.periodTitle}",
                        accentColor = MaterialTheme.colorScheme.primary
                    )
                }

                items(recap.letterRows, key = { "LTR_${it.id}" }) { row ->
                    val maxTotal = (recap.letterRows.maxOfOrNull { it.totalCount } ?: 1).coerceAtLeast(1)
                    val matchingItems = remember(recap.filteredLetters, row.id) {
                        recap.filteredLetters.filter { LetterType.fromRaw(it.letterType).name == row.id }
                    }
                    val expandKey = "LTR_${row.id}"
                    RecapCategoryCard(
                        row = row,
                        maxCountInSection = maxTotal,
                        pendingLabel = "Diajukan",
                        inProgressLabel = "Diproses",
                        barColor = MaterialTheme.colorScheme.primary,
                        isExpanded = expandedCategoryKey == expandKey,
                        onToggleExpand = {
                            expandedCategoryKey = if (expandedCategoryKey == expandKey) null else expandKey
                        },
                        expandedContent = {
                            if (matchingItems.isEmpty()) {
                                Text(
                                    text = "Belum ada pengajuan ${row.shortCode} pada periode ini.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    matchingItems.take(8).forEach { req ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "${req.trackingCode} • ${req.applicantName}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = req.purpose,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            LetterStatusPill(LetterStatus.fromRaw(req.status))
                                        }
                                    }
                                    if (matchingItems.size > 8) {
                                        Text(
                                            text = "+${matchingItems.size - 8} pengajuan lainnya (lihat PDF untuk daftar lengkap)",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                        }
                    )
                }
            }

            // Section B: Citizen Reports Recap
            if (serviceScope != RecapServiceScope.SURAT) {
                item {
                    RecapSectionHeader(
                        icon = Icons.Rounded.Campaign,
                        title = "Rekap Pengaduan Warga per Kategori",
                        subtitle = "${recap.totalReports} laporan pada ${recap.periodTitle}",
                        accentColor = MaterialTheme.colorScheme.secondary
                    )
                }

                items(recap.reportRows, key = { "RPT_${it.id}" }) { row ->
                    val maxTotal = (recap.reportRows.maxOfOrNull { it.totalCount } ?: 1).coerceAtLeast(1)
                    val matchingItems = remember(recap.filteredReports, row.id) {
                        recap.filteredReports.filter { ReportCategory.fromRaw(it.category).name == row.id }
                    }
                    val expandKey = "RPT_${row.id}"
                    RecapCategoryCard(
                        row = row,
                        maxCountInSection = maxTotal,
                        pendingLabel = "Terkirim",
                        inProgressLabel = "Ditindaklanjuti",
                        barColor = MaterialTheme.colorScheme.secondary,
                        isExpanded = expandedCategoryKey == expandKey,
                        onToggleExpand = {
                            expandedCategoryKey = if (expandedCategoryKey == expandKey) null else expandKey
                        },
                        expandedContent = {
                            if (matchingItems.isEmpty()) {
                                Text(
                                    text = "Belum ada pengaduan ${row.title} pada periode ini.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    matchingItems.take(8).forEach { rpt ->
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = "${rpt.ticketCode} • ${rpt.title}",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    fontWeight = FontWeight.SemiBold,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = rpt.location,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            ReportStatusPill(ReportStatus.fromRaw(rpt.status))
                                        }
                                    }
                                    if (matchingItems.size > 8) {
                                        Text(
                                            text = "+${matchingItems.size - 8} pengaduan lainnya",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                }
                            }
                        }
                    )
                }
            }

            // Section C: Time-series Breakdown Card
            item {
                TimeBreakdownCard(
                    title = recap.timeBreakdownTitle,
                    mode = periodMode,
                    buckets = recap.timeBuckets,
                    onDrillDownBucket = { bucket ->
                        when (periodMode) {
                            RecapPeriodMode.TAHUNAN -> {
                                selectedMonth = bucket.key
                                periodMode = RecapPeriodMode.BULANAN
                            }
                            RecapPeriodMode.BULANAN -> {
                                selectedDay = bucket.key
                                periodMode = RecapPeriodMode.HARIAN
                            }
                            RecapPeriodMode.HARIAN -> Unit
                        }
                    }
                )
            }

            item { Spacer(modifier = Modifier.height(12.dp)) }
        }
    }

    // ---- PERIOD PICKER DIALOGS ----

    if (showDailyPicker) {
        val initialMillis = remember(selectedYear, selectedMonth, selectedDay) {
            Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                clear()
                set(selectedYear, selectedMonth, selectedDay, 12, 0, 0)
            }.timeInMillis
        }
        val datePickerState = rememberDatePickerState(initialSelectedDateMillis = initialMillis)
        DatePickerDialog(
            onDismissRequest = { showDailyPicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { utcMillis ->
                            val utcCal = Calendar.getInstance(TimeZone.getTimeZone("UTC")).apply {
                                timeInMillis = utcMillis
                            }
                            selectedYear = utcCal.get(Calendar.YEAR)
                            selectedMonth = utcCal.get(Calendar.MONTH)
                            selectedDay = utcCal.get(Calendar.DAY_OF_MONTH)
                        }
                        showDailyPicker = false
                    }
                ) {
                    Text("Pilih")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDailyPicker = false }) {
                    Text("Batal")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }

    if (showMonthYearPicker) {
        MonthYearPickerDialog(
            currentYear = selectedYear,
            currentMonthZeroBased = selectedMonth,
            availableYears = availableYears,
            onDismiss = { showMonthYearPicker = false },
            onSelect = { year, month ->
                selectedYear = year
                selectedMonth = month
                showMonthYearPicker = false
            }
        )
    }

    if (showYearPicker) {
        YearPickerDialog(
            currentYear = selectedYear,
            availableYears = availableYears,
            onDismiss = { showYearPicker = false },
            onSelect = { year ->
                selectedYear = year
                showYearPicker = false
            }
        )
    }
}

@Composable
private fun RecapKpiTile(
    value: Int,
    label: String,
    modifier: Modifier = Modifier
) {
    Surface(
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.88f),
        shape = RoundedCornerShape(14.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = value.toString(),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun RecapSectionHeader(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
    accentColor: Color
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = accentColor,
            modifier = Modifier.size(20.dp)
        )
        Spacer(modifier = Modifier.width(8.dp))
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun RecapCategoryCard(
    row: RecapCategoryRow,
    maxCountInSection: Int,
    pendingLabel: String,
    inProgressLabel: String,
    barColor: Color,
    isExpanded: Boolean,
    onToggleExpand: () -> Unit,
    expandedContent: @Composable () -> Unit
) {
    val targetFraction = (row.totalCount.toFloat() / maxCountInSection.toFloat()).coerceIn(0f, 1f)
    val animatedFraction by animateFloatAsState(targetValue = targetFraction, label = "recap_bar")

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .clickable(onClick = onToggleExpand)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = row.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                StatusBadge(
                    label = "${row.totalCount} total",
                    backgroundColor = if (row.totalCount > 0) barColor.copy(alpha = 0.14f)
                    else MaterialTheme.colorScheme.surfaceContainerHigh,
                    textColor = if (row.totalCount > 0) barColor
                    else MaterialTheme.colorScheme.onSurfaceVariant
                )
                Icon(
                    imageVector = if (isExpanded) Icons.Rounded.ExpandLess else Icons.Rounded.ExpandMore,
                    contentDescription = if (isExpanded) "Tutup rincian" else "Lihat rincian",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp)
                )
            }

            // Proportional bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(8.dp)
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            ) {
                if (animatedFraction > 0f) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(animatedFraction)
                            .fillMaxHeight()
                            .clip(RoundedCornerShape(50))
                            .background(barColor)
                    )
                }
            }

            // Status count chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MiniCountTag("$pendingLabel: ${row.pendingCount}")
                MiniCountTag("$inProgressLabel: ${row.inProgressCount}")
                MiniCountTag("Selesai: ${row.completedCount}")
                if (row.cancelledCount > 0) {
                    MiniCountTag("Batal: ${row.cancelledCount}")
                }
            }

            AnimatedVisibility(visible = isExpanded) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    HorizontalDivider()
                    expandedContent()
                }
            }
        }
    }
}

@Composable
private fun MiniCountTag(text: String) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun TimeBreakdownCard(
    title: String,
    mode: RecapPeriodMode,
    buckets: List<RecapTimeBucketRow>,
    onDrillDownBucket: (RecapTimeBucketRow) -> Unit
) {
    val maxBucket = (buckets.maxOfOrNull { it.totalCount } ?: 1).coerceAtLeast(1)
    val canDrillDown = mode == RecapPeriodMode.TAHUNAN || mode == RecapPeriodMode.BULANAN

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest
        ),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            if (canDrillDown && buckets.isNotEmpty()) {
                Text(
                    text = if (mode == RecapPeriodMode.TAHUNAN) {
                        "Ketuk bulan untuk membuka rincian bulanan."
                    } else {
                        "Ketuk tanggal untuk membuka rincian harian."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            HorizontalDivider()

            if (buckets.isEmpty()) {
                Text(
                    text = "Belum ada aktivitas masuk pada periode ini.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                buckets.forEach { bucket ->
                    val frac = (bucket.totalCount.toFloat() / maxBucket.toFloat()).coerceIn(0f, 1f)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .then(
                                if (canDrillDown) Modifier.clickable { onDrillDownBucket(bucket) }
                                else Modifier
                            )
                            .padding(vertical = 6.dp, horizontal = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = bucket.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = if (bucket.totalCount > 0) FontWeight.SemiBold else FontWeight.Normal,
                                color = if (bucket.totalCount > 0) MaterialTheme.colorScheme.onSurface
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${bucket.letterCount} Surat • ${bucket.reportCount} Aduan (${bucket.totalCount})",
                                style = MaterialTheme.typography.labelSmall,
                                color = if (bucket.totalCount > 0) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(50))
                                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        ) {
                            if (frac > 0f) {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth(frac)
                                        .fillMaxHeight()
                                        .clip(RoundedCornerShape(50))
                                        .background(MaterialTheme.colorScheme.primary)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthYearPickerDialog(
    currentYear: Int,
    currentMonthZeroBased: Int,
    availableYears: List<Int>,
    onDismiss: () -> Unit,
    onSelect: (year: Int, monthZeroBased: Int) -> Unit
) {
    var pickedYear by remember(currentYear) { mutableIntStateOf(currentYear) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pilih Bulan & Tahun") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val years = (availableYears + listOf(pickedYear - 1, pickedYear, pickedYear + 1))
                        .distinct()
                        .sortedDescending()
                    years.forEach { yr ->
                        FilterChip(
                            selected = pickedYear == yr,
                            onClick = { pickedYear = yr },
                            label = { Text(yr.toString()) }
                        )
                    }
                }
                HorizontalDivider()
                // 4x3 grid of months
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    for (rowIdx in 0 until 4) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            for (colIdx in 0 until 3) {
                                val m = rowIdx * 3 + colIdx
                                val selected = pickedYear == currentYear && m == currentMonthZeroBased
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = if (selected) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceContainerLow,
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { onSelect(pickedYear, m) }
                                ) {
                                    Text(
                                        text = AdminRecapCalculator.monthLabel(m),
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                                        else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Tutup")
            }
        }
    )
}

@Composable
private fun YearPickerDialog(
    currentYear: Int,
    availableYears: List<Int>,
    onDismiss: () -> Unit,
    onSelect: (Int) -> Unit
) {
    val years = remember(currentYear, availableYears) {
        (availableYears + listOf(currentYear - 2, currentYear - 1, currentYear, currentYear + 1))
            .distinct()
            .sortedDescending()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Pilih Tahun Rekap") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                years.forEach { yr ->
                    val selected = yr == currentYear
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = if (selected) MaterialTheme.colorScheme.primaryContainer
                        else MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .clickable { onSelect(yr) }
                    ) {
                        Text(
                            text = "Tahun $yr",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                            color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer
                            else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Tutup")
            }
        }
    )
}
