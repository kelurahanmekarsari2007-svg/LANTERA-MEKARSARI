package com.example.data.repository

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

data class PbbReceivableRecord(
    val no: Int,
    val nop: String,
    val normalizedNop: String,
    val blockCode: String,
    val taxYear: String,
    val taxpayerName: String,
    val spptCount: Int
)

object PbbReceivableStore {

    private const val ASSET_FILE_NAME = "piutang_pbb_mekarsari_2026.tsv"
    private const val CUSTOM_DB_FILE_NAME = "piutang_pbb_mekarsari_2026_edited.tsv"
    private val loadMutex = Mutex()

    @Volatile
    private var cachedRecords: List<PbbReceivableRecord>? = null

    private val _dataVersion = MutableStateFlow(0)
    val dataVersion: StateFlow<Int> = _dataVersion.asStateFlow()

    private fun customDbFile(context: Context): File =
        File(context.applicationContext.filesDir, CUSTOM_DB_FILE_NAME)

    fun hasCustomEdits(context: Context): Boolean = customDbFile(context).exists()

    suspend fun loadRecords(context: Context): List<PbbReceivableRecord> {
        cachedRecords?.let { return it }
        return loadMutex.withLock {
            cachedRecords?.let { return it }
            val loaded = withContext(Dispatchers.IO) {
                val customFile = customDbFile(context)
                if (customFile.exists()) {
                    parseLines(customFile.readLines(Charsets.UTF_8).asSequence())
                } else {
                    context.assets.open(ASSET_FILE_NAME).bufferedReader(Charsets.UTF_8).useLines { lines ->
                        parseLines(lines)
                    }
                }
            }
            cachedRecords = loaded
            loaded
        }
    }

    suspend fun upsertRecord(
        context: Context,
        nop: String,
        taxYear: String,
        taxpayerName: String,
        spptCount: Int,
        editingNo: Int? = null
    ): Result<PbbReceivableRecord> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanNop = nop.trim()
            val cleanYear = taxYear.trim().ifBlank { "2026" }
            val cleanName = taxpayerName.trim().uppercase()
            val cleanSppt = spptCount.coerceAtLeast(1)

            require(cleanNop.filter { it.isDigit() }.length >= 10) {
                "NOP harus diisi minimal 10 digit angka (format PBB)."
            }
            require(cleanName.length >= 2) {
                "Nama Wajib Pajak minimal 2 karakter."
            }
            require(cleanYear.matches(Regex("^[0-9]{4}$"))) {
                "Tahun Pajak harus 4 digit angka."
            }

