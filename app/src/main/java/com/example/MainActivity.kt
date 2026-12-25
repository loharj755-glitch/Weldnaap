package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Book
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.outlined.Book
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.CameraAlt
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.credentials.CredentialManager
import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.example.auth.signOut
import com.example.data.PreferencesRepository
import com.example.data.WeldNaapRepository
import com.example.model.MeasureSource
import com.example.model.UiState
import com.example.ui.screens.AuthScreen
import com.example.ui.screens.CustomerDetailScreen
import com.example.ui.screens.DiaryListScreen
import com.example.ui.screens.LaserMeasureScreen
import com.example.ui.screens.ToolsHistoryScreen
import com.example.ui.theme.WeldNaapTheme
import com.example.viewmodel.WeldNaapViewModel
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FirebaseFirestore

private enum class AppTab(
    val route: String,
    val labelRes: Int,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    MEASURE("measure", R.string.nav_measure, Icons.Filled.CameraAlt, Icons.Outlined.CameraAlt, "nav_measure"),
    DIARY("diary", R.string.nav_diary, Icons.Filled.Book, Icons.Outlined.Book, "nav_diary"),
    TOOLS("tools", R.string.nav_history, Icons.Filled.Build, Icons.Outlined.Build, "nav_tools")
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            WeldNaapRoot()
        }
    }
}

@Composable
fun WeldNaapRoot() {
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
        WeldNaapTheme(darkTheme = true) {
            AuthScreen(onAuthSuccess = { currentUser = Firebase.auth.currentUser })
        }
    } else {
        key(user.uid) {
            WeldNaapAuthenticatedApp(
                currentUserId = user.uid,
                userDisplayName = user.displayName,
                userEmail = user.email
            )
        }
    }
}

