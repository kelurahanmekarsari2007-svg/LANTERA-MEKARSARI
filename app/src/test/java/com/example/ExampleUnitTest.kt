package com.example

import com.example.data.model.CitizenReport
import com.example.data.model.LetterRequest
import com.example.data.model.LetterStatus
import com.example.data.model.LetterType
import com.example.data.model.ReportCategory
import com.example.data.model.ReportStatus
import com.example.util.AdminRecapCalculator
import com.example.util.RecapPeriodMode
import com.example.util.RecapServiceScope
import com.google.firebase.Timestamp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Calendar
import java.util.TimeZone

class ExampleUnitTest {

    private fun wibTimestamp(year: Int, monthZeroBased: Int, day: Int, hour: Int = 10): Timestamp {
        val cal = Calendar.getInstance(TimeZone.getTimeZone("Asia/Jakarta")).apply {
            clear()
            set(year, monthZeroBased, day, hour, 30, 0)
        }
        return Timestamp(cal.time)
    }

    private val sampleLetters = listOf(
        LetterRequest(
            id = "l1",
            trackingCode = "LTR-01",
            letterType = LetterType.SKU.name,
            status = LetterStatus.SELESAI.name,
            createdAt = wibTimestamp(2026, Calendar.DECEMBER, 15, 9)
        ),
        LetterRequest(
            id = "l2",
            trackingCode = "LTR-02",
            letterType = LetterType.SKU.name,
            status = LetterStatus.DIAJUKAN.name,
            createdAt = wibTimestamp(2026, Calendar.DECEMBER, 15, 14)
        ),
        LetterRequest(
            id = "l3",
            trackingCode = "LTR-03",
            letterType = LetterType.SKTM.name,
            status = LetterStatus.DIPROSES.name,
            createdAt = wibTimestamp(2026, Calendar.DECEMBER, 10, 11)
        ),
        LetterRequest(
            id = "l4",
            trackingCode = "LTR-04",
            letterType = LetterType.DOMISILI.name,
            status = LetterStatus.SELESAI.name,
            createdAt = wibTimestamp(2026, Calendar.NOVEMBER, 20, 8)
        ),
        LetterRequest(
            id = "l5",
            trackingCode = "LTR-05",
            letterType = LetterType.BELUM_MENIKAH.name,
            status = LetterStatus.DIBATALKAN.name,
            createdAt = wibTimestamp(2025, Calendar.DECEMBER, 15, 10)
        )
    )

    private val sampleReports = listOf(
        CitizenReport(
            id = "r1",
            ticketCode = "ADU-01",
            category = ReportCategory.INFRASTRUKTUR.name,
            status = ReportStatus.SELESAI.name,
            createdAt = wibTimestamp(2026, Calendar.DECEMBER, 15, 16)
        ),
        CitizenReport(
            id = "r2",
            ticketCode = "ADU-02",
            category = ReportCategory.KEBERSIHAN.name,
            status = ReportStatus.TERKIRIM.name,
            createdAt = wibTimestamp(2026, Calendar.JANUARY, 5, 8)
        )
    )

    @Test
    fun dailyRecap_filtersExactDayAndCountsCategories() {
        val recap = AdminRecapCalculator.buildRecap(
            letters = sampleLetters,
            reports = sampleReports,
            mode = RecapPeriodMode.HARIAN,
            scope = RecapServiceScope.SEMUA,
            year = 2026,
            monthZeroBased = Calendar.DECEMBER,
            dayOfMonth = 15
        )

        assertEquals(2, recap.totalLetters)
        assertEquals(1, recap.totalReports)
        assertEquals(3, recap.totalAll)
        assertEquals(2, recap.totalCompleted)

        val skuRow = recap.letterRows.first { it.id == LetterType.SKU.name }
        assertEquals(2, skuRow.totalCount)
        assertEquals(1, skuRow.completedCount)
        assertEquals(1, skuRow.pendingCount)

        val infraRow = recap.reportRows.first { it.id == ReportCategory.INFRASTRUKTUR.name }
        assertEquals(1, infraRow.totalCount)
        assertEquals(1, infraRow.completedCount)
    }

    @Test
    fun monthlyRecap_aggregatesFullMonthAndActiveDayBuckets() {
        val recap = AdminRecapCalculator.buildRecap(
            letters = sampleLetters,
            reports = sampleReports,
            mode = RecapPeriodMode.BULANAN,
            scope = RecapServiceScope.SEMUA,
            year = 2026,
            monthZeroBased = Calendar.DECEMBER,
            dayOfMonth = 1
        )

        assertEquals(3, recap.totalLetters)
        assertEquals(1, recap.totalReports)
        assertEquals(2, recap.timeBuckets.size) // 10 Des and 15 Des
        assertEquals(10, recap.timeBuckets[0].key)
        assertEquals(1, recap.timeBuckets[0].letterCount)
        assertEquals(15, recap.timeBuckets[1].key)
        assertEquals(2, recap.timeBuckets[1].letterCount)
        assertEquals(1, recap.timeBuckets[1].reportCount)
    }

    @Test
    fun yearlyRecap_aggregatesFullYearAndTwelveMonths() {
        val recap = AdminRecapCalculator.buildRecap(
            letters = sampleLetters,
            reports = sampleReports,
            mode = RecapPeriodMode.TAHUNAN,
            scope = RecapServiceScope.SEMUA,
            year = 2026,
            monthZeroBased = Calendar.DECEMBER,
            dayOfMonth = 1
        )

        assertEquals(4, recap.totalLetters)
        assertEquals(2, recap.totalReports)
        assertEquals(12, recap.timeBuckets.size)
        assertEquals(1, recap.timeBuckets[Calendar.JANUARY].reportCount)
        assertEquals(1, recap.timeBuckets[Calendar.NOVEMBER].letterCount)
        assertEquals(3, recap.timeBuckets[Calendar.DECEMBER].letterCount)
        assertEquals(1, recap.timeBuckets[Calendar.DECEMBER].reportCount)
    }

    @Test
    fun scopeFilter_excludesOtherDomain() {
        val suratOnly = AdminRecapCalculator.buildRecap(
            letters = sampleLetters,
            reports = sampleReports,
            mode = RecapPeriodMode.TAHUNAN,
            scope = RecapServiceScope.SURAT,
            year = 2026,
            monthZeroBased = Calendar.DECEMBER,
            dayOfMonth = 1
        )

        assertEquals(4, suratOnly.totalLetters)
        assertEquals(0, suratOnly.totalReports)
        assertTrue(suratOnly.reportRows.all { it.totalCount == 0 })
    }
}
