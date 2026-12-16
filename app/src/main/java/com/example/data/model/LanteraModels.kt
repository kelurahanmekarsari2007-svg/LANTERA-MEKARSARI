package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class LetterType(
    val title: String,
    val shortCode: String,
    val estimatedDays: String,
    val summary: String,
    val requirements: List<String>
) {
    SKTM(
        title = "Surat Keterangan Tidak Mampu (SKTM Sekolah)",
        shortCode = "SKTM Sekolah",
        estimatedDays = "1 Hari Kerja",
        summary = "Untuk melengkapi persyaratan administrasi sekolah, pengajuan beasiswa, atau keringanan biaya pendidikan.",
        requirements = listOf(
            "Fotokopi e-KTP Orang Tua/Wali & Kartu Keluarga (KK)",
            "Surat Pengantar dari Ketua RT & RW setempat",
            "Data lengkap siswa/anak (Nama, NIK, Tempat/Tgl. Lahir, dan Alamat)"
        )
    ),
    DOMISILI(
        title = "Surat Keterangan Domisili Penduduk",
        shortCode = "Domisili",
        estimatedDays = "1 Hari Kerja",
        summary = "Keterangan resmi tempat tinggal penduduk di wilayah Kelurahan Mekarsari sesuai pengantar RT/RW.",
        requirements = listOf(
            "Fotokopi e-KTP & Kartu Keluarga (KK)",
            "Surat Pengantar RT & RW Kelurahan Mekarsari",
            "Alamat domisili saat ini & nama lingkungan di Kelurahan Mekarsari"
        )
    ),
    SKU(
        title = "Surat Keterangan Usaha",
        shortCode = "SKU",
        estimatedDays = "1–2 Hari Kerja",
        summary = "Dokumen pendukung legalitas UMKM, pengajuan KUR perbankan, atau pembuatan NIB.",
        requirements = listOf(
            "Fotokopi e-KTP & Kartu Keluarga (KK)",
            "Surat Pengantar RT & RW sesuai lokasi usaha",
            "Foto tempat usaha atau bukti aktivitas usaha"
        )
    ),
    PENGANTAR_KTP_KK(
        title = "Pengantar e-KTP / Kartu Keluarga",
        shortCode = "KTP / KK",
        estimatedDays = "1 Hari Kerja",
        summary = "Surat pengantar perekaman e-KTP baru, pembaruan KK, atau pergantian dokumen hilang/rusak.",
        requirements = listOf(
            "Surat Pengantar RT & RW",
            "Kartu Keluarga (KK) asli / fotokopi",
            "Surat Kehilangan Kepolisian (khusus dokumen hilang)"
        )
    ),
    BELUM_MENIKAH(
        title = "Surat Keterangan Belum Menikah",
        shortCode = "Belum Nikah",
        estimatedDays = "1 Hari Kerja",
        summary = "Untuk keperluan administrasi pernikahan (KUA/Catatan Sipil) atau persyaratan melamar pekerjaan.",
        requirements = listOf(
            "Fotokopi e-KTP & Kartu Keluarga (KK)",
            "Surat Pengantar RT & RW setempat",
            "Surat Pernyataan Belum Pernah Menikah bermaterai Rp10.000"
        )
    ),
    PENGANTAR_SKCK(
        title = "Surat Pengantar SKCK",
        shortCode = "SKCK",
        estimatedDays = "1 Hari Kerja",
        summary = "Pengantar kelurahan untuk penerbitan SKCK di Polsek/Polres setempat.",
        requirements = listOf(
            "Fotokopi e-KTP & Kartu Keluarga (KK)",
            "Surat Pengantar RT & RW setempat",
            "Pas foto berwarna latar merah ukuran 4x6 (untuk dibawa ke Polsek)"
        )
    );

    val requiresExtendedIdentity: Boolean
        get() = this == SKU || this == BELUM_MENIKAH || this == DOMISILI || this == SKTM

    val officialDocumentTitle: String
        get() = when (this) {
            SKTM -> "SURAT KETERANGAN TIDAK MAMPU"
            DOMISILI -> "SURAT KETERANGAN DOMISILI"
            BELUM_MENIKAH -> "SURAT KETERANGAN BELUM MENIKAH"
            SKU -> "SURAT KETERANGAN USAHA"
            PENGANTAR_KTP_KK -> "PENGANTAR E-KTP / KARTU KELUARGA"
            PENGANTAR_SKCK -> "SURAT PENGANTAR SKCK"
        }

    companion object {
        fun fromRaw(raw: String): LetterType =
            entries.firstOrNull { it.name == raw } ?: DOMISILI
    }
}

enum class LetterStatus(val label: String) {
    DIAJUKAN("Diajukan"),
    DIPROSES("Diproses"),
    SELESAI("Selesai"),
    DIBATALKAN("Dibatalkan");

    companion object {
        fun fromRaw(raw: String): LetterStatus =
            entries.firstOrNull { it.name == raw } ?: DIAJUKAN
    }
}

