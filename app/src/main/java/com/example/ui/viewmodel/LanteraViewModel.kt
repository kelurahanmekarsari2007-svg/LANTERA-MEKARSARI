package com.example.ui.viewmodel

import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.model.CitizenProfile
import com.example.data.model.CitizenReport
import com.example.data.model.LetterRequest
import com.example.data.model.LetterStatus
import com.example.data.model.LetterType
import com.example.data.model.OfficialSigner
import com.example.data.model.ReportCategory
import com.example.data.model.ReportStatus
import com.example.data.model.ReportUrgency
import com.example.data.repository.LanteraRepository
import com.example.util.ActivityCategory
import com.example.util.ActivityNotificationItem
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.UUID

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}

sealed interface ActionFeedback {
    data class Success(val message: String) : ActionFeedback
    data class Error(val message: String) : ActionFeedback
}

class LanteraViewModel(
    private val repository: LanteraRepository,
    private val currentUserId: String,
    private val isAdmin: Boolean = false
) : ViewModel() {

    val profileState: StateFlow<UiState<CitizenProfile?>> = repository
        .observeCitizenProfile(currentUserId)
        .map<CitizenProfile?, UiState<CitizenProfile?>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Gagal memuat profil warga", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Gagal memuat profil warga"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val letterRequestsState: StateFlow<UiState<List<LetterRequest>>> = repository
        .observeLetterRequests(currentUserId)
        .map<List<LetterRequest>, UiState<List<LetterRequest>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Gagal memuat pengajuan surat", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Gagal memuat daftar pengajuan surat"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val citizenReportsState: StateFlow<UiState<List<CitizenReport>>> = repository
        .observeCitizenReports(currentUserId)
        .map<List<CitizenReport>, UiState<List<CitizenReport>>> { UiState.Success(it) }
        .catch { error ->
            val firestoreError = generateSequence(error) { it.cause }
                .filterIsInstance<FirebaseFirestoreException>()
                .firstOrNull()
            if (firestoreError == null && error is CancellationException) throw error
            val rootError = firestoreError ?: error
            Log.w(TAG, "Gagal memuat pengaduan warga", rootError)
            emit(UiState.Error(rootError.localizedMessage ?: "Gagal memuat daftar pengaduan"))
        }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
            initialValue = UiState.Loading
        )

    val allLetterRequestsState: StateFlow<UiState<List<LetterRequest>>> = if (isAdmin) {
        repository
            .observeAllLetterRequests()
            .map<List<LetterRequest>, UiState<List<LetterRequest>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Gagal memuat seluruh pengajuan surat untuk petugas", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Gagal memuat antrean surat masuk"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )
    } else {
        MutableStateFlow<UiState<List<LetterRequest>>>(UiState.Success(emptyList())).asStateFlow()
    }

    val allCitizenReportsState: StateFlow<UiState<List<CitizenReport>>> = if (isAdmin) {
        repository
            .observeAllCitizenReports()
            .map<List<CitizenReport>, UiState<List<CitizenReport>>> { UiState.Success(it) }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val rootError = firestoreError ?: error
                Log.w(TAG, "Gagal memuat seluruh pengaduan warga untuk petugas", rootError)
                emit(UiState.Error(rootError.localizedMessage ?: "Gagal memuat antrean pengaduan warga"))
            }
            .stateIn(
                scope = viewModelScope,
                started = SharingStarted.WhileSubscribed(STOP_TIMEOUT_MILLIS),
                initialValue = UiState.Loading
            )
    } else {
        MutableStateFlow<UiState<List<CitizenReport>>>(UiState.Success(emptyList())).asStateFlow()
    }

    private val _isSubmitting = MutableStateFlow(false)
    val isSubmitting: StateFlow<Boolean> = _isSubmitting.asStateFlow()

    private val _feedback = MutableSharedFlow<ActionFeedback>(extraBufferCapacity = 4)
    val feedback: SharedFlow<ActionFeedback> = _feedback.asSharedFlow()

    private val _activityNotifications = MutableSharedFlow<ActivityNotificationItem>(extraBufferCapacity = 16)
    val activityNotifications: SharedFlow<ActivityNotificationItem> = _activityNotifications.asSharedFlow()

    private val _notificationHistory = MutableStateFlow<List<ActivityNotificationItem>>(emptyList())
    val notificationHistory: StateFlow<List<ActivityNotificationItem>> = _notificationHistory.asStateFlow()

    private val localActionTimestamps = mutableMapOf<String, Long>()

    init {
        observeCitizenLetterChanges()
        observeCitizenReportChanges()
        if (isAdmin) {
            observeAdminLetterChanges()
            observeAdminReportChanges()
        }
    }

    private fun suppressDiffBriefly(key: String) {
        localActionTimestamps[key] = System.currentTimeMillis()
    }

    private fun isDiffSuppressed(key: String): Boolean {
        val last = localActionTimestamps[key] ?: return false
        return (System.currentTimeMillis() - last) < LOCAL_SUPPRESS_WINDOW_MS
    }

    private fun observeCitizenLetterChanges() {
        viewModelScope.launch {
            var previous: Map<String, LetterRequest>? = null
            letterRequestsState.collect { state ->
                val list = (state as? UiState.Success)?.data ?: return@collect
                val currentMap = list.associateBy { it.id }
                val prevMap = previous
                if (prevMap == null) {
                    previous = currentMap
                    return@collect
                }
                for (item in list) {
                    val prev = prevMap[item.id] ?: continue
                    if (isDiffSuppressed(item.id) || isDiffSuppressed(item.trackingCode)) continue
                    val letterType = LetterType.fromRaw(item.letterType)
                    val letterStatus = LetterStatus.fromRaw(item.status)
                    if (prev.status != item.status) {
                        val noteText = item.notes?.trim().orEmpty()
                        val noteSuffix = if (noteText.isNotEmpty()) " — $noteText" else ""
                        emitActivityNotification(
                            title = "Status ${letterType.shortCode}: ${letterStatus.label}",
                            message = "Pengajuan ${item.trackingCode} kini berstatus ${letterStatus.label}$noteSuffix",
                            category = ActivityCategory.SURAT,
                            targetTabName = "RIWAYAT"
                        )
                    } else if (prev.letterNumber != item.letterNumber && !item.letterNumber.isNullOrBlank()) {
                        emitActivityNotification(
                            title = "Nomor Surat Diterbitkan",
                            message = "Surat ${item.trackingCode} telah bernomor ${item.letterNumber}.",
                            category = ActivityCategory.SURAT,
                            targetTabName = "RIWAYAT"
                        )
                    }
                }
                previous = currentMap
            }
        }
    }

    private fun observeCitizenReportChanges() {
        viewModelScope.launch {
            var previous: Map<String, CitizenReport>? = null
            citizenReportsState.collect { state ->
                val list = (state as? UiState.Success)?.data ?: return@collect
                val currentMap = list.associateBy { it.id }
                val prevMap = previous
                if (prevMap == null) {
                    previous = currentMap
                    return@collect
                }
                for (item in list) {
                    val prev = prevMap[item.id] ?: continue
                    if (isDiffSuppressed(item.id) || isDiffSuppressed(item.ticketCode)) continue
                    val reportStatus = ReportStatus.fromRaw(item.status)
                    val adminNoteText = item.adminNotes?.trim().orEmpty()
                    if (prev.status != item.status || (prev.adminNotes != item.adminNotes && adminNoteText.isNotEmpty())) {
                        val noteSuffix = if (adminNoteText.isNotEmpty()) " — $adminNoteText" else ""
                        emitActivityNotification(
                            title = "Pengaduan ${item.ticketCode}: ${reportStatus.label}",
                            message = "${item.title} diperbarui menjadi ${reportStatus.label}$noteSuffix",
                            category = ActivityCategory.PENGADUAN,
                            targetTabName = "RIWAYAT"
                        )
                    }
                }
                previous = currentMap
            }
        }
    }

    private fun observeAdminLetterChanges() {
        viewModelScope.launch {
            var previous: Map<String, LetterRequest>? = null
            allLetterRequestsState.collect { state ->
                val list = (state as? UiState.Success)?.data ?: return@collect
                val currentMap = list.associateBy { it.id }
                val prevMap = previous
                if (prevMap == null) {
                    previous = currentMap
                    return@collect
                }
                for (item in list) {
                    val prev = prevMap[item.id]
                    if (isDiffSuppressed(item.id) || isDiffSuppressed(item.trackingCode)) continue
                    val letterType = LetterType.fromRaw(item.letterType)
                    if (prev == null && item.status == LetterStatus.DIAJUKAN.name) {
                        emitActivityNotification(
                            title = "Permohonan Surat Baru Masuk",
                            message = "${item.applicantName} mengajukan ${letterType.shortCode} (${item.trackingCode}).",
                            category = ActivityCategory.PETUGAS,
                            openStaffDesk = true
                        )
                    } else if (prev != null && prev.status != item.status && item.status == LetterStatus.DIBATALKAN.name) {
                        emitActivityNotification(
                            title = "Permohonan Surat Dibatalkan Warga",
                            message = "${item.applicantName} membatalkan pengajuan ${item.trackingCode}.",
                            category = ActivityCategory.PETUGAS,
                            openStaffDesk = true
                        )
                    }
                }
                previous = currentMap
            }
        }
    }

    private fun observeAdminReportChanges() {
        viewModelScope.launch {
            var previous: Map<String, CitizenReport>? = null
            allCitizenReportsState.collect { state ->
                val list = (state as? UiState.Success)?.data ?: return@collect
                val currentMap = list.associateBy { it.id }
                val prevMap = previous
                if (prevMap == null) {
                    previous = currentMap
                    return@collect
                }
                for (item in list) {
                    val prev = prevMap[item.id]
                    if (isDiffSuppressed(item.id) || isDiffSuppressed(item.ticketCode)) continue
                    if (prev == null && item.status == ReportStatus.TERKIRIM.name) {
                        emitActivityNotification(
                            title = "Pengaduan Warga Baru",
                            message = "${item.title} (${item.ticketCode}) di ${item.location}.",
                            category = ActivityCategory.PETUGAS,
                            openStaffDesk = true
                        )
                    } else if (prev != null && prev.status != item.status && item.status == ReportStatus.DIBATALKAN.name) {
                        emitActivityNotification(
                            title = "Pengaduan Dibatalkan Warga",
                            message = "Tiket ${item.ticketCode} (${item.title}) dibatalkan oleh pelapor.",
                            category = ActivityCategory.PETUGAS,
                            openStaffDesk = true
                        )
                    }
                }
                previous = currentMap
            }
        }
    }

    fun pushExternalActivityNotification(
        title: String,
        message: String,
        category: ActivityCategory = ActivityCategory.UMUM,
        targetTabName: String? = null,
        openStaffDesk: Boolean = false,
        isError: Boolean = false
    ) {
        emitActivityNotification(
            title = title,
            message = message,
            category = category,
            targetTabName = targetTabName,
            openStaffDesk = openStaffDesk,
            isError = isError
        )
    }

    fun markNotificationRead(notificationId: String) {
        _notificationHistory.update { list ->
            list.map { item -> if (item.id == notificationId) item.copy(isRead = true) else item }
        }
    }

    fun markAllNotificationsRead() {
        _notificationHistory.update { list ->
            list.map { it.copy(isRead = true) }
        }
    }

    fun clearNotificationHistory() {
        _notificationHistory.value = emptyList()
    }

    private fun emitActivityNotification(
        title: String,
        message: String,
        category: ActivityCategory,
        targetTabName: String? = null,
        openStaffDesk: Boolean = false,
        isError: Boolean = false
    ) {
        val item = ActivityNotificationItem(
            id = UUID.randomUUID().toString(),
            title = title,
            message = message,
            category = category,
            targetTabName = targetTabName,
            openStaffDesk = openStaffDesk,
            timestampMillis = System.currentTimeMillis(),
            isRead = false,
            isError = isError
        )
        _notificationHistory.update { current ->
            (listOf(item) + current).take(MAX_NOTIFICATION_HISTORY)
        }
        _activityNotifications.tryEmit(item)
    }

    fun submitLetterRequest(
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
    ) {
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            val result = repository.submitLetterRequest(
                letterType = letterType,
                applicantName = applicantName,
                nik = nik,
                rtRw = rtRw,
                phone = phone,
                purpose = purpose,
                notes = notes,
                birthPlaceDate = birthPlaceDate,
                gender = gender,
                religion = religion,
                maritalStatus = maritalStatus,
                occupation = occupation,
                address = address,
                domicileAddress = domicileAddress,
                lingkungan = lingkungan,
                studentName = studentName,
                studentNik = studentNik,
                studentBirthPlaceDate = studentBirthPlaceDate,
                studentGender = studentGender,
                studentAddress = studentAddress,
                businessField = businessField,
                ktpPhotoBase64 = ktpPhotoBase64,
                pengantarPhotoBase64 = pengantarPhotoBase64,
                usahaPhotoBase64 = usahaPhotoBase64,
                optionalPhotoBase64 = optionalPhotoBase64
            )
            _isSubmitting.value = false
            result.fold(
                onSuccess = { code ->
                    suppressDiffBriefly(code)
                    emitActivityNotification(
                        title = "Pengajuan ${letterType.shortCode} Terkirim",
                        message = "Kode lacak $code atas nama ${applicantName.trim()} telah dikirim ke kelurahan.",
                        category = ActivityCategory.SURAT,
                        targetTabName = "RIWAYAT"
                    )
                    _feedback.tryEmit(ActionFeedback.Success("Pengajuan berhasil dikirim ($code)"))
                    onSuccess(code)
                },
                onFailure = { error ->
                    val errMsg = error.localizedMessage ?: "Gagal mengirim pengajuan surat"
                    emitActivityNotification(
                        title = "Pengajuan Surat Gagal",
                        message = errMsg,
                        category = ActivityCategory.SURAT,
                        isError = true
                    )
                    _feedback.tryEmit(ActionFeedback.Error(errMsg))
                }
            )
        }
    }

    fun updateLetterRequest(
        requestId: String,
        purpose: String?,
        notes: String?,
        phone: String,
        rtRw: String?,
        onSuccess: () -> Unit
    ) {
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            suppressDiffBriefly(requestId)
            val result = repository.updateLetterRequest(requestId, purpose, notes, phone, rtRw)
            _isSubmitting.value = false
            result.fold(
                onSuccess = {
                    emitActivityNotification(
                        title = "Pengajuan Surat Diperbarui",
                        message = "Perubahan data permohonan surat Anda berhasil disimpan.",
                        category = ActivityCategory.SURAT,
                        targetTabName = "RIWAYAT"
                    )
                    _feedback.tryEmit(ActionFeedback.Success("Pengajuan surat berhasil diperbarui"))
                    onSuccess()
                },
                onFailure = { error ->
                    val errMsg = error.localizedMessage ?: "Gagal memperbarui pengajuan"
                    emitActivityNotification(
                        title = "Gagal Memperbarui Surat",
                        message = errMsg,
                        category = ActivityCategory.SURAT,
                        isError = true
                    )
                    _feedback.tryEmit(ActionFeedback.Error(errMsg))
                }
            )
        }
    }

    fun cancelLetterRequest(requestId: String, reason: String?) {
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            suppressDiffBriefly(requestId)
            val result = repository.cancelLetterRequest(requestId, reason)
            _isSubmitting.value = false
            result.fold(
                onSuccess = {
                    emitActivityNotification(
                        title = "Pengajuan Surat Dibatalkan",
                        message = "Permohonan surat telah dibatalkan.",
                        category = ActivityCategory.SURAT,
                        targetTabName = "RIWAYAT"
                    )
                    _feedback.tryEmit(ActionFeedback.Success("Pengajuan surat dibatalkan"))
                },
                onFailure = { error ->
                    val errMsg = error.localizedMessage ?: "Gagal membatalkan pengajuan"
                    emitActivityNotification(
                        title = "Gagal Membatalkan Surat",
                        message = errMsg,
                        category = ActivityCategory.SURAT,
                        isError = true
                    )
                    _feedback.tryEmit(ActionFeedback.Error(errMsg))
                }
            )
        }
    }

    fun deleteLetterRequest(requestId: String) {
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            suppressDiffBriefly(requestId)
            val result = repository.deleteLetterRequest(requestId)
            _isSubmitting.value = false
            result.fold(
                onSuccess = {
                    emitActivityNotification(
                        title = "Riwayat Surat Dihapus",
                        message = "Data pengajuan surat telah dihapus dari riwayat.",
                        category = ActivityCategory.SURAT,
                        targetTabName = "RIWAYAT"
                    )
                    _feedback.tryEmit(ActionFeedback.Success("Riwayat pengajuan dihapus"))
                },
                onFailure = { error ->
                    val errMsg = error.localizedMessage ?: "Gagal menghapus pengajuan"
                    emitActivityNotification(
                        title = "Gagal Menghapus Riwayat",
                        message = errMsg,
                        category = ActivityCategory.SURAT,
                        isError = true
                    )
                    _feedback.tryEmit(ActionFeedback.Error(errMsg))
                }
            )
        }
    }

    fun submitCitizenReport(
        category: ReportCategory,
        title: String,
        location: String,
        description: String,
        urgency: ReportUrgency,
        onSuccess: (String) -> Unit
    ) {
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            val result = repository.submitCitizenReport(
                category = category,
                title = title,
                location = location,
                description = description,
                urgency = urgency
            )
            _isSubmitting.value = false
            result.fold(
                onSuccess = { code ->
                    suppressDiffBriefly(code)
                    emitActivityNotification(
                        title = "Pengaduan Warga Terkirim",
                        message = "Tiket $code (${category.label}) berhasil dikirim ke kelurahan.",
                        category = ActivityCategory.PENGADUAN,
                        targetTabName = "RIWAYAT"
                    )
                    _feedback.tryEmit(ActionFeedback.Success("Laporan warga terkirim ($code)"))
                    onSuccess(code)
                },
                onFailure = { error ->
                    val errMsg = error.localizedMessage ?: "Gagal mengirim laporan warga"
                    emitActivityNotification(
                        title = "Pengaduan Gagal Dikirim",
                        message = errMsg,
                        category = ActivityCategory.PENGADUAN,
                        isError = true
                    )
                    _feedback.tryEmit(ActionFeedback.Error(errMsg))
                }
            )
        }
    }

    fun cancelCitizenReport(reportId: String) {
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            suppressDiffBriefly(reportId)
            val result = repository.cancelCitizenReport(reportId)
            _isSubmitting.value = false
            result.fold(
                onSuccess = {
                    emitActivityNotification(
                        title = "Pengaduan Dibatalkan",
                        message = "Laporan pengaduan warga berhasil dibatalkan.",
                        category = ActivityCategory.PENGADUAN,
                        targetTabName = "RIWAYAT"
                    )
                    _feedback.tryEmit(ActionFeedback.Success("Laporan warga dibatalkan"))
                },
                onFailure = { error ->
                    val errMsg = error.localizedMessage ?: "Gagal membatalkan laporan"
                    emitActivityNotification(
                        title = "Gagal Membatalkan Laporan",
                        message = errMsg,
                        category = ActivityCategory.PENGADUAN,
                        isError = true
                    )
                    _feedback.tryEmit(ActionFeedback.Error(errMsg))
                }
            )
        }
    }

    fun deleteCitizenReport(reportId: String) {
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            suppressDiffBriefly(reportId)
            val result = repository.deleteCitizenReport(reportId)
            _isSubmitting.value = false
            result.fold(
                onSuccess = {
                    emitActivityNotification(
                        title = "Riwayat Pengaduan Dihapus",
                        message = "Data laporan pengaduan warga telah dihapus.",
                        category = ActivityCategory.PENGADUAN,
                        targetTabName = "RIWAYAT"
                    )
                    _feedback.tryEmit(ActionFeedback.Success("Riwayat laporan dihapus"))
                },
                onFailure = { error ->
                    val errMsg = error.localizedMessage ?: "Gagal menghapus laporan"
                    emitActivityNotification(
                        title = "Gagal Menghapus Laporan",
                        message = errMsg,
                        category = ActivityCategory.PENGADUAN,
                        isError = true
                    )
                    _feedback.tryEmit(ActionFeedback.Error(errMsg))
                }
            )
        }
    }

    fun saveCitizenProfile(
        fullName: String,
        nik: String,
        rtRw: String,
        address: String,
        phone: String,
        hasExistingProfile: Boolean,
        onSuccess: () -> Unit = {}
    ) {
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            val result = repository.saveCitizenProfile(
                fullName = fullName,
                nik = nik,
                rtRw = rtRw,
                address = address,
                phone = phone,
                hasExistingProfile = hasExistingProfile
            )
            _isSubmitting.value = false
            result.fold(
                onSuccess = {
                    emitActivityNotification(
                        title = "Biodata Warga Tersimpan",
                        message = "Profil atas nama ${fullName.trim()} siap dipakai isi otomatis surat.",
                        category = ActivityCategory.PROFIL,
                        targetTabName = "PROFIL"
                    )
                    _feedback.tryEmit(ActionFeedback.Success("Profil warga berhasil disimpan"))
                    onSuccess()
                },
                onFailure = { error ->
                    val errMsg = error.localizedMessage ?: "Gagal menyimpan profil warga"
                    emitActivityNotification(
                        title = "Gagal Menyimpan Profil",
                        message = errMsg,
                        category = ActivityCategory.PROFIL,
                        isError = true
                    )
                    _feedback.tryEmit(ActionFeedback.Error(errMsg))
                }
            )
        }
    }

    fun processLetterRequest(
        requestId: String,
        newStatus: LetterStatus,
        notes: String?,
        onSuccess: () -> Unit = {}
    ) {
        if (!isAdmin || _isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            suppressDiffBriefly(requestId)
            val result = repository.processLetterRequest(
                requestId = requestId,
                newStatus = newStatus,
                notes = notes
            )
            _isSubmitting.value = false
            result.fold(
                onSuccess = {
                    emitActivityNotification(
                        title = "Status Surat: ${newStatus.label}",
                        message = "Status permohonan surat diperbarui menjadi ${newStatus.label}.",
                        category = ActivityCategory.PETUGAS,
                        openStaffDesk = true
                    )
                    _feedback.tryEmit(
                        ActionFeedback.Success("Status surat diperbarui menjadi ${newStatus.label}")
                    )
                    onSuccess()
                },
                onFailure = { error ->
                    val errMsg = error.localizedMessage ?: "Gagal memproses pengajuan surat"
                    emitActivityNotification(
                        title = "Gagal Memproses Surat",
                        message = errMsg,
                        category = ActivityCategory.PETUGAS,
                        openStaffDesk = true,
                        isError = true
                    )
                    _feedback.tryEmit(ActionFeedback.Error(errMsg))
                }
            )
        }
    }

    fun processCitizenReport(
        reportId: String,
        newStatus: ReportStatus,
        adminNotes: String?,
        onSuccess: () -> Unit = {}
    ) {
        if (!isAdmin || _isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            suppressDiffBriefly(reportId)
            val result = repository.processCitizenReport(
                reportId = reportId,
                newStatus = newStatus,
                adminNotes = adminNotes
            )
            _isSubmitting.value = false
            result.fold(
                onSuccess = {
                    emitActivityNotification(
                        title = "Status Pengaduan: ${newStatus.label}",
                        message = "Tindak lanjut laporan warga diperbarui menjadi ${newStatus.label}.",
                        category = ActivityCategory.PETUGAS,
                        openStaffDesk = true
                    )
                    _feedback.tryEmit(
                        ActionFeedback.Success("Status laporan diperbarui menjadi ${newStatus.label}")
                    )
                    onSuccess()
                },
                onFailure = { error ->
                    val errMsg = error.localizedMessage ?: "Gagal menindaklanjuti laporan"
                    emitActivityNotification(
                        title = "Gagal Memproses Pengaduan",
                        message = errMsg,
                        category = ActivityCategory.PETUGAS,
                        openStaffDesk = true,
                        isError = true
                    )
                    _feedback.tryEmit(ActionFeedback.Error(errMsg))
                }
            )
        }
    }

    fun saveLetterSigningMetadata(
        requestId: String,
        letterNumber: String?,
        signer: OfficialSigner
    ) {
        if (!isAdmin) return
        viewModelScope.launch {
            suppressDiffBriefly(requestId)
            repository.saveLetterSigningMetadata(requestId, letterNumber, signer)
                .onSuccess {
                    emitActivityNotification(
                        title = "Nomor & Penandatangan Disimpan",
                        message = "Metadata surat resmi (${signer.displayTitle}) telah diperbarui.",
                        category = ActivityCategory.PETUGAS,
                        openStaffDesk = true
                    )
                }
                .onFailure { error ->
                    Log.w(TAG, "Gagal menyimpan metadata penandatangan surat", error)
                }
        }
    }

    fun updateLetterDatabaseRecord(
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
        onSuccess: () -> Unit = {}
    ) {
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            suppressDiffBriefly(requestId)
            val result = repository.updateLetterDatabaseRecord(
                requestId = requestId,
                letterType = letterType,
                applicantName = applicantName,
                nik = nik,
                rtRw = rtRw,
                phone = phone,
                purpose = purpose,
                notes = notes,
                birthPlaceDate = birthPlaceDate,
                gender = gender,
                religion = religion,
                maritalStatus = maritalStatus,
                occupation = occupation,
                address = address,
                domicileAddress = domicileAddress,
                lingkungan = lingkungan,
                studentName = studentName,
                studentNik = studentNik,
                studentBirthPlaceDate = studentBirthPlaceDate,
                studentGender = studentGender,
                studentAddress = studentAddress,
                businessField = businessField,
                isAdminEdit = isAdmin,
                letterNumber = letterNumber,
                signer = signer,
                status = status
            )
            _isSubmitting.value = false
            result.fold(
                onSuccess = {
                    emitActivityNotification(
                        title = "Database Surat Diperbarui",
                        message = "Data ${letterType.shortCode} atas nama ${applicantName.trim()} berhasil disimpan.",
                        category = ActivityCategory.SURAT,
                        targetTabName = "PROFIL"
                    )
                    _feedback.tryEmit(ActionFeedback.Success("Database surat berhasil diperbarui"))
                    onSuccess()
                },
                onFailure = { error ->
                    val errMsg = error.localizedMessage ?: "Gagal memperbarui data surat"
                    emitActivityNotification(
                        title = "Gagal Mengedit Database Surat",
                        message = errMsg,
                        category = ActivityCategory.SURAT,
                        isError = true
                    )
                    _feedback.tryEmit(ActionFeedback.Error(errMsg))
                }
            )
        }
    }

    fun updateCitizenReportDatabaseRecord(
        reportId: String,
        category: ReportCategory,
        title: String,
        location: String,
        description: String,
        urgency: ReportUrgency,
        status: ReportStatus?,
        adminNotes: String?,
        onSuccess: () -> Unit = {}
    ) {
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            suppressDiffBriefly(reportId)
            val result = repository.updateCitizenReportDatabaseRecord(
                reportId = reportId,
                category = category,
                title = title,
                location = location,
                description = description,
                urgency = urgency,
                isAdminEdit = isAdmin,
                status = status,
                adminNotes = adminNotes
            )
            _isSubmitting.value = false
            result.fold(
                onSuccess = {
                    emitActivityNotification(
                        title = "Database Pengaduan Diperbarui",
                        message = "Perubahan data laporan \"${title.trim()}\" berhasil disimpan.",
                        category = ActivityCategory.PENGADUAN,
                        targetTabName = "PROFIL"
                    )
                    _feedback.tryEmit(ActionFeedback.Success("Database pengaduan berhasil diperbarui"))
                    onSuccess()
                },
                onFailure = { error ->
                    val errMsg = error.localizedMessage ?: "Gagal memperbarui data pengaduan"
                    emitActivityNotification(
                        title = "Gagal Mengedit Pengaduan",
                        message = errMsg,
                        category = ActivityCategory.PENGADUAN,
                        isError = true
                    )
                    _feedback.tryEmit(ActionFeedback.Error(errMsg))
                }
            )
        }
    }

    private companion object {
        const val TAG = "LanteraVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
        const val LOCAL_SUPPRESS_WINDOW_MS = 4500L
        const val MAX_NOTIFICATION_HISTORY = 40
    }
}