@Composable
private fun WeldNaapAuthenticatedApp(
    currentUserId: String,
    userDisplayName: String?,
    userEmail: String?
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val credentialManager = remember(context) { CredentialManager.create(context) }

    val viewModel: WeldNaapViewModel = viewModel(
        key = currentUserId,
        factory = viewModelFactory {
            initializer {
                val app = checkNotNull(this[APPLICATION_KEY]) {
                    "APPLICATION_KEY missing from CreationExtras"
                }
                val databaseId = app.getString(R.string.firestore_database_id)
                val db = FirebaseFirestore.getInstance(databaseId)
                WeldNaapViewModel(
                    repository = WeldNaapRepository(db),
                    preferencesRepository = PreferencesRepository(app),
                    currentUserId = currentUserId
                )
            }
        }
    )

    val prefs by viewModel.preferences.collectAsStateWithLifecycle()
    val allCustomersState by viewModel.customersState.collectAsStateWithLifecycle()
    val filteredCustomersState by viewModel.filteredCustomers.collectAsStateWithLifecycle()
    val searchQuery by viewModel.searchQuery.collectAsStateWithLifecycle()
    val statusFilter by viewModel.statusFilter.collectAsStateWithLifecycle()
    val selectedCustomerId by viewModel.selectedCustomerId.collectAsStateWithLifecycle()
    val selectedMeasurementsState by viewModel.selectedCustomerMeasurements.collectAsStateWithLifecycle()
    val quickHistoryState by viewModel.quickMeasurementsState.collectAsStateWithLifecycle()
    val measureTargetCustomerId by viewModel.measureTargetCustomerId.collectAsStateWithLifecycle()

    var currentTab by remember { mutableStateOf(AppTab.MEASURE) }
    val snackbarHostState = remember { SnackbarHostState() }

    LaunchedEffect(viewModel) {
        viewModel.userMessage.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val allCustomers = (allCustomersState as? UiState.Success)?.data ?: emptyList()
    val selectedCustomer = remember(allCustomers, selectedCustomerId) {
        allCustomers.firstOrNull { it.id == selectedCustomerId }
    }

    WeldNaapTheme(darkTheme = prefs.darkTheme) {
        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useRail = maxWidth >= 600.dp

            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                contentWindowInsets = WindowInsets.safeDrawing,
                snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
                bottomBar = {
                    if (!useRail && selectedCustomer == null) {
                        NavigationBar(
                            containerColor = MaterialTheme.colorScheme.surface,
                            windowInsets = WindowInsets.navigationBars
                        ) {
                            AppTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationBarItem(
                                    selected = selected,
                                    onClick = { currentTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes)
                                        )
                                    },
                                    label = { Text(stringResource(tab.labelRes)) },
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
                    if (useRail && selectedCustomer == null) {
                        NavigationRail(
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                        ) {
                            AppTab.entries.forEach { tab ->
                                val selected = currentTab == tab
                                NavigationRailItem(
                                    selected = selected,
                                    onClick = { currentTab = tab },
                                    icon = {
                                        Icon(
                                            imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                            contentDescription = stringResource(tab.labelRes)
                                        )
                                    },
                                    label = { Text(stringResource(tab.labelRes)) },
                                    modifier = Modifier.testTag(tab.testTag)
                                )
                            }
                        }
                    }

                    Box(modifier = Modifier.weight(1f)) {
                        if (selectedCustomer != null) {
                            CustomerDetailScreen(
                                customer = selectedCustomer,
                                measurementsState = selectedMeasurementsState,
                                unit = prefs.preferredUnit,
                                onBack = { viewModel.selectCustomer(null) },
                                onMeasureWithCamera = {
                                    viewModel.setMeasureTargetCustomer(selectedCustomer.id)
                                    viewModel.selectCustomer(null)
                                    currentTab = AppTab.MEASURE
                                },
                                onUpdateStatus = { newStatus ->
                                    viewModel.updateCustomer(
                                        customerId = selectedCustomer.id,
                                        status = newStatus
                                    )
                                },
                                onUpdateCustomer = { name, phone, address, jobType, rate, advance, notes ->
                                    viewModel.updateCustomer(
                                        customerId = selectedCustomer.id,
                                        customerName = name,
                                        phone = phone,
                                        address = address,
                                        jobType = jobType,
                                        ratePerSqFt = rate,
                                        advancePaid = advance,
                                        notes = notes
                                    )
                                },
                                onDeleteCustomer = {
                                    viewModel.deleteCustomer(selectedCustomer.id)
                                },
                                onAddMeasurement = { label, wMm, hMm, depthMm, qty, note ->
                                    viewModel.saveMeasurementToCustomer(
                                        customerId = selectedCustomer.id,
                                        label = label,
                                        widthMm = wMm,
                                        heightMm = hMm,
                                        depthMm = depthMm,
                                        quantity = qty,
                                        source = MeasureSource.MANUAL,
                                        note = note
                                    )
                                },
                                onEditMeasurement = { mId, label, wMm, hMm, depthMm, qty, note ->
                                    viewModel.updateMeasurement(
                                        customerId = selectedCustomer.id,
                                        measurementId = mId,
                                        label = label,
                                        widthMm = wMm,
                                        heightMm = hMm,
                                        depthMm = depthMm,
                                        quantity = qty,
                                        note = note
                                    )
                                },
                                onDeleteMeasurement = { mId ->
                                    viewModel.deleteMeasurement(selectedCustomer.id, mId)
                                }
                            )
                        } else {
                            when (currentTab) {
                                AppTab.MEASURE -> LaserMeasureScreen(
                                    unit = prefs.preferredUnit,
                                    cameraHeightCm = prefs.cameraHeightCm,
                                    defaultDistanceCm = prefs.defaultDistanceCm,
                                    customers = allCustomers,
                                    preselectedCustomerId = measureTargetCustomerId,
                                    onSelectUnit = viewModel::setPreferredUnit,
                                    onDistanceChanged = viewModel::setDefaultDistanceCm,
                                    onClearTargetCustomer = { viewModel.setMeasureTargetCustomer(null) },
                                    onSaveToCustomer = { custId, label, wMm, hMm, qty, note ->
                                        viewModel.saveMeasurementToCustomer(
                                            customerId = custId,
                                            label = label,
                                            widthMm = wMm,
                                            heightMm = hMm,
                                            quantity = qty,
                                            source = MeasureSource.LASER_CAM,
                                            note = note,
                                            onSaved = {
                                                viewModel.setMeasureTargetCustomer(null)
                                                viewModel.selectCustomer(custId)
                                                currentTab = AppTab.DIARY
                                            }
                                        )
                                    },
                                    onSaveToNewCustomer = { name, phone, jobType, label, wMm, hMm ->
                                        viewModel.saveNewCustomerWithLaserMeasurement(
                                            customerName = name,
                                            phone = phone,
                                            jobType = jobType,
                                            itemLabel = label,
                                            widthMm = wMm,
                                            heightMm = hMm,
                                            onSaved = { newCustId ->
                                                viewModel.setMeasureTargetCustomer(null)
                                                viewModel.selectCustomer(newCustId)
                                                currentTab = AppTab.DIARY
                                            }
                                        )
                                    },
                                    onSaveQuickLog = { label, wMm, hMm, distCm ->
                                        viewModel.saveQuickMeasurement(label, wMm, hMm, distCm)
                                    }
                                )

                                AppTab.DIARY -> DiaryListScreen(
                                    allCustomersState = allCustomersState,
                                    filteredCustomersState = filteredCustomersState,
                                    searchQuery = searchQuery,
                                    selectedStatus = statusFilter,
                                    onSearchChanged = viewModel::updateSearchQuery,
                                    onStatusSelected = viewModel::selectStatusFilter,
                                    onOpenCustomer = { customer -> viewModel.selectCustomer(customer.id) },
                                    onCreateCustomer = { name, phone, address, jobType, rate, advance, notes ->
                                        viewModel.createCustomer(
                                            name = name,
                                            phone = phone,
                                            address = address,
                                            jobType = jobType,
                                            ratePerSqFt = rate,
                                            advancePaid = advance,
                                            notes = notes
                                        )
                                    }
                                )

                                AppTab.TOOLS -> ToolsHistoryScreen(
                                    preferences = prefs,
                                    quickHistoryState = quickHistoryState,
                                    userDisplayName = userDisplayName,
                                    userEmail = userEmail,
                                    onSelectUnit = viewModel::setPreferredUnit,
                                    onCameraHeightChanged = viewModel::setCameraHeightCm,
                                    onToggleDarkTheme = viewModel::setDarkTheme,
                                    onDeleteQuickMeasurement = viewModel::deleteQuickMeasurement,
                                    onSignOut = {
                                        signOut(credentialManager, scope)
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