enum class ReportCategory(val label: String, val hint: String) {
    INFRASTRUKTUR("Infrastruktur & Jalan", "Jalan berlubang, drainase tersumbat, jembatan rusak"),
    KEBERSIHAN("Kebersihan & Sampah", "Penumpukan sampah, TPS penuh, saluran kotor"),
    PENERANGAN("Penerangan Jalan", "Lampu jalan (PJU) padam atau tiang miring"),
    KEAMANAN("Keamanan & Ketertiban", "Gangguan ketertiban, pos kamling, rawan lalu lintas"),
    SOSIAL("Sosial & Kesehatan", "Posyandu, layanan lansia, warga membutuhkan bantuan"),
    ADMINISTRASI("Administrasi Layanan", "Saran atau kendala pelayanan loket kelurahan");

    companion object {
        fun fromRaw(raw: String): ReportCategory =
            entries.firstOrNull { it.name == raw } ?: INFRASTRUKTUR
    }
}

enum class ReportUrgency(val label: String) {
    BIASA("Normal"),
    MENDESAK("Mendesak");

    companion object {
        fun fromRaw(raw: String): ReportUrgency =
            entries.firstOrNull { it.name == raw } ?: BIASA
    }
}

enum class ReportStatus(val label: String) {
    TERKIRIM("Terkirim"),
    DITINDAKLANJUTI("Ditindaklanjuti"),
    SELESAI("Selesai"),
    DIBATALKAN("Dibatalkan");

    companion object {
        fun fromRaw(raw: String): ReportStatus =
            entries.firstOrNull { it.name == raw } ?: TERKIRIM
    }
}

