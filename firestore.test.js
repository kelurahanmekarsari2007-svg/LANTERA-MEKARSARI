const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_warga_01";
const BOB_UID = "bob_warga_02";
const ADMIN_UID = "petugas_mekarsari_01";
const ADMIN_EMAIL = "kelurahan.mekarsari2007@gmail.com";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated user: denied all reads and writes", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(unauthDb.collection("citizen_profiles").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("letter_requests").where("userId", "==", ALICE_UID).get());
  await assertFails(unauthDb.collection("citizen_reports").where("userId", "==", ALICE_UID).get());

  await assertFails(
    unauthDb.collection("letter_requests").doc("req_unauth").set({
      userId: ALICE_UID,
      trackingCode: "LTR-2026-1111",
      letterType: "DOMISILI",
      applicantName: "Anonim",
      nik: "3275011234560001",
      rtRw: "RT 001 / RW 001",
      phone: "081234567890",
      purpose: "Keperluan administrasi",
      ktpPhotoBase64: "A".repeat(120),
      pengantarPhotoBase64: "B".repeat(120),
      status: "DIAJUKAN",
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("CitizenProfile: owner CRUD succeeds, cross-user and list denied", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("citizen_profiles").doc(ALICE_UID).set({
      userId: ALICE_UID,
      fullName: "Siti Aminah",
      nik: "3275011234560001",
      rtRw: "RT 002 / RW 001",
      address: "Jl. Melati No. 12, Mekarsari",
      phone: "081298765432",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(aliceDb.collection("citizen_profiles").doc(ALICE_UID).get());
  await assertSucceeds(
    aliceDb.collection("citizen_profiles").doc(ALICE_UID).update({
      phone: "081200001111",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  await assertFails(aliceDb.collection("citizen_profiles").get());
  await assertFails(bobDb.collection("citizen_profiles").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("citizen_profiles").doc(ALICE_UID).update({
      phone: "081111111111",
      updatedAt: new Date(Date.now() - 1000),
    })
  );
});

test("LetterRequest: citizen CRUD, cross-user denial, and verified admin processing", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  const spoofedAdminDb = testEnv.authenticatedContext("spoof_uid", {
    email: ADMIN_EMAIL,
    email_verified: false,
  }).firestore();
  const created = new Date(Date.now() - 10000);

  // Missing mandatory KTP or Pengantar RT/RW photos must fail
  await assertFails(
    aliceDb.collection("letter_requests").doc("req_no_photos").set({
      userId: ALICE_UID,
      trackingCode: "LTR-2026-0001",
      letterType: "SKTM",
      applicantName: "Siti Aminah",
      nik: "3275011234560001",
      rtRw: "RT 002 / RW 001",
      phone: "081298765432",
      purpose: "Pengajuan beasiswa sekolah anak",
      status: "DIAJUKAN",
      createdAt: created,
      updatedAt: created,
    })
  );

  // SKU without mandatory usahaPhotoBase64 must fail
  await assertFails(
    aliceDb.collection("letter_requests").doc("req_sku_missing_usaha").set({
      userId: ALICE_UID,
      trackingCode: "LTR-2026-0002",
      letterType: "SKU",
      applicantName: "Siti Aminah",
      nik: "3275011234560001",
      rtRw: "RT 002 / RW 001",
      phone: "081298765432",
      purpose: "Pengajuan KUR warung sembako",
      ktpPhotoBase64: "A".repeat(120),
      pengantarPhotoBase64: "B".repeat(120),
      status: "DIAJUKAN",
      createdAt: created,
      updatedAt: created,
    })
  );

  // SKU without mandatory SKU template fields must fail
  await assertFails(
    aliceDb.collection("letter_requests").doc("req_sku_missing_fields").set({
      userId: ALICE_UID,
      trackingCode: "LTR-2026-0003",
      letterType: "SKU",
      applicantName: "Siti Aminah",
      nik: "3275011234560001",
      rtRw: "RT 002 / RW 001",
      phone: "081298765432",
      purpose: "Pengajuan KUR warung sembako",
      ktpPhotoBase64: "A".repeat(120),
      pengantarPhotoBase64: "B".repeat(120),
      usahaPhotoBase64: "C".repeat(120),
      status: "DIAJUKAN",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Missing mandatory purpose must fail
  await assertFails(
    aliceDb.collection("letter_requests").doc("req_missing_purpose").set({
      userId: ALICE_UID,
      trackingCode: "LTR-2026-0004",
      letterType: "DOMISILI",
      applicantName: "Siti Aminah",
      nik: "3275011234560001",
      phone: "081298765432",
      ktpPhotoBase64: "A".repeat(120),
      pengantarPhotoBase64: "B".repeat(120),
      status: "DIAJUKAN",
      createdAt: created,
      updatedAt: created,
    })
  );

  // SKU with all template fields, purpose, usahaPhotoBase64, and optionalPhotoBase64 (no rtRw/notes) succeeds
  await assertSucceeds(
    aliceDb.collection("letter_requests").doc("req_sku_ok").set({
      userId: ALICE_UID,
      trackingCode: "LTR-2026-4822",
      letterType: "SKU",
      applicantName: "Siti Aminah",
      nik: "3275011234560001",
      phone: "081298765432",
      purpose: "Bank BJB",
      birthPlaceDate: "Banjar, 14 Mei 1988",
      gender: "Perempuan",
      religion: "Islam",
      maritalStatus: "Kawin",
      occupation: "Wiraswasta",
      address: "Jl. Tentara Pelajar No. 20 RT 002 / RW 001",
      businessField: "Perdagangan Sembako",
      ktpPhotoBase64: "A".repeat(120),
      pengantarPhotoBase64: "B".repeat(120),
      usahaPhotoBase64: "C".repeat(120),
      optionalPhotoBase64: "D".repeat(120),
      status: "DIAJUKAN",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Admin can set letterNumber and signerRole on req_sku_ok (without modifying citizen purpose)
  await assertSucceeds(
    adminDb.collection("letter_requests").doc("req_sku_ok").update({
      letterNumber: "B/517/042/Kel.Mks/XII/2026",
      signerRole: "KASI_EKBANG",
      updatedAt: new Date(Date.now() - 400),
    })
  );

  // General letter (PENGANTAR_SKCK) with short target purpose and without rtRw or notes succeeds
  await assertSucceeds(
    aliceDb.collection("letter_requests").doc("req_skck_minimal").set({
      userId: ALICE_UID,
      trackingCode: "LTR-2026-4823",
      letterType: "PENGANTAR_SKCK",
      applicantName: "Siti Aminah",
      nik: "3275011234560001",
      phone: "081298765432",
      purpose: "Polres Banjar",
      ktpPhotoBase64: "A".repeat(120),
      pengantarPhotoBase64: "B".repeat(120),
      status: "DIAJUKAN",
      createdAt: created,
      updatedAt: created,
    })
  );

  // BELUM_MENIKAH without extended identity fields must fail
  await assertFails(
    aliceDb.collection("letter_requests").doc("req_belum_menikah_bad").set({
      userId: ALICE_UID,
      trackingCode: "LTR-2026-4824",
      letterType: "BELUM_MENIKAH",
      applicantName: "Rina Lestari",
      nik: "3275011234560002",
      phone: "081298765432",
      purpose: "KUA Kec. Banjar",
      ktpPhotoBase64: "A".repeat(120),
      pengantarPhotoBase64: "B".repeat(120),
      status: "DIAJUKAN",
      createdAt: created,
      updatedAt: created,
    })
  );

  // BELUM_MENIKAH with all template fields succeeds
  await assertSucceeds(
    aliceDb.collection("letter_requests").doc("req_belum_menikah_ok").set({
      userId: ALICE_UID,
      trackingCode: "LTR-2026-4825",
      letterType: "BELUM_MENIKAH",
      applicantName: "Rina Lestari",
      nik: "3275011234560002",
      phone: "081298765432",
      purpose: "KUA Kec. Banjar",
      birthPlaceDate: "Banjar, 10 Juli 2000",
      gender: "Perempuan",
      religion: "Islam",
      maritalStatus: "Belum Kawin",
      occupation: "Karyawan Swasta",
      address: "Jl. Tentara Pelajar No. 15 RT 001 / RW 001",
      ktpPhotoBase64: "A".repeat(120),
      pengantarPhotoBase64: "B".repeat(120),
      status: "DIAJUKAN",
      createdAt: created,
      updatedAt: created,
    })
  );

  // DOMISILI without domicileAddress / lingkungan / rtRw must fail
  await assertFails(
    aliceDb.collection("letter_requests").doc("req_domisili_bad").set({
      userId: ALICE_UID,
      trackingCode: "LTR-2026-4826",
      letterType: "DOMISILI",
      applicantName: "Budi Santoso",
      nik: "3275011234560003",
      phone: "081298765432",
      purpose: "Bank BJB",
      birthPlaceDate: "Ciamis, 02 Februari 1992",
      gender: "Laki-laki",
      religion: "Islam",
      maritalStatus: "Kawin",
      occupation: "Wiraswasta",
      address: "Jl. Raya Ciamis No. 10",
      ktpPhotoBase64: "A".repeat(120),
      pengantarPhotoBase64: "B".repeat(120),
      status: "DIAJUKAN",
      createdAt: created,
      updatedAt: created,
    })
  );

  // DOMISILI with all template fields succeeds
  await assertSucceeds(
    aliceDb.collection("letter_requests").doc("req_domisili_ok").set({
      userId: ALICE_UID,
      trackingCode: "LTR-2026-4827",
      letterType: "DOMISILI",
      applicantName: "Budi Santoso",
      nik: "3275011234560003",
      rtRw: "RT 002 / RW 001",
      phone: "081298765432",
      purpose: "Bank BJB",
      birthPlaceDate: "Ciamis, 02 Februari 1992",
      gender: "Laki-laki",
      religion: "Islam",
      maritalStatus: "Kawin",
      occupation: "Wiraswasta",
      address: "Jl. Raya Ciamis No. 10",
      domicileAddress: "Lingkungan Sukarame RT 002 / RW 001",
      lingkungan: "Sukarame",
      ktpPhotoBase64: "A".repeat(120),
      pengantarPhotoBase64: "B".repeat(120),
      status: "DIAJUKAN",
      createdAt: created,
      updatedAt: created,
    })
  );

  // SKTM Sekolah without student fields must fail
  await assertFails(
    aliceDb.collection("letter_requests").doc("req_sktm_bad").set({
      userId: ALICE_UID,
      trackingCode: "LTR-2026-4828",
      letterType: "SKTM",
      applicantName: "Siti Aminah",
      nik: "3275011234560001",
      rtRw: "RT 002 / RW 001",
      phone: "081298765432",
      purpose: "SMAN 1 Banjar",
      birthPlaceDate: "Banjar, 14 Mei 1988",
      gender: "Perempuan",
      religion: "Islam",
      maritalStatus: "Kawin",
      occupation: "Ibu Rumah Tangga",
      address: "Jl. Tentara Pelajar No. 20 RT 002 / RW 001",
      ktpPhotoBase64: "A".repeat(120),
      pengantarPhotoBase64: "B".repeat(120),
      status: "DIAJUKAN",
      createdAt: created,
      updatedAt: created,
    })
  );

  // SKTM Sekolah with complete parent & student fields succeeds
  await assertSucceeds(
    aliceDb.collection("letter_requests").doc("req_001").set({
      userId: ALICE_UID,
      trackingCode: "LTR-2026-4821",
      letterType: "SKTM",
      applicantName: "Siti Aminah",
      nik: "3275011234560001",
      rtRw: "RT 002 / RW 001",
      phone: "081298765432",
      purpose: "SMAN 1 Banjar",
      notes: "Mohon diproses segera",
      birthPlaceDate: "Banjar, 14 Mei 1988",
      gender: "Perempuan",
      religion: "Islam",
      maritalStatus: "Kawin",
      occupation: "Ibu Rumah Tangga",
      address: "Jl. Tentara Pelajar No. 20 RT 002 / RW 001",
      studentName: "Ahmad Fauzan",
      studentNik: "3275011234569999",
      studentBirthPlaceDate: "Banjar, 12 Maret 2011",
      studentGender: "Laki-laki",
      studentAddress: "Jl. Tentara Pelajar No. 20 RT 002 / RW 001",
      ktpPhotoBase64: "A".repeat(120),
      pengantarPhotoBase64: "B".repeat(120),
      status: "DIAJUKAN",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Regular user must filter by userId; unfiltered list denied
  await assertSucceeds(aliceDb.collection("letter_requests").where("userId", "==", ALICE_UID).get());
  await assertFails(aliceDb.collection("letter_requests").get());

  // Spoofed unverified admin email denied
  await assertFails(spoofedAdminDb.collection("letter_requests").get());
  await assertFails(
    spoofedAdminDb.collection("letter_requests").doc("req_001").update({
      status: "DIPROSES",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Regular user cannot self-promote status to SELESAI
  await assertFails(
    aliceDb.collection("letter_requests").doc("req_001").update({
      status: "SELESAI",
      updatedAt: new Date(Date.now() - 1000),
    })
  );

  // Verified admin can list all requests and update status + notes
  await assertSucceeds(adminDb.collection("letter_requests").get());
  await assertSucceeds(
    adminDb.collection("letter_requests").doc("req_001").update({
      status: "DIPROSES",
      notes: "Berkas sedang ditandatangani Lurah",
      updatedAt: new Date(Date.now() - 800),
    })
  );
  await assertSucceeds(
    adminDb.collection("letter_requests").doc("req_001").update({
      status: "SELESAI",
      notes: "Surat selesai, silakan ambil di Loket 1",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Once DIPROSES/SELESAI, citizen cannot edit or delete
  await assertFails(
    aliceDb.collection("letter_requests").doc("req_001").update({
      purpose: "Ubah setelah diproses",
      notes: "",
      phone: "081298765432",
      rtRw: "RT 002 / RW 001",
      updatedAt: new Date(Date.now() - 200),
    })
  );
  await assertFails(aliceDb.collection("letter_requests").doc("req_001").delete());

  // Cross-user access denied
  await assertFails(bobDb.collection("letter_requests").doc("req_001").get());
});

test("CitizenReport: citizen create, adminNotes blocked for citizen, verified admin processes", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  const created = new Date(Date.now() - 10000);

  // Citizen cannot inject adminNotes on create
  await assertFails(
    aliceDb.collection("citizen_reports").doc("rep_bad").set({
      userId: ALICE_UID,
      ticketCode: "ADU-2026-1111",
      category: "PENERANGAN",
      title: "Lampu jalan padam",
      location: "Jl. Mekarsari RT 001",
      description: "Lampu jalan padam sejak malam tadi.",
      urgency: "BIASA",
      status: "TERKIRIM",
      adminNotes: "Disetujui palsu",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("citizen_reports").doc("rep_001").set({
      userId: ALICE_UID,
      ticketCode: "ADU-2026-3041",
      category: "PENERANGAN",
      title: "Lampu jalan utama padam",
      location: "Jl. Mekarsari Raya RT 003 / RW 002",
      description: "Dua tiang lampu PJU padam sejak kemarin malam sehingga jalanan gelap.",
      urgency: "MENDESAK",
      status: "TERKIRIM",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Verified admin can list all reports and add adminNotes
  await assertSucceeds(adminDb.collection("citizen_reports").get());
  await assertSucceeds(
    adminDb.collection("citizen_reports").doc("rep_001").update({
      status: "DITINDAKLANJUTI",
      adminNotes: "Petugas PJU sudah dijadwalkan hari ini pukul 14.00 WIB",
      updatedAt: new Date(Date.now() - 500),
    })
  );
  await assertSucceeds(
    adminDb.collection("citizen_reports").doc("rep_001").update({
      status: "SELESAI",
      adminNotes: "Lampu PJU sudah menyala kembali",
      updatedAt: new Date(Date.now() - 200),
    })
  );
});

test("Database editor: owner edits pending letter/report fields, admin edits full record fields", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID, {
    email: ADMIN_EMAIL,
    email_verified: true,
  }).firestore();
  const created = new Date(Date.now() - 10000);

  await assertSucceeds(
    aliceDb.collection("letter_requests").doc("req_edit_01").set({
      userId: ALICE_UID,
      trackingCode: "LTR-2026-8801",
      letterType: "SKU",
      applicantName: "Siti Aminah",
      nik: "3275011234560001",
      rtRw: "RT 002 / RW 001",
      phone: "081298765432",
      purpose: "Bank BJB",
      birthPlaceDate: "Banjar, 14 Mei 1988",
      gender: "Perempuan",
      religion: "Islam",
      maritalStatus: "Kawin",
      occupation: "Wiraswasta",
      address: "Jl. Tentara Pelajar No. 20 RT 002 / RW 001",
      businessField: "Warung Sembako",
      ktpPhotoBase64: "A".repeat(120),
      pengantarPhotoBase64: "B".repeat(120),
      usahaPhotoBase64: "C".repeat(120),
      status: "DIAJUKAN",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Citizen owner can edit extended database fields while DIAJUKAN
  await assertSucceeds(
    aliceDb.collection("letter_requests").doc("req_edit_01").update({
      applicantName: "Siti Aminah Putri",
      businessField: "Warung Sembako & Kuliner",
      purpose: "BRI Unit Mekarsari",
      notes: "Revisi bidang usaha",
      updatedAt: new Date(Date.now() - 900),
    })
  );

  // Non-owner cannot edit
  await assertFails(
    bobDb.collection("letter_requests").doc("req_edit_01").update({
      applicantName: "Pembajak",
      updatedAt: new Date(Date.now() - 800),
    })
  );

  // Admin can edit citizen fields + official letterNumber/signerRole/status
  await assertSucceeds(
    adminDb.collection("letter_requests").doc("req_edit_01").update({
      applicantName: "Siti Aminah Putri, S.E",
      letterNumber: "B/517/099/Kel.Mks/XII/2026",
      signerRole: "LURAH",
      status: "SELESAI",
      updatedAt: new Date(Date.now() - 600),
    })
  );

  await assertSucceeds(
    aliceDb.collection("citizen_reports").doc("rep_edit_01").set({
      userId: ALICE_UID,
      ticketCode: "ADU-2026-9901",
      category: "INFRASTRUKTUR",
      title: "Jalan berlubang dekat pasar",
      location: "Jl. Mekarsari RT 001 / RW 002",
      description: "Lubang cukup dalam dan membahayakan pengendara motor.",
      urgency: "BIASA",
      status: "TERKIRIM",
      createdAt: created,
      updatedAt: created,
    })
  );

  // Owner can edit report fields including category & urgency while TERKIRIM
  await assertSucceeds(
    aliceDb.collection("citizen_reports").doc("rep_edit_01").update({
      category: "PENERANGAN",
      title: "Jalan berlubang dan gelap malam hari",
      urgency: "MENDESAK",
      updatedAt: new Date(Date.now() - 500),
    })
  );

  // Admin can edit report content + status + adminNotes
  await assertSucceeds(
    adminDb.collection("citizen_reports").doc("rep_edit_01").update({
      location: "Jl. Tentara Pelajar RT 001 / RW 002",
      status: "DITINDAKLANJUTI",
      adminNotes: "Tim lapangan sudah meninjau lokasi",
      updatedAt: new Date(Date.now() - 200),
    })
  );
});
