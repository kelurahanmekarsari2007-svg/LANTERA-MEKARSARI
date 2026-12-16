package com.example.util

import com.example.data.model.CitizenReport
import com.example.data.model.LetterRequest
import com.example.data.model.LetterStatus
import com.example.data.model.LetterType
import com.example.data.model.ReportCategory
import com.example.data.model.ReportStatus
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

enum class RecapPeriodMode(val label: String, val noun: String) {
    HARIAN("Per Hari", "Harian"),
    BULANAN("Per Bulan", "Bulanan"),
    TAHUNAN("Per Tahun", "Tahunan")
}

enum class RecapServiceScope(val label: String) {
    SEMUA("Semua Layanan"),
    SURAT("Layanan Surat"),
    PENGADUAN("Pengaduan Warga")
}

data class RecapCategoryRow(
    val id: String,
    val title: String,
    val shortCode: String,
    val totalCount: Int,
    val pendingCount: Int,
    val inProgressCount: Int,
    val completedCount: Int,
    val cancelledCount: Int
)

data class RecapTimeBucketRow(
    val key: Int, // dayOfMonth (1..31) or monthIndex (0..11)
    val label: String,
    val letterCount: Int,
    val reportCount: Int
) {
    val totalCount: Int get() = letterCount + reportCount
}

data class AdminRecapSummary(
    val mode: RecapPeriodMode,
    val scope: RecapServiceScope,
    val year: Int,
    val monthZeroBased: Int,
    val dayOfMonth: Int,
    val periodTitle: String,
    val totalLetters: Int,
    val totalReports: Int,
    val completedLetters: Int,
    val completedReports: Int,
    val activeLetters: Int,
    val activeReports: Int,
    val cancelledLetters: Int,
    val cancelledReports: Int,
    val letterRows: List<RecapCategoryRow>,
    val reportRows: List<RecapCategoryRow>,
    val timeBreakdownTitle: String,
    val timeBuckets: List<RecapTimeBucketRow>,
    val filteredLetters: List<LetterRequest>,
    val filteredReports: List<CitizenReport>
) {
    val totalAll: Int get() = totalLetters + totalReports
    val totalCompleted: Int get() = completedLetters + completedReports
    val totalActive: Int get() = activeLetters + activeReports
    val totalCancelled: Int get() = cancelledLetters + cancelledReports
    val completionRatePercent: Int
        get() = if (totalAll == 0) 0 else ((totalCompleted * 100.0) / totalAll).toInt()
}

object AdminRecapCalculator {

    private val wibZone: TimeZone = TimeZone.getTimeZone("Asia/Jakarta")
    private val indonesianLocale: Locale = Locale("id", "ID")

    private val monthNames = listOf(
        "Januari", "Februari", "Maret", "April", "Mei", "Juni",
        "Juli", "Agustus", "September", "Oktober", "November", "Desember"
    )

    private val monthShortNames = listOf(
        "Jan", "Feb", "Mar", "Apr", "Mei", "Jun",
        "Jul", "Agu", "Sep", "Okt", "Nov", "Des"
    )

    fun monthLabel(monthZeroBased: Int): String =
        monthNames.getOrElse(monthZeroBased.coerceIn(0, 11)) { "Januari" }