@Keep
@IgnoreExtraProperties
data class CitizenProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val fullName: String = "",
    val nik: String = "",
    val rtRw: String = "",
    val address: String = "",
    val phone: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LetterRequest(
    @DocumentId val id: String = "",
    val userId: String = "",
    val trackingCode: String = "",
    val letterType: String = LetterType.DOMISILI.name,
    val applicantName: String = "",
    val nik: String = "",
    val rtRw: String = "",
    val phone: String = "",
    val purpose: String = "",
    val notes: String? = null,
    val birthPlaceDate: String? = null,
    val gender: String? = null,
    val religion: String? = null,
    val maritalStatus: String? = null,
    val occupation: String? = null,
    val address: String? = null,
    val domicileAddress: String? = null,
    val lingkungan: String? = null,
    val studentName: String? = null,
    val studentNik: String? = null,
    val studentBirthPlaceDate: String? = null,
    val studentGender: String? = null,
    val studentAddress: String? = null,
    val businessField: String? = null,
    val letterNumber: String? = null,
    val signerRole: String? = null,
    val ktpPhotoBase64: String? = null,
    val pengantarPhotoBase64: String? = null,
    val usahaPhotoBase64: String? = null,
    val optionalPhotoBase64: String? = null,
    val status: String = LetterStatus.DIAJUKAN.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

enum class OfficialSigner(
    val displayTitle: String,
    val headerLine1: String,
    val headerLine2: String,
    val headerLine3: String? = null,
    val officialName: String,
    val nip: String
) {
    LURAH(
        displayTitle = "Lurah Mekarsari",
        headerLine1 = "an. Camat Banjar",
        headerLine2 = "Lurah Mekarsari",
        headerLine3 = null,
        officialName = "ASEP INTAN YULIANA, S.STP., M.A.P",
        nip = "199207292015071003"
    ),
    KASI_EKBANG(
        displayTitle = "An. Lurah Mekarsari U.b Kasi Ekbang",
        headerLine1 = "An. Lurah Mekarsari",
        headerLine2 = "U.b",
        headerLine3 = "Kasi Ekbang",
        officialName = "BUDIAMAN PRACITA, A.Md",
        nip = "198210112009011007"
    );

    val signatureHeaderLines: List<String>
        get() = listOfNotNull(headerLine1, headerLine2, headerLine3)

    companion object {
        fun fromRaw(raw: String?): OfficialSigner =
            entries.firstOrNull { it.name == raw } ?: LURAH
    }
}

@Keep
@IgnoreExtraProperties
data class CitizenReport(
    @DocumentId val id: String = "",
    val userId: String = "",
    val ticketCode: String = "",
    val category: String = ReportCategory.INFRASTRUKTUR.name,
    val title: String = "",
    val location: String = "",
    val description: String = "",
    val urgency: String = ReportUrgency.BIASA.name,
    val status: String = ReportStatus.TERKIRIM.name,
    val adminNotes: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

data class VillageAnnouncement(
    val id: String,
    val tag: String,
    val title: String,
    val dateLabel: String,
    val summary: String,
    val fullContent: String,
    val location: String
)

data class EmergencyContact(
    val name: String,
    val role: String,
    val phone: String
)

object MekarsariDirectoryData {
    const val OFFICE_NAME = "Kantor Kelurahan Mekarsari"
    const val OFFICE_ADDRESS = "Jalan Tentara Pelajar No. 12. Banjar 46321 Jawa Barat"
    const val OFFICE_PHONE = "(0265) 744323"
    const val OFFICE_WEBSITE = "www.kelurahanmekarsari.banjarkota.go.id"
    const val OFFICE_HOURS = "Senin – Jumat, 08.00 – 15.30 WIB"
    const val OFFICE_EMAIL = "kelurahan.mekarsari2007@gmail.com"
    const val MOTTO = "Cepat, Transparan, Melayani dengan Cahaya Kepedulian"

    val genderOptions = listOf("Laki-laki", "Perempuan")
    val religionOptions = listOf("Islam", "Kristen", "Katolik", "Hindu", "Buddha", "Konghucu")
    val maritalStatusOptions = listOf("Belum Kawin", "Kawin", "Cerai Hidup", "Cerai Mati")

    val rtRwPresets = listOf(
        "RT 001 / RW 001",
        "RT 002 / RW 001",
        "RT 003 / RW 002",
        "RT 004 / RW 002",
        "RT 001 / RW 003",
        "RT 002 / RW 003",
        "RT 001 / RW 004",
        "RT 002 / RW 004"
    )

    val announcements = listOf(
        VillageAnnouncement(
            id = "ann_1",
            tag = "Pelayanan",
            title = "Layanan Jemput Bola Perekaman e-KTP & KIA Warga",
            dateLabel = "Sabtu, 20 Des 2026 • 08.30 WIB",
            summary = "Disdukcapil bersama Kelurahan Mekarsari membuka layanan rekam e-KTP dan Kartu Identitas Anak di Aula Kelurahan.",
            fullContent = "Warga Kelurahan Mekarsari yang belum melakukan perekaman e-KTP atau pembuatan Kartu Identitas Anak (KIA) dapat hadir langsung ke Aula Kantor Kelurahan Mekarsari pada hari Sabtu mulai pukul 08.30 hingga 13.00 WIB. Harap membawa fotokopi Kartu Keluarga dan akta kelahiran asli/salinan.",
            location = "Aula Kantor Kelurahan Mekarsari"
        ),
        VillageAnnouncement(
            id = "ann_2",
            tag = "Kesehatan",
            title = "Posyandu Balita, Lansia & Pemeriksaan Gizi RW 01–04",
            dateLabel = "Selasa, 16 Des 2026 • 09.00 WIB",
            summary = "Penimbangan balita, pemberian vitamin, serta cek tekanan darah dan gula darah gratis bagi lansia.",
            fullContent = "Kader Posyandu Mekarsari bekerja sama dengan Puskesmas setempat mengadakan pemeriksaan kesehatan terpadu untuk balita dan warga lanjut usia. Warga diimbau membawa buku KIA dan kartu identitas saat hadir di Balai Warga masing-masing RW.",
            location = "Balai Warga RW 01 – RW 04"
        ),
        VillageAnnouncement(
            id = "ann_3",
            tag = "Gotong Royong",
            title = "Kerja Bakti Bersih Saluran & Antisipasi Musim Hujan",
            dateLabel = "Minggu, 21 Des 2026 • 07.00 WIB",
            summary = "Gerakan serentak pembersihan selokan dan pemangkasan dahan rawan tumbang di lingkungan Mekarsari.",
            fullContent = "Seluruh Ketua RT/RW bersama warga diajak berpartisipasi dalam kerja bakti lingkungan guna memastikan saluran air lancar selama puncak musim penghujan. Kantong sampah organik dan armada angkut kebersihan akan disiagakan di tiap sudut RW.",
            location = "Seluruh Wilayah RW 01 – RW 08"
        ),
        VillageAnnouncement(
            id = "ann_4",
            tag = "UMKM",
            title = "Pendampingan Pembuatan NIB & Sertifikasi Halal UMKM",
            dateLabel = "Rabu, 24 Des 2026 • 10.00 WIB",
            summary = "Klinik pendampingan gratis bagi pelaku usaha rumahan Mekarsari untuk memiliki Nomor Induk Berusaha.",
            fullContent = "Pelaku usaha mikro dan kecil di Kelurahan Mekarsari dapat memanfaatkan fasilitas pendampingan OSS-RBA untuk penerbitan NIB secara gratis. Siapkan KTP, alamat email aktif, dan Surat Keterangan Usaha (SKU) yang dapat diajukan langsung lewat menu Surat di aplikasi LANTERA.",
            location = "Ruang Pelayanan Terpadu Lt. 1"
        )
    )

    val contacts = listOf(
        EmergencyContact(
            name = "Sekretariat Pelayanan LANTERA",
            role = "Loket Administrasi & Surat",
            phone = "(021) 8742-1901"
        ),
        EmergencyContact(
            name = "Bhabinkamtibmas Mekarsari",
            role = "Keamanan & Ketertiban Wilayah",
            phone = "0812-8890-1102"
        ),
        EmergencyContact(
            name = "Babinsa Kelurahan Mekarsari",
            role = "Pembinaan Teritorial & Kebencanaan",
            phone = "0813-8401-2204"
        ),
        EmergencyContact(
            name = "Puskesmas Kelurahan Mekarsari",
            role = "Layanan Kesehatan & Ambulans",
            phone = "(021) 8742-3310"
        ),
        EmergencyContact(
            name = "Posko Damkar & Kedaruratan",
            role = "Penanggulangan Bencana 24 Jam",
            phone = "112"
        )
    )
}
