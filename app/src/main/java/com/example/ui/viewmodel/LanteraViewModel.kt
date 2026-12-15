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
import kotlinx.coroutines.launch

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
                businessField = businessField,
                ktpPhotoBase64 = ktpPhotoBase64,
                pengantarPhotoBase64 = pengantarPhotoBase64,
                usahaPhotoBase64 = usahaPhotoBase64,
                optionalPhotoBase64 = optionalPhotoBase64
            )
            _isSubmitting.value = false
            result.fold(
                onSuccess = { code ->
                    _feedback.tryEmit(ActionFeedback.Success("Pengajuan berhasil dikirim ($code)"))
                    onSuccess(code)
                },
                onFailure = { error ->
                    _feedback.tryEmit(
                        ActionFeedback.Error(error.localizedMessage ?: "Gagal mengirim pengajuan surat")
                    )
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
            val result = repository.updateLetterRequest(requestId, purpose, notes, phone, rtRw)
            _isSubmitting.value = false
            result.fold(
                onSuccess = {
                    _feedback.tryEmit(ActionFeedback.Success("Pengajuan surat berhasil diperbarui"))
                    onSuccess()
                },
                onFailure = { error ->
                    _feedback.tryEmit(
                        ActionFeedback.Error(error.localizedMessage ?: "Gagal memperbarui pengajuan")
                    )
                }
            )
        }
    }

    fun cancelLetterRequest(requestId: String, reason: String?) {
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            val result = repository.cancelLetterRequest(requestId, reason)
            _isSubmitting.value = false
            result.fold(
                onSuccess = {
                    _feedback.tryEmit(ActionFeedback.Success("Pengajuan surat dibatalkan"))
                },
                onFailure = { error ->
                    _feedback.tryEmit(
                        ActionFeedback.Error(error.localizedMessage ?: "Gagal membatalkan pengajuan")
                    )
                }
            )
        }
    }

    fun deleteLetterRequest(requestId: String) {
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            val result = repository.deleteLetterRequest(requestId)
            _isSubmitting.value = false
            result.fold(
                onSuccess = {
                    _feedback.tryEmit(ActionFeedback.Success("Riwayat pengajuan dihapus"))
                },
                onFailure = { error ->
                    _feedback.tryEmit(
                        ActionFeedback.Error(error.localizedMessage ?: "Gagal menghapus pengajuan")
                    )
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
                    _feedback.tryEmit(ActionFeedback.Success("Laporan warga terkirim ($code)"))
                    onSuccess(code)
                },
                onFailure = { error ->
                    _feedback.tryEmit(
                        ActionFeedback.Error(error.localizedMessage ?: "Gagal mengirim laporan warga")
                    )
                }
            )
        }
    }

    fun cancelCitizenReport(reportId: String) {
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            val result = repository.cancelCitizenReport(reportId)
            _isSubmitting.value = false
            result.fold(
                onSuccess = {
                    _feedback.tryEmit(ActionFeedback.Success("Laporan warga dibatalkan"))
                },
                onFailure = { error ->
                    _feedback.tryEmit(
                        ActionFeedback.Error(error.localizedMessage ?: "Gagal membatalkan laporan")
                    )
                }
            )
        }
    }

    fun deleteCitizenReport(reportId: String) {
        if (_isSubmitting.value) return
        viewModelScope.launch {
            _isSubmitting.value = true
            val result = repository.deleteCitizenReport(reportId)
            _isSubmitting.value = false
            result.fold(
                onSuccess = {
                    _feedback.tryEmit(ActionFeedback.Success("Riwayat laporan dihapus"))
                },
                onFailure = { error ->
                    _feedback.tryEmit(
                        ActionFeedback.Error(error.localizedMessage ?: "Gagal menghapus laporan")
                    )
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
                    _feedback.tryEmit(ActionFeedback.Success("Profil warga berhasil disimpan"))
                    onSuccess()
                },
                onFailure = { error ->
                    _feedback.tryEmit(
                        ActionFeedback.Error(error.localizedMessage ?: "Gagal menyimpan profil warga")
                    )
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
            val result = repository.processLetterRequest(
                requestId = requestId,
                newStatus = newStatus,
                notes = notes
            )
            _isSubmitting.value = false
            result.fold(
                onSuccess = {
                    _feedback.tryEmit(
                        ActionFeedback.Success("Status surat diperbarui menjadi ${newStatus.label}")
                    )
                    onSuccess()
                },
                onFailure = { error ->
                    _feedback.tryEmit(
                        ActionFeedback.Error(error.localizedMessage ?: "Gagal memproses pengajuan surat")
                    )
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
            val result = repository.processCitizenReport(
                reportId = reportId,
                newStatus = newStatus,
                adminNotes = adminNotes
            )
            _isSubmitting.value = false
            result.fold(
                onSuccess = {
                    _feedback.tryEmit(
                        ActionFeedback.Success("Status laporan diperbarui menjadi ${newStatus.label}")
                    )
                    onSuccess()
                },
                onFailure = { error ->
                    _feedback.tryEmit(
                        ActionFeedback.Error(error.localizedMessage ?: "Gagal menindaklanjuti laporan")
                    )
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
            repository.saveLetterSigningMetadata(requestId, letterNumber, signer)
                .onFailure { error ->
                    Log.w(TAG, "Gagal menyimpan metadata penandatangan surat", error)
                }
        }
    }

    private companion object {
        const val TAG = "LanteraVM"
        const val STOP_TIMEOUT_MILLIS = 5000L
    }
}