    fun currentDateTriple(nowMillis: Long = System.currentTimeMillis()): Triple<Int, Int, Int> {
        val cal = Calendar.getInstance(wibZone, indonesianLocale).apply {
            timeInMillis = nowMillis
        }
        return Triple(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun shiftPeriod(
        mode: RecapPeriodMode,
        year: Int,
        monthZeroBased: Int,
        dayOfMonth: Int,
        delta: Int
    ): Triple<Int, Int, Int> {
        val cal = Calendar.getInstance(wibZone, indonesianLocale).apply {
            clear()
            set(year, monthZeroBased, dayOfMonth, 12, 0, 0)
        }
        when (mode) {
            RecapPeriodMode.HARIAN -> cal.add(Calendar.DAY_OF_MONTH, delta)
            RecapPeriodMode.BULANAN -> {
                cal.set(Calendar.DAY_OF_MONTH, 1)
                cal.add(Calendar.MONTH, delta)
            }
            RecapPeriodMode.TAHUNAN -> {
                cal.set(Calendar.DAY_OF_MONTH, 1)
                cal.add(Calendar.YEAR, delta)
            }
        }
        return Triple(
            cal.get(Calendar.YEAR),
            cal.get(Calendar.MONTH),
            cal.get(Calendar.DAY_OF_MONTH)
        )
    }

    fun millisFromDate(year: Int, monthZeroBased: Int, dayOfMonth: Int): Long {
        val cal = Calendar.getInstance(wibZone, indonesianLocale).apply {
            clear()
            set(year, monthZeroBased, dayOfMonth, 12, 0, 0)
        }
        return cal.timeInMillis
    }

    fun availableYears(
        letters: List<LetterRequest>,
        reports: List<CitizenReport>,
        currentYear: Int = currentDateTriple().first
    ): List<Int> {
        val years = mutableSetOf(currentYear)
        val cal = Calendar.getInstance(wibZone, indonesianLocale)
        letters.forEach { item ->
            resolveTimestampMillis(item)?.let { ms ->
                cal.timeInMillis = ms
                years += cal.get(Calendar.YEAR)
            }
        }
        reports.forEach { item ->
            resolveTimestampMillis(item)?.let { ms ->
                cal.timeInMillis = ms
                years += cal.get(Calendar.YEAR)
            }
        }
        return years.sortedDescending()
    }

    fun buildRecap(
        letters: List<LetterRequest>,
        reports: List<CitizenReport>,
        mode: RecapPeriodMode,
        scope: RecapServiceScope,
        year: Int,
        monthZeroBased: Int,
        dayOfMonth: Int
    ): AdminRecapSummary {
        val safeMonth = monthZeroBased.coerceIn(0, 11)
        val cal = Calendar.getInstance(wibZone, indonesianLocale).apply {
            clear()
            set(year, safeMonth, 1, 12, 0, 0)
        }
        val maxDayInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
        val safeDay = dayOfMonth.coerceIn(1, maxDayInMonth)

        val matchingLetters = if (scope == RecapServiceScope.PENGADUAN) {
            emptyList()
        } else {
            letters.filter { item ->
                val ms = resolveTimestampMillis(item) ?: return@filter false
                matchesPeriod(ms, mode, year, safeMonth, safeDay)
            }
        }

        val matchingReports = if (scope == RecapServiceScope.SURAT) {
            emptyList()
        } else {
            reports.filter { item ->
                val ms = resolveTimestampMillis(item) ?: return@filter false
                matchesPeriod(ms, mode, year, safeMonth, safeDay)
            }
        }

        val letterRows = LetterType.entries.map { type ->
            val group = matchingLetters.filter { LetterType.fromRaw(it.letterType) == type }
            RecapCategoryRow(
                id = type.name,
                title = type.title,
                shortCode = type.shortCode,
                totalCount = group.size,
                pendingCount = group.count { it.status == LetterStatus.DIAJUKAN.name },
                inProgressCount = group.count { it.status == LetterStatus.DIPROSES.name },
                completedCount = group.count { it.status == LetterStatus.SELESAI.name },
                cancelledCount = group.count { it.status == LetterStatus.DIBATALKAN.name }
            )
        }

        val reportRows = ReportCategory.entries.map { category ->
            val group = matchingReports.filter { ReportCategory.fromRaw(it.category) == category }
            RecapCategoryRow(
                id = category.name,
                title = category.label,
                shortCode = category.label,
                totalCount = group.size,
                pendingCount = group.count { it.status == ReportStatus.TERKIRIM.name },
                inProgressCount = group.count { it.status == ReportStatus.DITINDAKLANJUTI.name },
                completedCount = group.count { it.status == ReportStatus.SELESAI.name },
                cancelledCount = group.count { it.status == ReportStatus.DIBATALKAN.name }
            )
        }

        val (breakdownTitle, timeBuckets) = buildTimeBreakdown(
            mode = mode,
            year = year,
            monthZeroBased = safeMonth,
            letters = matchingLetters,
            reports = matchingReports
        )

        val periodTitle = formatPeriodTitle(mode, year, safeMonth, safeDay)

        return AdminRecapSummary(
            mode = mode,
            scope = scope,
            year = year,
            monthZeroBased = safeMonth,
            dayOfMonth = safeDay,
            periodTitle = periodTitle,
            totalLetters = matchingLetters.size,
            totalReports = matchingReports.size,
            completedLetters = matchingLetters.count { it.status == LetterStatus.SELESAI.name },
            completedReports = matchingReports.count { it.status == ReportStatus.SELESAI.name },
            activeLetters = matchingLetters.count {
                it.status == LetterStatus.DIAJUKAN.name || it.status == LetterStatus.DIPROSES.name
            },
            activeReports = matchingReports.count {
                it.status == ReportStatus.TERKIRIM.name || it.status == ReportStatus.DITINDAKLANJUTI.name
            },
            cancelledLetters = matchingLetters.count { it.status == LetterStatus.DIBATALKAN.name },
            cancelledReports = matchingReports.count { it.status == ReportStatus.DIBATALKAN.name },
            letterRows = letterRows,
            reportRows = reportRows,
            timeBreakdownTitle = breakdownTitle,
            timeBuckets = timeBuckets,
            filteredLetters = matchingLetters,
            filteredReports = matchingReports
        )
    }

    private fun buildTimeBreakdown(
        mode: RecapPeriodMode,
        year: Int,
        monthZeroBased: Int,
        letters: List<LetterRequest>,
        reports: List<CitizenReport>
    ): Pair<String, List<RecapTimeBucketRow>> {
        val cal = Calendar.getInstance(wibZone, indonesianLocale)
        return when (mode) {
            RecapPeriodMode.HARIAN -> {
                // Breakdown by 4 time blocks within the chosen day (Pagi, Siang, Sore, Malam)
                val labels = listOf(
                    0 to "00.00 – 05.59",
                    1 to "06.00 – 11.59",
                    2 to "12.00 – 17.59",
                    3 to "18.00 – 23.59"
                )
                val letterBySlot = IntArray(4)
                val reportBySlot = IntArray(4)
                letters.forEach { item ->
                    resolveTimestampMillis(item)?.let { ms ->
                        cal.timeInMillis = ms
                        val slot = (cal.get(Calendar.HOUR_OF_DAY) / 6).coerceIn(0, 3)
                        letterBySlot[slot]++
                    }
                }
                reports.forEach { item ->
                    resolveTimestampMillis(item)?.let { ms ->
                        cal.timeInMillis = ms
                        val slot = (cal.get(Calendar.HOUR_OF_DAY) / 6).coerceIn(0, 3)
                        reportBySlot[slot]++
                    }
                }
                val rows = labels.map { (slot, label) ->
                    RecapTimeBucketRow(
                        key = slot,
                        label = label,
                        letterCount = letterBySlot[slot],
                        reportCount = reportBySlot[slot]
                    )
                }
                "Distribusi Waktu Harian (WIB)" to rows
            }

            RecapPeriodMode.BULANAN -> {
                cal.clear()
                cal.set(year, monthZeroBased, 1, 12, 0, 0)
                val daysInMonth = cal.getActualMaximum(Calendar.DAY_OF_MONTH)
                val letterByDay = IntArray(daysInMonth + 1)
                val reportByDay = IntArray(daysInMonth + 1)
                letters.forEach { item ->
                    resolveTimestampMillis(item)?.let { ms ->
                        cal.timeInMillis = ms
                        val d = cal.get(Calendar.DAY_OF_MONTH).coerceIn(1, daysInMonth)
                        letterByDay[d]++
                    }
                }
                reports.forEach { item ->
                    resolveTimestampMillis(item)?.let { ms ->
                        cal.timeInMillis = ms
                        val d = cal.get(Calendar.DAY_OF_MONTH).coerceIn(1, daysInMonth)
                        reportByDay[d]++
                    }
                }
                val rows = (1..daysInMonth)
                    .filter { day -> letterByDay[day] + reportByDay[day] > 0 }
                    .map { day ->
                        RecapTimeBucketRow(
                            key = day,
                            label = "$day ${monthShortNames[monthZeroBased]} $year",
                            letterCount = letterByDay[day],
                            reportCount = reportByDay[day]
                        )
                    }
                "Rincian Tanggal Aktif (${monthNames[monthZeroBased]} $year)" to rows
            }

            RecapPeriodMode.TAHUNAN -> {
                val letterByMonth = IntArray(12)
                val reportByMonth = IntArray(12)
                letters.forEach { item ->
                    resolveTimestampMillis(item)?.let { ms ->
                        cal.timeInMillis = ms
                        val m = cal.get(Calendar.MONTH).coerceIn(0, 11)
                        letterByMonth[m]++
                    }
                }
                reports.forEach { item ->
                    resolveTimestampMillis(item)?.let { ms ->
                        cal.timeInMillis = ms
                        val m = cal.get(Calendar.MONTH).coerceIn(0, 11)
                        reportByMonth[m]++
                    }
                }
                val rows = (0..11).map { m ->
                    RecapTimeBucketRow(
                        key = m,
                        label = monthNames[m],
                        letterCount = letterByMonth[m],
                        reportCount = reportByMonth[m]
                    )
                }
                "Rekap Bulanan Tahun $year (Jan – Des)" to rows
            }
        }
    }

    private fun resolveTimestampMillis(item: LetterRequest): Long? =
        (item.createdAt ?: item.updatedAt)?.toDate()?.time

    private fun resolveTimestampMillis(item: CitizenReport): Long? =
        (item.createdAt ?: item.updatedAt)?.toDate()?.time

    private fun matchesPeriod(
        millis: Long,
        mode: RecapPeriodMode,
        targetYear: Int,
        targetMonthZeroBased: Int,
        targetDayOfMonth: Int
    ): Boolean {
        val cal = Calendar.getInstance(wibZone, indonesianLocale).apply {
            timeInMillis = millis
        }
        val y = cal.get(Calendar.YEAR)
        val m = cal.get(Calendar.MONTH)
        val d = cal.get(Calendar.DAY_OF_MONTH)
        return when (mode) {
            RecapPeriodMode.HARIAN -> y == targetYear && m == targetMonthZeroBased && d == targetDayOfMonth
            RecapPeriodMode.BULANAN -> y == targetYear && m == targetMonthZeroBased
            RecapPeriodMode.TAHUNAN -> y == targetYear
        }
    }

    private fun formatPeriodTitle(
        mode: RecapPeriodMode,
        year: Int,
        monthZeroBased: Int,
        dayOfMonth: Int
    ): String {
        return when (mode) {
            RecapPeriodMode.HARIAN -> {
                val cal = Calendar.getInstance(wibZone, indonesianLocale).apply {
                    clear()
                    set(year, monthZeroBased, dayOfMonth, 12, 0, 0)
                }
                val fmt = SimpleDateFormat("EEEE, dd MMMM yyyy", indonesianLocale).apply {
                    timeZone = wibZone
                }
                fmt.format(Date(cal.timeInMillis))
            }
            RecapPeriodMode.BULANAN -> "${monthNames[monthZeroBased]} $year"
            RecapPeriodMode.TAHUNAN -> "Tahun $year"
        }
    }
}
