package com.example.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.rounded.Notifications
import androidx.compose.material.icons.rounded.NotificationsActive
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.LocalLifecycleOwner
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
import com.example.ui.components.ActivityNotificationSheet
import com.example.ui.components.DatabaseManagerSheet
import com.example.ui.components.DatabaseSectionTab
import com.example.ui.components.FloatingActivityPopupBanner
import com.example.ui.screens.BerandaScreen
import com.example.ui.screens.LayananSuratScreen
import com.example.ui.screens.PengaduanScreen
import com.example.ui.screens.PetugasScreen
import com.example.ui.screens.ProfilScreen
import com.example.ui.screens.RiwayatScreen
import com.example.ui.viewmodel.ActionFeedback
import com.example.ui.viewmodel.LanteraViewModel
import com.example.ui.viewmodel.UiState
import com.example.util.ActivityCategory
import com.example.util.ActivityNotificationItem
import com.example.util.LanteraNotificationHelper
import com.example.util.NotificationNavigationTarget
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.FirebaseUser
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.delay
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
fun LanteraAppRoot(
    notificationNavigationTarget: NotificationNavigationTarget? = null,
    onConsumeNotificationNavigation: () -> Unit = {}
) {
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
            LanteraAuthenticatedShell(
                user = user,
                notificationNavigationTarget = notificationNavigationTarget,
                onConsumeNotificationNavigation = onConsumeNotificationNavigation
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LanteraAuthenticatedShell(
    user: FirebaseUser,
    notificationNavigationTarget: NotificationNavigationTarget?,
    onConsumeNotificationNavigation: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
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
    val notificationHistory by viewModel.notificationHistory.collectAsStateWithLifecycle()

    val unreadNotificationCount = notificationHistory.count { !it.isRead }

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
    var showNotificationSheet by remember { mutableStateOf(false) }
    var databaseManagerTab by remember { mutableStateOf<DatabaseSectionTab?>(null) }
    var activeFloatingPopup by remember { mutableStateOf<ActivityNotificationItem?>(null) }

    var floatingNotificationsEnabled by remember {
        mutableStateOf(LanteraNotificationHelper.isFloatingNotificationsEnabled(context))
    }
    var hasSystemNotificationPermission by remember {
        mutableStateOf(LanteraNotificationHelper.hasNotificationPermission(context))
    }
    var requestedNotificationPermissionOnce by rememberSaveable(user.uid) {
        mutableStateOf(false)
    }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasSystemNotificationPermission = granted && LanteraNotificationHelper.hasNotificationPermission(context)
        if (granted) {
            viewModel.pushExternalActivityNotification(
                title = "Notifikasi Mengambang Aktif",
                message = "Setiap aktivitas surat & pengaduan akan muncul sebagai jendela pop-up di HP Anda.",
                category = ActivityCategory.UMUM,
                targetTabName = currentTab.name
            )
        }
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasSystemNotificationPermission = LanteraNotificationHelper.hasNotificationPermission(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(user.uid) {
        LanteraNotificationHelper.ensureNotificationChannel(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !LanteraNotificationHelper.hasNotificationPermission(context) &&
            !requestedNotificationPermissionOnce
        ) {
            requestedNotificationPermissionOnce = true
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(notificationNavigationTarget?.eventKey) {
        val target = notificationNavigationTarget ?: return@LaunchedEffect
        if (target.openStaffDesk && isStaffAccount) {
            showStaffDesk = true
        } else {
            val matchedTab = target.targetTabName?.let { name ->
                LanteraTab.entries.firstOrNull { it.name == name }
            }
            if (matchedTab != null) {
                showStaffDesk = false
                currentTab = matchedTab
            }
        }
        onConsumeNotificationNavigation()
    }

    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.activityNotifications.collect { item ->
            if (floatingNotificationsEnabled) {
                activeFloatingPopup = item
                LanteraNotificationHelper.showHeadsUpNotification(context, item)
            }
        }
    }

    LaunchedEffect(activeFloatingPopup?.id) {
        if (activeFloatingPopup != null) {
            delay(4600L)
            activeFloatingPopup = null
        }
    }

    LaunchedEffect(viewModel) {
        viewModel.feedback.collect { event ->
            if (!floatingNotificationsEnabled) {
                val msg = when (event) {
                    is ActionFeedback.Success -> event.message
                    is ActionFeedback.Error -> event.message
                }
                snackbarHostState.showSnackbar(msg)
            }
        }
    }

    fun navigateFromNotification(item: ActivityNotificationItem) {
        viewModel.markNotificationRead(item.id)
        if (item.openStaffDesk && isStaffAccount) {
            showStaffDesk = true
        } else {
            val matchedTab = item.targetTabName?.let { name ->
                LanteraTab.entries.firstOrNull { it.name == name }
            }
            if (matchedTab != null) {
                showStaffDesk = false
                currentTab = matchedTab
            }
        }
    }

    BackHandler(enabled = databaseManagerTab != null) {
        databaseManagerTab = null
    }

    BackHandler(enabled = databaseManagerTab == null && showStaffDesk) {
        showStaffDesk = false
    }

    BackHandler(enabled = databaseManagerTab == null && !showStaffDesk && currentTab != LanteraTab.BERANDA) {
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
                                    LanteraTab.PROFIL -> "Profil & Pengaturan"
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
                        IconButton(
                            onClick = { showNotificationSheet = true },
                            modifier = Modifier.testTag("topbar_notifications_button")
                        ) {
                            BadgedBox(
                                badge = {
                                    if (unreadNotificationCount > 0) {
                                        Badge {
                                            Text(
                                                text = if (unreadNotificationCount > 99) "99+" else unreadNotificationCount.toString()
                                            )
                                        }
                                    }
                                }
                            ) {
                                Icon(
                                    imageVector = if (unreadNotificationCount > 0) {
                                        Icons.Rounded.NotificationsActive
                                    } else {
                                        Icons.Rounded.Notifications
                                    },
                                    contentDescription = "Pusat Notifikasi Aktivitas",
                                    tint = if (unreadNotificationCount > 0) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }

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
                                viewModel.pushExternalActivityNotification(
                                    title = "Aktivitas Loket Petugas",
                                    message = message,
                                    category = ActivityCategory.PETUGAS,
                                    openStaffDesk = true
                                )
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
                                onNavigateToProfile = { currentTab = LanteraTab.PROFIL },
                                onNotifyActivity = { title, message ->
                                    viewModel.pushExternalActivityNotification(
                                        title = title,
                                        message = message,
                                        category = ActivityCategory.UMUM,
                                        targetTabName = LanteraTab.BERANDA.name
                                    )
                                }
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
                            LanteraTab.PROFIL -> {
                                val dbLettersCount = ((if (isStaffAccount) allLetterRequestsState else letterRequestsState) as? UiState.Success)?.data?.size ?: 0
                                val dbReportsCount = ((if (isStaffAccount) allCitizenReportsState else citizenReportsState) as? UiState.Success)?.data?.size ?: 0
                                ProfilScreen(
                                    userName = user.displayName ?: "",
                                    userEmail = user.email ?: "",
                                    userPhotoUrl = user.photoUrl?.toString(),
                                    profileState = profileState,
                                    isSubmitting = isSubmitting,
                                    floatingNotificationsEnabled = floatingNotificationsEnabled,
                                    hasSystemNotificationPermission = hasSystemNotificationPermission,
                                    lettersCount = dbLettersCount,
                                    reportsCount = dbReportsCount,
                                    isStaffAccount = isStaffAccount,
                                    onOpenDatabaseManager = { tab -> databaseManagerTab = tab },
                                    onToggleFloatingNotifications = { enabled ->
                                        floatingNotificationsEnabled = enabled
                                        LanteraNotificationHelper.setFloatingNotificationsEnabled(context, enabled)
                                        if (enabled && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                                            !LanteraNotificationHelper.hasNotificationPermission(context)
                                        ) {
                                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        } else if (enabled) {
                                            viewModel.pushExternalActivityNotification(
                                                title = "Notifikasi Mengambang Diaktifkan",
                                                message = "Pop-up aktivitas akan muncul untuk setiap pengajuan dan pembaruan status.",
                                                category = ActivityCategory.UMUM,
                                                targetTabName = LanteraTab.PROFIL.name
                                            )
                                        }
                                    },
                                    onRequestSystemNotificationPermission = {
                                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                        } else {
                                            LanteraNotificationHelper.openNotificationSettings(context)
                                        }
                                    },
                                    onOpenSystemNotificationSettings = {
                                        LanteraNotificationHelper.openNotificationSettings(context)
                                    },
                                    onTestFloatingNotification = {
                                        if (!floatingNotificationsEnabled) {
                                            floatingNotificationsEnabled = true
                                            LanteraNotificationHelper.setFloatingNotificationsEnabled(context, true)
                                        }
                                        viewModel.pushExternalActivityNotification(
                                            title = "Uji Notifikasi Mengambang",
                                            message = "Notifikasi pop-up LANTERA Kelurahan Mekarsari siap memberi kabar setiap aktivitas Anda.",
                                            category = ActivityCategory.UMUM,
                                            targetTabName = LanteraTab.RIWAYAT.name
                                        )
                                    },
                                    onSaveProfile = { name, nik, rtRw, addr, phone, hasExisting ->
                                        viewModel.saveCitizenProfile(name, nik, rtRw, addr, phone, hasExisting)
                                    },
                                    onCopiedMessage = { message ->
                                        viewModel.pushExternalActivityNotification(
                                            title = "Kontak Kelurahan Disalin",
                                            message = message,
                                            category = ActivityCategory.UMUM,
                                            targetTabName = LanteraTab.PROFIL.name
                                        )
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

        FloatingActivityPopupBanner(
            notification = activeFloatingPopup,
            onClick = { item ->
                activeFloatingPopup = null
                navigateFromNotification(item)
            },
            onDismiss = { activeFloatingPopup = null },
            modifier = Modifier.align(Alignment.TopCenter)
        )
    }

    if (showNotificationSheet) {
        ActivityNotificationSheet(
            notifications = notificationHistory,
            onNotificationClick = { item ->
                showNotificationSheet = false
                navigateFromNotification(item)
            },
            onMarkAllRead = { viewModel.markAllNotificationsRead() },
            onClearAll = { viewModel.clearNotificationHistory() },
            onDismiss = { showNotificationSheet = false }
        )
    }

    databaseManagerTab?.let { startTab ->
        DatabaseManagerSheet(
            initialTab = startTab,
            userName = user.displayName ?: "",
            userEmail = user.email ?: "",
            isStaffAccount = isStaffAccount,
            profileState = profileState,
            lettersState = if (isStaffAccount) allLetterRequestsState else letterRequestsState,
            reportsState = if (isStaffAccount) allCitizenReportsState else citizenReportsState,
            isSubmitting = isSubmitting,
            onUpdateLetterRecord = viewModel::updateLetterDatabaseRecord,
            onDeleteLetterRecord = viewModel::deleteLetterRequest,
            onUpdateReportRecord = viewModel::updateCitizenReportDatabaseRecord,
            onDeleteReportRecord = viewModel::deleteCitizenReport,
            onSaveProfile = { name, nik, rtRw, addr, phone, hasExisting, onSuccess ->
                viewModel.saveCitizenProfile(
                    fullName = name,
                    nik = nik,
                    rtRw = rtRw,
                    address = addr,
                    phone = phone,
                    hasExistingProfile = hasExisting,
                    onSuccess = onSuccess
                )
            },
            onNotifyActivity = { title, message, isError ->
                viewModel.pushExternalActivityNotification(
                    title = title,
                    message = message,
                    category = ActivityCategory.UMUM,
                    targetTabName = LanteraTab.PROFIL.name,
                    isError = isError
                )
            },
            onDismiss = { databaseManagerTab = null }
        )
    }
}
