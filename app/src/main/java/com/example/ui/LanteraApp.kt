package com.example.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.outlined.Assignment
import androidx.compose.material.icons.outlined.Campaign
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.Assignment
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.CenterAlignedTopAppBar
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.R
import com.example.data.model.LetterStatus
import com.example.data.model.MekarsariDirectoryData
import com.example.data.model.ReportStatus
import com.example.data.repository.LanteraRepository
import com.example.ui.auth.AuthScreen
import com.example.ui.auth.signOut
import com.example.ui.screens.BerandaScreen
import com.example.ui.screens.LayananSuratScreen
import com.example.ui.screens.PengaduanScreen
import com.example.ui.screens.PetugasScreen
import com.example.ui.screens.ProfilScreen
import com.example.ui.screens.RiwayatScreen
import com.example.ui.viewmodel.ActionFeedback
import com.example.ui.viewmodel.LanteraViewModel
import com.example.ui.viewmodel.UiState
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.launch

enum class LanteraTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    BERANDA("Beranda", Icons.Rounded.Home, Icons.Outlined.Home, "tab_beranda"),
    SURAT("Surat", Icons.Rounded.Assignment, Icons.Outlined.Assignment, "tab_surat"),
    PENGADUAN("Pengaduan", Icons.Rounded.Campaign, Icons.Outlined.Campaign, "tab_pengaduan"),
    RIWAYAT("Riwayat", Icons.Rounded.History, Icons.Outlined.History, "tab_riwayat"),
    PROFIL("Profil", Icons.Rounded.Person, Icons.Outlined.Person, "tab_profil")
}