            loadMutex.withLock {
                val current = loadRecordsUnsafe(context).toMutableList()
                val assignedNo = editingNo ?: ((current.maxOfOrNull { it.no } ?: 0) + 1)
                val block = extractBlockCode(cleanNop)
                val updatedRecord = PbbReceivableRecord(
                    no = assignedNo,
                    nop = cleanNop,
                    normalizedNop = cleanNop.filter { it.isDigit() },
                    blockCode = block,
                    taxYear = cleanYear,
                    taxpayerName = cleanName,
                    spptCount = cleanSppt
                )

                val existingIndex = if (editingNo != null) {
                    current.indexOfFirst { it.no == editingNo }
                } else {
                    -1
                }
                if (existingIndex >= 0) {
                    current[existingIndex] = updatedRecord
                } else {
                    current.add(0, updatedRecord)
                }

                persistRecordsUnsafe(context, current)
                cachedRecords = current
                _dataVersion.value = _dataVersion.value + 1
                updatedRecord
            }
        }
    }

    suspend fun deleteRecord(context: Context, recordNo: Int): Result<Unit> = withContext(Dispatchers.IO) {
        runCatching {
            loadMutex.withLock {
                val current = loadRecordsUnsafe(context).toMutableList()
                val removed = current.removeAll { it.no == recordNo }
                require(removed) { "Data PBB No. $recordNo tidak ditemukan." }
                persistRecordsUnsafe(context, current)
                cachedRecords = current
                _dataVersion.value = _dataVersion.value + 1
            }
        }
    }

    suspend fun resetToBundledDefault(context: Context): Result<List<PbbReceivableRecord>> =
        withContext(Dispatchers.IO) {
            runCatching {
                loadMutex.withLock {
                    val customFile = customDbFile(context)
                    if (customFile.exists()) {
                        customFile.delete()
                    }
                    val fresh = context.assets.open(ASSET_FILE_NAME)
                        .bufferedReader(Charsets.UTF_8)
                        .useLines { parseLines(it) }
                    cachedRecords = fresh
                    _dataVersion.value = _dataVersion.value + 1
                    fresh
                }
            }
        }

    fun filterRecords(
        records: List<PbbReceivableRecord>,
        query: String,
        selectedBlock: String?
    ): List<PbbReceivableRecord> {
        val trimmed = query.trim()
        val normalizedDigits = trimmed.filter { it.isDigit() }
        val upperQuery = trimmed.uppercase()

        return records.filter { record ->
            val blockMatches = selectedBlock == null || record.blockCode == selectedBlock
            if (!blockMatches) return@filter false
            if (trimmed.isEmpty()) return@filter true

            val nameMatches = record.taxpayerName.uppercase().contains(upperQuery)
            val nopMatches = record.nop.contains(trimmed, ignoreCase = true) ||
                (normalizedDigits.isNotEmpty() && record.normalizedNop.contains(normalizedDigits))
            val numberMatches = trimmed.toIntOrNull()?.let { it == record.no } == true

            nameMatches || nopMatches || numberMatches
        }
    }

    private fun loadRecordsUnsafe(context: Context): List<PbbReceivableRecord> {
        cachedRecords?.let { return it }
        val customFile = customDbFile(context)
        return if (customFile.exists()) {
            parseLines(customFile.readLines(Charsets.UTF_8).asSequence())
        } else {
            context.assets.open(ASSET_FILE_NAME).bufferedReader(Charsets.UTF_8).useLines { lines ->
                parseLines(lines)
            }
        }
    }

    private fun persistRecordsUnsafe(context: Context, records: List<PbbReceivableRecord>) {
        val target = customDbFile(context)
        val tmp = File(target.parentFile, "${target.name}.tmp")
        tmp.bufferedWriter(Charsets.UTF_8).use { writer ->
            records.forEach { rec ->
                val safeName = rec.taxpayerName.replace('\t', ' ').replace('\n', ' ')
                val safeNop = rec.nop.replace('\t', ' ').replace('\n', ' ')
                val safeYear = rec.taxYear.replace('\t', ' ').replace('\n', ' ')
                writer.write("${rec.no}\t$safeNop\t$safeYear\t$safeName\t${rec.spptCount}")
                writer.newLine()
            }
        }
        if (target.exists()) target.delete()
        tmp.renameTo(target)
    }

    private fun parseLines(lines: Sequence<String>): List<PbbReceivableRecord> =
        lines.mapNotNull { line ->
            val parts = line.split('\t')
            if (parts.size < 5) return@mapNotNull null
            val no = parts[0].trim().toIntOrNull() ?: return@mapNotNull null
            val nop = parts[1].trim()
            val year = parts[2].trim()
            val name = parts[3].trim()
            val sppt = parts[4].trim().toIntOrNull() ?: 1
            PbbReceivableRecord(
                no = no,
                nop = nop,
                normalizedNop = nop.filter { it.isDigit() },
                blockCode = extractBlockCode(nop),
                taxYear = year,
                taxpayerName = name,
                spptCount = sppt
            )
        }.toList()

    private fun extractBlockCode(nop: String): String =
        nop.split('-').getOrNull(2)?.substringBefore('.')?.take(6).orEmpty()
}
