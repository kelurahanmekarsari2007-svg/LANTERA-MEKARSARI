package com.example.data.repository

import android.content.Context
import com.example.R
import com.example.data.model.CitizenProfile
import com.example.data.model.CitizenReport
import com.example.data.model.LetterRequest
import com.example.data.model.LetterStatus
import com.example.data.model.LetterType
import com.example.data.model.OfficialSigner
import com.example.data.model.ReportCategory
import com.example.data.model.ReportStatus
import com.example.data.model.ReportUrgency
import com.google.firebase.Firebase
import com.google.firebase.Timestamp
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.util.Calendar
import kotlin.random.Random

class LanteraRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireUserId(): String {
        val uid = auth.currentUser?.uid
        check(!uid.isNullOrBlank()) {
            "Pengguna harus masuk dengan akun Google sebelum mengakses layanan LANTERA."
        }
        return uid
    }

    fun observeCitizenProfile(userId: String): Flow<CitizenProfile?> = flow {
        if (userId.isBlank()) {
            emit(null)
            return@flow
        }
        val uid = requireUserId()
        check(uid == userId) { "Akses profil lintas pengguna tidak diizinkan." }
        val docRef = db.collection("citizen_profiles").document(uid)
        emitAll(
            docRef.snapshots()
                .map { snapshot ->
                    if (snapshot.exists()) {
                        snapshot.toObject(
                            CitizenProfile::class.java,
                            DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                        )
                    } else {
                        null
                    }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.GET, docRef.path)
                    }
                    throw error
                }
        )
    }

    suspend fun saveCitizenProfile(
        fullName: String,
        nik: String,
        rtRw: String,
        address: String,
        phone: String,
        hasExistingProfile: Boolean
    ): Result<Unit> {
        val cleanName = fullName.trim()
        val cleanNik = nik.trim()
        val cleanRtRw = rtRw.trim()
        val cleanAddress = address.trim()
        val cleanPhone = phone.trim()

        if (cleanName.length !in 2..100) {
            return Result.failure(IllegalArgumentException("Nama lengkap harus 2–100 karakter."))
        }
        if (cleanNik.isNotEmpty() && !cleanNik.matches(Regex("^[0-9]{16}$"))) {
            return Result.failure(IllegalArgumentException("NIK harus tepat 16 digit angka jika diisi."))
        }
        if (cleanRtRw.length > 30) {
            return Result.failure(IllegalArgumentException("RT/RW maksimal 30 karakter."))
        }
        if (cleanAddress.length > 200) {
            return Result.failure(IllegalArgumentException("Alamat maksimal 200 karakter."))
        }
        if (cleanPhone.length > 25) {
            return Result.failure(IllegalArgumentException("Nomor telepon maksimal 25 karakter."))
        }

        var path = "citizen_profiles/${auth.currentUser?.uid ?: "unauthenticated"}"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("citizen_profiles").document(uid)
            path = docRef.path

            val existingSnapshot = if (hasExistingProfile) null else docRef.get().await()
            val existsInDb = hasExistingProfile || (existingSnapshot?.exists() == true)

            if (existsInDb) {
                docRef.update(
                    mapOf(
                        "fullName" to cleanName,
                        "nik" to cleanNik,
                        "rtRw" to cleanRtRw,
                        "address" to cleanAddress,
                        "phone" to cleanPhone,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                docRef.set(
                    mapOf(
                        "userId" to uid,
                        "fullName" to cleanName,
                        "nik" to cleanNik,
                        "rtRw" to cleanRtRw,
                        "address" to cleanAddress,
                        "phone" to cleanPhone,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(
                e,
                if (hasExistingProfile) OperationType.UPDATE else OperationType.CREATE,
                path
            )
            Result.failure(e)
        }
    }

    fun observeLetterRequests(userId: String): Flow<List<LetterRequest>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val uid = requireUserId()
        check(uid == userId) { "Akses pengajuan surat lintas pengguna tidak diizinkan." }
        val collectionPath = "letter_requests"
        emitAll(
            db.collection(collectionPath)
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        LetterRequest::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, collectionPath)
                    }
                    throw error
                }
        )
    }

    suspend fun submitLetterRequest(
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
        optionalPhotoBase64: String?
    ): Result<String> {
        val cleanName = applicantName.trim()
        val cleanNik = nik.trim()
        val cleanRtRw = rtRw?.trim()?.takeIf { it.isNotEmpty() }
        val cleanPhone = phone.trim()
        val cleanPurpose = purpose.trim()
        val cleanNotes = notes?.trim()?.takeIf { it.isNotEmpty() }
        val cleanBirthPlaceDate = birthPlaceDate?.trim()?.takeIf { it.isNotEmpty() }
        val cleanGender = gender?.trim()?.takeIf { it.isNotEmpty() }
        val cleanReligion = religion?.trim()?.takeIf { it.isNotEmpty() }
        val cleanMaritalStatus = maritalStatus?.trim()?.takeIf { it.isNotEmpty() }
        val cleanOccupation = occupation?.trim()?.takeIf { it.isNotEmpty() }
        val cleanAddress = address?.trim()?.takeIf { it.isNotEmpty() }
        val cleanDomicileAddress = domicileAddress?.trim()?.takeIf { it.isNotEmpty() }
        val cleanLingkungan = lingkungan?.trim()?.takeIf { it.isNotEmpty() }
        val cleanStudentName = studentName?.trim()?.takeIf { it.isNotEmpty() }
        val cleanStudentNik = studentNik?.trim()?.takeIf { it.isNotEmpty() }
        val cleanStudentBirthPlaceDate = studentBirthPlaceDate?.trim()?.takeIf { it.isNotEmpty() }
        val cleanStudentGender = studentGender?.trim()?.takeIf { it.isNotEmpty() }
        val cleanStudentAddress = studentAddress?.trim()?.takeIf { it.isNotEmpty() }
        val cleanBusinessField = businessField?.trim()?.takeIf { it.isNotEmpty() }
        val cleanKtp = ktpPhotoBase64.trim()
        val cleanPengantar = pengantarPhotoBase64.trim()
        val cleanUsaha = usahaPhotoBase64?.trim()?.takeIf { it.isNotEmpty() }
        val cleanOptional = optionalPhotoBase64?.trim()?.takeIf { it.isNotEmpty() }

        if (cleanName.length !in 2..100) {
            return Result.failure(IllegalArgumentException("Nama pemohon harus 2–100 karakter."))
        }
        if (!cleanNik.matches(Regex("^[0-9]{16}$"))) {
            return Result.failure(IllegalArgumentException("NIK harus tepat 16 digit angka."))
        }
        if (cleanRtRw != null && cleanRtRw.length > 30) {
            return Result.failure(IllegalArgumentException("RT / RW maksimal 30 karakter."))
        }
        if (cleanPhone.length !in 6..25) {
            return Result.failure(IllegalArgumentException("Nomor WhatsApp/HP harus 6–25 karakter."))
        }
        if (cleanPurpose.length !in 2..500) {
            return Result.failure(IllegalArgumentException("Keperluan / tujuan surat minimal 2 karakter."))
        }
        if (cleanNotes != null && cleanNotes.length > 300) {
            return Result.failure(IllegalArgumentException("Catatan tambahan maksimal 300 karakter."))
        }
        if (letterType.requiresExtendedIdentity) {
            if (cleanBirthPlaceDate == null || cleanBirthPlaceDate.length !in 3..80) {
                return Result.failure(IllegalArgumentException("Tempat/Tgl. Lahir wajib diisi (3–80 karakter)."))
            }
            if (cleanGender == null || cleanGender.length !in 3..25) {
                return Result.failure(IllegalArgumentException("Jenis Kelamin wajib dipilih."))
            }
            if (cleanReligion == null || cleanReligion.length !in 3..30) {
                return Result.failure(IllegalArgumentException("Agama wajib dipilih."))
            }
            if (cleanMaritalStatus == null || cleanMaritalStatus.length !in 3..30) {
                return Result.failure(IllegalArgumentException("Status Perkawinan wajib dipilih."))
            }
            if (cleanOccupation == null || cleanOccupation.length !in 2..80) {
                return Result.failure(IllegalArgumentException("Pekerjaan wajib diisi (2–80 karakter)."))
            }
            if (cleanAddress == null || cleanAddress.length !in 5..200) {
                return Result.failure(IllegalArgumentException("Alamat lengkap wajib diisi (5–200 karakter)."))
            }
        }
        if (letterType == LetterType.SKU) {
            if (cleanBusinessField == null || cleanBusinessField.length !in 2..150) {
                return Result.failure(IllegalArgumentException("Bidang usaha wajib diisi (2–150 karakter)."))
            }
        }
        if (letterType == LetterType.DOMISILI) {
            if (cleanDomicileAddress == null || cleanDomicileAddress.length !in 5..200) {
                return Result.failure(IllegalArgumentException("Alamat domisili wajib diisi (5–200 karakter)."))
            }
            if (cleanLingkungan == null || cleanLingkungan.length !in 2..80) {
                return Result.failure(IllegalArgumentException("Lingkungan domisili wajib diisi (2–80 karakter)."))
            }
            if (cleanRtRw == null || cleanRtRw.length !in 2..30) {
                return Result.failure(IllegalArgumentException("RT / RW domisili wajib diisi."))
            }
        }
        if (letterType == LetterType.SKTM) {
            if (cleanStudentName == null || cleanStudentName.length !in 2..100) {
                return Result.failure(IllegalArgumentException("Nama siswa/anak wajib diisi (2–100 karakter)."))
            }
            if (cleanStudentNik == null || !cleanStudentNik.matches(Regex("^[0-9]{16}$"))) {
                return Result.failure(IllegalArgumentException("NIK siswa/anak harus tepat 16 digit angka."))
            }
            if (cleanStudentBirthPlaceDate == null || cleanStudentBirthPlaceDate.length !in 3..80) {
                return Result.failure(IllegalArgumentException("Tempat/Tgl. Lahir siswa/anak wajib diisi (3–80 karakter)."))
            }
            if (cleanStudentGender == null || cleanStudentGender.length !in 3..25) {
                return Result.failure(IllegalArgumentException("Jenis kelamin siswa/anak wajib dipilih."))
            }
            if (cleanStudentAddress == null || cleanStudentAddress.length !in 5..200) {
                return Result.failure(IllegalArgumentException("Alamat siswa/anak wajib diisi (5–200 karakter)."))
            }
        }
        if (cleanKtp.length !in 100..220_000) {
            return Result.failure(IllegalArgumentException("Foto KTP wajib diunggah dan ukuran harus valid."))
        }
        if (cleanPengantar.length !in 100..220_000) {
            return Result.failure(IllegalArgumentException("Foto Pengantar RT/RW wajib diunggah dan ukuran harus valid."))
        }
        if (letterType == LetterType.SKU && (cleanUsaha == null || cleanUsaha.length !in 100..220_000)) {
            return Result.failure(IllegalArgumentException("Foto usaha wajib diunggah untuk pengajuan SKU."))
        }
        if (cleanUsaha != null && cleanUsaha.length > 220_000) {
            return Result.failure(IllegalArgumentException("Ukuran foto usaha terlalu besar."))
        }
        if (cleanOptional != null && cleanOptional.length > 220_000) {
            return Result.failure(IllegalArgumentException("Ukuran dokumen pendukung terlalu besar."))
        }

        var path = "letter_requests"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("letter_requests").document()
            path = docRef.path
            val year = Calendar.getInstance().get(Calendar.YEAR)
            val trackingCode = "LTR-$year-${Random.nextInt(1000, 9999)}"

            val payload = mutableMapOf<String, Any>(
                "userId" to uid,
                "trackingCode" to trackingCode,
                "letterType" to letterType.name,
                "applicantName" to cleanName,
                "nik" to cleanNik,
                "phone" to cleanPhone,
                "purpose" to cleanPurpose,
                "ktpPhotoBase64" to cleanKtp,
                "pengantarPhotoBase64" to cleanPengantar,
                "status" to LetterStatus.DIAJUKAN.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (cleanRtRw != null) {
                payload["rtRw"] = cleanRtRw
            }
            if (cleanNotes != null) {
                payload["notes"] = cleanNotes
            }
            if (letterType.requiresExtendedIdentity) {
                cleanBirthPlaceDate?.let { payload["birthPlaceDate"] = it }
                cleanGender?.let { payload["gender"] = it }
                cleanReligion?.let { payload["religion"] = it }
                cleanMaritalStatus?.let { payload["maritalStatus"] = it }
                cleanOccupation?.let { payload["occupation"] = it }
                cleanAddress?.let { payload["address"] = it }
            }
            if (letterType == LetterType.SKU) {
                cleanBusinessField?.let { payload["businessField"] = it }
            }
            if (letterType == LetterType.DOMISILI) {
                cleanDomicileAddress?.let { payload["domicileAddress"] = it }
                cleanLingkungan?.let { payload["lingkungan"] = it }
            }
            if (letterType == LetterType.SKTM) {
                cleanStudentName?.let { payload["studentName"] = it }
                cleanStudentNik?.let { payload["studentNik"] = it }
                cleanStudentBirthPlaceDate?.let { payload["studentBirthPlaceDate"] = it }
                cleanStudentGender?.let { payload["studentGender"] = it }
                cleanStudentAddress?.let { payload["studentAddress"] = it }
            }
            if (letterType == LetterType.SKU && cleanUsaha != null) {
                payload["usahaPhotoBase64"] = cleanUsaha
            }
            if (cleanOptional != null) {
                payload["optionalPhotoBase64"] = cleanOptional
            }

            docRef.set(payload).await()
            Result.success(trackingCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateLetterRequest(
        requestId: String,
        purpose: String?,
        notes: String?,
        phone: String,
        rtRw: String?
    ): Result<Unit> {
        val cleanPurpose = purpose?.trim()?.take(500)
        val cleanPhone = phone.trim()
        val cleanRtRw = rtRw?.trim()?.take(30)
        val cleanNotes = notes?.trim()?.take(300)

        if (requestId.isBlank()) {
            return Result.failure(IllegalArgumentException("ID pengajuan tidak valid."))
        }
        if (cleanPhone.length !in 6..25) {
            return Result.failure(IllegalArgumentException("Nomor WhatsApp/HP harus 6–25 karakter."))
        }
        if (cleanPurpose != null && cleanPurpose.length !in 2..500) {
            return Result.failure(IllegalArgumentException("Keperluan / tujuan surat minimal 2 karakter."))
        }

        var path = "letter_requests/$requestId"
        return try {
            requireUserId()
            val docRef = db.collection("letter_requests").document(requestId)
            path = docRef.path
            val updates = mutableMapOf<String, Any>(
                "phone" to cleanPhone,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (cleanPurpose != null) {
                updates["purpose"] = cleanPurpose
            }
            if (cleanNotes != null) {
                updates["notes"] = cleanNotes
            }
            if (cleanRtRw != null) {
                updates["rtRw"] = cleanRtRw
            }
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun cancelLetterRequest(requestId: String, reason: String? = null): Result<Unit> {
        if (requestId.isBlank()) {
            return Result.failure(IllegalArgumentException("ID pengajuan tidak valid."))
        }
        var path = "letter_requests/$requestId"
        return try {
            requireUserId()
            val docRef = db.collection("letter_requests").document(requestId)
            path = docRef.path
            val updates = mutableMapOf<String, Any>(
                "status" to LetterStatus.DIBATALKAN.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            val cleanReason = reason?.trim()?.take(300)
            if (!cleanReason.isNullOrEmpty()) {
                updates["notes"] = cleanReason
            }
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteLetterRequest(requestId: String): Result<Unit> {
        if (requestId.isBlank()) {
            return Result.failure(IllegalArgumentException("ID pengajuan tidak valid."))
        }
        var path = "letter_requests/$requestId"
        return try {
            requireUserId()
            val docRef = db.collection("letter_requests").document(requestId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeCitizenReports(userId: String): Flow<List<CitizenReport>> = flow {
        if (userId.isBlank()) {
            emit(emptyList())
            return@flow
        }
        val uid = requireUserId()
        check(uid == userId) { "Akses pengaduan lintas pengguna tidak diizinkan." }
        val collectionPath = "citizen_reports"
        emitAll(
            db.collection(collectionPath)
                .whereEqualTo("userId", uid)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CitizenReport::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, collectionPath)
                    }
                    throw error
                }
        )
    }

    suspend fun submitCitizenReport(
        category: ReportCategory,
        title: String,
        location: String,
        description: String,
        urgency: ReportUrgency
    ): Result<String> {
        val cleanTitle = title.trim()
        val cleanLocation = location.trim()
        val cleanDescription = description.trim()

        if (cleanTitle.length !in 4..120) {
            return Result.failure(IllegalArgumentException("Judul laporan harus 4–120 karakter."))
        }
        if (cleanLocation.length !in 3..150) {
            return Result.failure(IllegalArgumentException("Lokasi kejadian minimal 3 karakter."))
        }
        if (cleanDescription.length !in 10..800) {
            return Result.failure(IllegalArgumentException("Deskripsi laporan minimal 10 karakter."))
        }

        var path = "citizen_reports"
        return try {
            val uid = requireUserId()
            val docRef = db.collection("citizen_reports").document()
            path = docRef.path
            val year = Calendar.getInstance().get(Calendar.YEAR)
            val ticketCode = "ADU-$year-${Random.nextInt(1000, 9999)}"

            val payload = mapOf(
                "userId" to uid,
                "ticketCode" to ticketCode,
                "category" to category.name,
                "title" to cleanTitle,
                "location" to cleanLocation,
                "description" to cleanDescription,
                "urgency" to urgency.name,
                "status" to ReportStatus.TERKIRIM.name,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )

            docRef.set(payload).await()
            Result.success(ticketCode)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, path)
            Result.failure(e)
        }
    }

    suspend fun cancelCitizenReport(reportId: String): Result<Unit> {
        if (reportId.isBlank()) {
            return Result.failure(IllegalArgumentException("ID laporan tidak valid."))
        }
        var path = "citizen_reports/$reportId"
        return try {
            requireUserId()
            val docRef = db.collection("citizen_reports").document(reportId)
            path = docRef.path
            docRef.update(
                mapOf(
                    "status" to ReportStatus.DIBATALKAN.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deleteCitizenReport(reportId: String): Result<Unit> {
        if (reportId.isBlank()) {
            return Result.failure(IllegalArgumentException("ID laporan tidak valid."))
        }
        var path = "citizen_reports/$reportId"
        return try {
            requireUserId()
            val docRef = db.collection("citizen_reports").document(reportId)
            path = docRef.path
            docRef.delete().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeAllLetterRequests(): Flow<List<LetterRequest>> = flow {
        val uid = requireUserId()
        val collectionPath = "letter_requests"
        emitAll(
            db.collection(collectionPath)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        LetterRequest::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, collectionPath)
                    }
                    throw error
                }
        )
    }

    fun observeAllCitizenReports(): Flow<List<CitizenReport>> = flow {
        val uid = requireUserId()
        val collectionPath = "citizen_reports"
        emitAll(
            db.collection(collectionPath)
                .snapshots()
                .map { snapshot ->
                    snapshot.toObjects(
                        CitizenReport::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    ).sortedByDescending { it.createdAt ?: Timestamp(0, 0) }
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val exceptionToLog = firestoreError ?: (error as? Exception)
                    if (exceptionToLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(exceptionToLog, OperationType.LIST, collectionPath)
                    }
                    throw error
                }
        )
    }

    suspend fun processLetterRequest(
        requestId: String,
        newStatus: LetterStatus,
        notes: String?
    ): Result<Unit> {
        if (requestId.isBlank()) {
            return Result.failure(IllegalArgumentException("ID pengajuan tidak valid."))
        }
        val cleanNotes = notes?.trim()?.take(300)
        var path = "letter_requests/$requestId"
        return try {
            requireUserId()
            val docRef = db.collection("letter_requests").document(requestId)
            path = docRef.path
            val updates = mutableMapOf<String, Any>(
                "status" to newStatus.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (cleanNotes != null) {
                updates["notes"] = cleanNotes
            }
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun saveLetterSigningMetadata(
        requestId: String,
        letterNumber: String?,
        signer: OfficialSigner
    ): Result<Unit> {
        if (requestId.isBlank()) {
            return Result.failure(IllegalArgumentException("ID pengajuan tidak valid."))
        }
        val cleanNumber = letterNumber?.trim()?.take(60)
        var path = "letter_requests/$requestId"
        return try {
            requireUserId()
            val docRef = db.collection("letter_requests").document(requestId)
            path = docRef.path
            val updates = mutableMapOf<String, Any>(
                "signerRole" to signer.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!cleanNumber.isNullOrEmpty()) {
                updates["letterNumber"] = cleanNumber
            }
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun processCitizenReport(
        reportId: String,
        newStatus: ReportStatus,
        adminNotes: String?
    ): Result<Unit> {
        if (reportId.isBlank()) {
            return Result.failure(IllegalArgumentException("ID laporan tidak valid."))
        }
        val cleanNotes = adminNotes?.trim()?.take(300)
        var path = "citizen_reports/$reportId"
        return try {
            requireUserId()
            val docRef = db.collection("citizen_reports").document(reportId)
            path = docRef.path
            val updates = mutableMapOf<String, Any>(
                "status" to newStatus.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (cleanNotes != null) {
                updates["adminNotes"] = cleanNotes
            }
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateLetterDatabaseRecord(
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
        isAdminEdit: Boolean,
        letterNumber: String?,
        signer: OfficialSigner?,
        status: LetterStatus?
    ): Result<Unit> {
        if (requestId.isBlank()) {
            return Result.failure(IllegalArgumentException("ID surat tidak valid."))
        }
        val cleanName = applicantName.trim()
        val cleanNik = nik.trim()
        val cleanRtRw = rtRw.trim()
        val cleanPhone = phone.trim()
        val cleanPurpose = purpose.trim()
        val cleanNotes = notes?.trim()?.take(300) ?: ""

        if (cleanName.length !in 2..100) {
            return Result.failure(IllegalArgumentException("Nama pemohon harus 2–100 karakter."))
        }
        if (!cleanNik.matches(Regex("^[0-9]{16}$"))) {
            return Result.failure(IllegalArgumentException("NIK harus tepat 16 digit angka."))
        }
        if (cleanRtRw.length > 30) {
            return Result.failure(IllegalArgumentException("RT / RW maksimal 30 karakter."))
        }
        if (cleanPhone.length !in 6..25) {
            return Result.failure(IllegalArgumentException("Nomor WhatsApp/HP harus 6–25 karakter."))
        }
        if (cleanPurpose.length !in 2..500) {
            return Result.failure(IllegalArgumentException("Keperluan surat minimal 2 karakter."))
        }

        val cleanBirth = birthPlaceDate?.trim()
        val cleanGender = gender?.trim()
        val cleanReligion = religion?.trim()
        val cleanMarital = maritalStatus?.trim()
        val cleanOccupation = occupation?.trim()
        val cleanAddress = address?.trim()
        val cleanDomicile = domicileAddress?.trim()
        val cleanLingkungan = lingkungan?.trim()
        val cleanStudentName = studentName?.trim()
        val cleanStudentNik = studentNik?.trim()
        val cleanStudentBirth = studentBirthPlaceDate?.trim()
        val cleanStudentGender = studentGender?.trim()
        val cleanStudentAddress = studentAddress?.trim()
        val cleanBusiness = businessField?.trim()

        if (letterType.requiresExtendedIdentity) {
            if (cleanBirth.isNullOrBlank() || cleanBirth.length !in 3..80) {
                return Result.failure(IllegalArgumentException("Tempat/Tgl. Lahir wajib diisi (3–80 karakter)."))
            }
            if (cleanGender.isNullOrBlank() || cleanGender.length !in 3..25) {
                return Result.failure(IllegalArgumentException("Jenis Kelamin wajib diisi."))
            }
            if (cleanReligion.isNullOrBlank() || cleanReligion.length !in 3..30) {
                return Result.failure(IllegalArgumentException("Agama wajib diisi."))
            }
            if (cleanMarital.isNullOrBlank() || cleanMarital.length !in 3..30) {
                return Result.failure(IllegalArgumentException("Status Perkawinan wajib diisi."))
            }
            if (cleanOccupation.isNullOrBlank() || cleanOccupation.length !in 2..80) {
                return Result.failure(IllegalArgumentException("Pekerjaan wajib diisi (2–80 karakter)."))
            }
            if (cleanAddress.isNullOrBlank() || cleanAddress.length !in 5..200) {
                return Result.failure(IllegalArgumentException("Alamat wajib diisi (5–200 karakter)."))
            }
        }
        if (letterType == LetterType.SKU && (cleanBusiness.isNullOrBlank() || cleanBusiness.length !in 2..150)) {
            return Result.failure(IllegalArgumentException("Bidang usaha wajib diisi (2–150 karakter)."))
        }
        if (letterType == LetterType.DOMISILI) {
            if (cleanDomicile.isNullOrBlank() || cleanDomicile.length !in 5..200) {
                return Result.failure(IllegalArgumentException("Alamat domisili wajib diisi (5–200 karakter)."))
            }
            if (cleanLingkungan.isNullOrBlank() || cleanLingkungan.length !in 2..80) {
                return Result.failure(IllegalArgumentException("Lingkungan domisili wajib diisi."))
            }
            if (cleanRtRw.length !in 2..30) {
                return Result.failure(IllegalArgumentException("RT / RW domisili wajib diisi."))
            }
        }
        if (letterType == LetterType.SKTM) {
            if (cleanStudentName.isNullOrBlank() || cleanStudentName.length !in 2..100) {
                return Result.failure(IllegalArgumentException("Nama siswa/anak wajib diisi."))
            }
            if (cleanStudentNik.isNullOrBlank() || !cleanStudentNik.matches(Regex("^[0-9]{16}$"))) {
                return Result.failure(IllegalArgumentException("NIK siswa/anak harus tepat 16 digit angka."))
            }
            if (cleanStudentBirth.isNullOrBlank() || cleanStudentBirth.length !in 3..80) {
                return Result.failure(IllegalArgumentException("Tempat/Tgl. Lahir siswa wajib diisi."))
            }
            if (cleanStudentGender.isNullOrBlank() || cleanStudentGender.length !in 3..25) {
                return Result.failure(IllegalArgumentException("Jenis kelamin siswa wajib diisi."))
            }
            if (cleanStudentAddress.isNullOrBlank() || cleanStudentAddress.length !in 5..200) {
                return Result.failure(IllegalArgumentException("Alamat siswa wajib diisi."))
            }
        }

        var path = "letter_requests/$requestId"
        return try {
            requireUserId()
            val docRef = db.collection("letter_requests").document(requestId)
            path = docRef.path
            val updates = mutableMapOf<String, Any>(
                "applicantName" to cleanName,
                "nik" to cleanNik,
                "rtRw" to cleanRtRw,
                "phone" to cleanPhone,
                "purpose" to cleanPurpose,
                "notes" to cleanNotes,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (letterType.requiresExtendedIdentity) {
                updates["birthPlaceDate"] = cleanBirth!!
                updates["gender"] = cleanGender!!
                updates["religion"] = cleanReligion!!
                updates["maritalStatus"] = cleanMarital!!
                updates["occupation"] = cleanOccupation!!
                updates["address"] = cleanAddress!!
            }
            if (letterType == LetterType.SKU) {
                updates["businessField"] = cleanBusiness!!
            }
            if (letterType == LetterType.DOMISILI) {
                updates["domicileAddress"] = cleanDomicile!!
                updates["lingkungan"] = cleanLingkungan!!
            }
            if (letterType == LetterType.SKTM) {
                updates["studentName"] = cleanStudentName!!
                updates["studentNik"] = cleanStudentNik!!
                updates["studentBirthPlaceDate"] = cleanStudentBirth!!
                updates["studentGender"] = cleanStudentGender!!
                updates["studentAddress"] = cleanStudentAddress!!
            }
            if (isAdminEdit) {
                if (letterNumber != null) {
                    updates["letterNumber"] = letterNumber.trim().take(60)
                }
                if (signer != null) {
                    updates["signerRole"] = signer.name
                }
                if (status != null) {
                    updates["status"] = status.name
                }
            }
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updateCitizenReportDatabaseRecord(
        reportId: String,
        category: ReportCategory,
        title: String,
        location: String,
        description: String,
        urgency: ReportUrgency,
        isAdminEdit: Boolean,
        status: ReportStatus?,
        adminNotes: String?
    ): Result<Unit> {
        if (reportId.isBlank()) {
            return Result.failure(IllegalArgumentException("ID laporan tidak valid."))
        }
        val cleanTitle = title.trim()
        val cleanLocation = location.trim()
        val cleanDescription = description.trim()
        val cleanAdminNotes = adminNotes?.trim()?.take(300) ?: ""

        if (cleanTitle.length !in 4..120) {
            return Result.failure(IllegalArgumentException("Judul laporan harus 4–120 karakter."))
        }
        if (cleanLocation.length !in 3..150) {
            return Result.failure(IllegalArgumentException("Lokasi kejadian minimal 3 karakter."))
        }
        if (cleanDescription.length !in 10..800) {
            return Result.failure(IllegalArgumentException("Deskripsi laporan minimal 10 karakter."))
        }

        var path = "citizen_reports/$reportId"
        return try {
            requireUserId()
            val docRef = db.collection("citizen_reports").document(reportId)
            path = docRef.path
            val updates = mutableMapOf<String, Any>(
                "category" to category.name,
                "title" to cleanTitle,
                "location" to cleanLocation,
                "description" to cleanDescription,
                "urgency" to urgency.name,
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (isAdminEdit) {
                if (status != null) {
                    updates["status"] = status.name
                }
                updates["adminNotes"] = cleanAdminNotes
            }
            docRef.update(updates).await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }
}