@Composable
fun LanteraAppRoot() {
    var currentUser by remember { mutableStateOf(Firebase.auth.currentUser) }

    DisposableEffect(Unit) {
        val listener = FirebaseAuth.AuthStateListener { auth ->
            currentUser = auth.currentUser
        }
        Firebase.auth.addAuthStateListener(listener)
        onDispose { Firebase.auth.removeAuthStateListener(listener) }
    }

    val user = currentUser
    if (user == null) {
        AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
    } else {
        key(user.uid) {
            LanteraAuthenticatedShell(user = user)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LanteraAuthenticatedShell(user: FirebaseUser) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }
    val isStaffAccount = user.email?.equals(MekarsariDirectoryData.OFFICE_EMAIL, ignoreCase = true) == true &&
        user.isEmailVerified

    val viewModel: LanteraViewModel = viewModel(
        key = "${user.uid}_$isStaffAccount",
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                LanteraViewModel(
                    repository = LanteraRepository(db),
                    currentUserId = user.uid,
                    isAdmin = isStaffAccount
                )
            }
        }
    )

    val profileState by viewModel.profileState.collectAsStateWithLifecycle()
    val letterRequestsState by viewModel.letterRequestsState.collectAsStateWithLifecycle()
    val citizenReportsState by viewModel.citizenReportsState.collectAsStateWithLifecycle()
    val allLetterRequestsState by viewModel.allLetterRequestsState.collectAsStateWithLifecycle()
    val allCitizenReportsState by viewModel.allCitizenReportsState.collectAsStateWithLifecycle()
    val isSubmitting by viewModel.isSubmitting.collectAsStateWithLifecycle()

    val pendingStaffCount = if (isStaffAccount) {
        val allLetters = (allLetterRequestsState as? UiState.Success)?.data.orEmpty()
        val allReports = (allCitizenReportsState as? UiState.Success)?.data.orEmpty()
        allLetters.count {
            it.status == LetterStatus.DIAJUKAN.name || it.status == LetterStatus.DIPROSES.name
        } + allReports.count {
            it.status == ReportStatus.TERKIRIM.name || it.status == ReportStatus.DITINDAKLANJUTI.name
        }
    } else {
        0
    }

    var currentTab by rememberSaveable { mutableStateOf(LanteraTab.BERANDA) }
    var showStaffDesk by rememberSaveable(user.uid) { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.feedback.collect { event ->
            val msg = when (event) {
                is ActionFeedback.Success -> event.message
                is ActionFeedback.Error -> event.message
            }
            snackbarHostState.showSnackbar(msg)
        }
    }

    BackHandler(enabled = showStaffDesk) {
        showStaffDesk = false
    }

    BackHandler(enabled = !showStaffDesk && currentTab != LanteraTab.BERANDA) {
        currentTab = LanteraTab.BERANDA
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        Scaffold(
            contentWindowInsets = WindowInsets.safeDrawing,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                CenterAlignedTopAppBar(
                    title = {
                        Text(
                            text = if (showStaffDesk && isStaffAccount) {
                                "Loket Petugas"
                            } else {
                                when (currentTab) {
                                    LanteraTab.BERANDA -> "LANTERA Mekarsari"
                                    LanteraTab.SURAT -> "Layanan Surat"
                                    LanteraTab.PENGADUAN -> "Pengaduan Warga"
                                    LanteraTab.RIWAYAT -> "Riwayat & Lacak"
                                    LanteraTab.PROFIL -> "Profil & Info Desa"
                                }
                            },
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold
                        )
                    },
                    navigationIcon = {
                        if (showStaffDesk && isStaffAccount) {
                            IconButton(
                                onClick = { showStaffDesk = false },
                                modifier = Modifier.testTag("staff_back_button")
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                    contentDescription = "Kembali ke Beranda"
                                )
                            }
                        }
                    },
                    actions = {
                        if (isStaffAccount && !showStaffDesk) {
                            IconButton(
                                onClick = { showStaffDesk = true },
                                modifier = Modifier.testTag("topbar_staff_button")
                            ) {
                                BadgedBox(
                                    badge = {
                                        if (pendingStaffCount > 0) {
                                            Badge {
                                                Text(
                                                    text = if (pendingStaffCount > 99) "99+" else pendingStaffCount.toString()
                                                )
                                            }
                                        }
                                    }
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AdminPanelSettings,
                                        contentDescription = "Buka Loket Petugas",
                                        tint = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                    },
                    colors = TopAppBarDefaults.centerAlignedTopAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground
                    )
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar {
                        LanteraTab.entries.forEach { tab ->
                            val selected = !showStaffDesk && currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = {
                                    showStaffDesk = false
                                    currentTab = tab
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                    }
                }
            }
        ) { innerPadding ->
            Row(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
            ) {
                if (useRail) {
                    NavigationRail(modifier = Modifier.fillMaxHeight()) {
                        Spacer(modifier = Modifier.weight(0.1f))
                        LanteraTab.entries.forEach { tab ->
                            val selected = !showStaffDesk && currentTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = {
                                    showStaffDesk = false
                                    currentTab = tab
                                },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.label
                                    )
                                },
                                label = { Text(tab.label) },
                                modifier = Modifier.testTag(tab.testTag)
                            )
                        }
                        Spacer(modifier = Modifier.weight(1f))
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                }

                Box(modifier = Modifier.weight(1f)) {
                    if (showStaffDesk && isStaffAccount) {
                        PetugasScreen(
                            staffEmail = user.email ?: MekarsariDirectoryData.OFFICE_EMAIL,
                            allLetterRequestsState = allLetterRequestsState,
                            allCitizenReportsState = allCitizenReportsState,
                            isSubmitting = isSubmitting,
                            onProcessLetter = viewModel::processLetterRequest,
                            onProcessReport = viewModel::processCitizenReport,
                            onSaveSigningMetadata = viewModel::saveLetterSigningMetadata,
                            onCopiedMessage = { message ->
                                scope.launch { snackbarHostState.showSnackbar(message) }
                            }
                        )
                    } else {
                        when (currentTab) {
                            LanteraTab.BERANDA -> BerandaScreen(
                                userName = user.displayName ?: "",
                                letterRequestsState = letterRequestsState,
                                citizenReportsState = citizenReportsState,
                                isStaffAccount = isStaffAccount,
                                pendingStaffCount = pendingStaffCount,
                                onOpenStaffDesk = { showStaffDesk = true },
                                onNavigateToLetters = { currentTab = LanteraTab.SURAT },
                                onNavigateToReports = { currentTab = LanteraTab.PENGADUAN },
                                onNavigateToHistory = { currentTab = LanteraTab.RIWAYAT },
                                onNavigateToProfile = { currentTab = LanteraTab.PROFIL }
                            )
                        LanteraTab.SURAT -> LayananSuratScreen(
                            defaultUserName = user.displayName ?: "",
                            profileState = profileState,
                            isSubmitting = isSubmitting,
                            onSubmitLetter = viewModel::submitLetterRequest,
                            onNavigateToHistory = { currentTab = LanteraTab.RIWAYAT }
                        )
                        LanteraTab.PENGADUAN -> PengaduanScreen(
                            isSubmitting = isSubmitting,
                            onSubmitReport = viewModel::submitCitizenReport,
                            onNavigateToHistory = { currentTab = LanteraTab.RIWAYAT }
                        )
                        LanteraTab.RIWAYAT -> RiwayatScreen(
                            letterRequestsState = letterRequestsState,
                            citizenReportsState = citizenReportsState,
                            isSubmitting = isSubmitting,
                            onUpdateLetter = viewModel::updateLetterRequest,
                            onCancelLetter = viewModel::cancelLetterRequest,
                            onDeleteLetter = viewModel::deleteLetterRequest,
                            onCancelReport = viewModel::cancelCitizenReport,
                            onDeleteReport = viewModel::deleteCitizenReport,
                            onNavigateToLetters = { currentTab = LanteraTab.SURAT },
                            onNavigateToReports = { currentTab = LanteraTab.PENGADUAN }
                        )
                        LanteraTab.PROFIL -> ProfilScreen(
                            userName = user.displayName ?: "",
                            userEmail = user.email ?: "",
                            userPhotoUrl = user.photoUrl?.toString(),
                            profileState = profileState,
                            isSubmitting = isSubmitting,
                            onSaveProfile = { name, nik, rtRw, addr, phone, hasExisting ->
                                viewModel.saveCitizenProfile(name, nik, rtRw, addr, phone, hasExisting)
                            },
                            onCopiedMessage = { message ->
                                scope.launch { snackbarHostState.showSnackbar(message) }
                            },
                            onSignOutClick = {
                                signOut(credentialManager = credentialManager, scope = scope)
                            }
                        )
                    }
                    }
                }
            }
        }
    }
}
