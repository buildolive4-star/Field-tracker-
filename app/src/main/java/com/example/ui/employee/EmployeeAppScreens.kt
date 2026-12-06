package com.example.ui.employee

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.AddAPhoto
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.BatterySaver
import androidx.compose.material.icons.filled.Business
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Coffee
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.outlined.Business
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.PlayArrow
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.example.R
import com.example.data.model.CustomerVisit
import com.example.data.model.DutyStatus
import com.example.data.model.VisitStatus
import com.example.data.model.WorkspaceMode
import com.example.ui.components.EmployeeAvatarBadge
import com.example.ui.components.EmptyFeatureState
import com.example.ui.components.InteractiveFleetMap
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.Amber100
import com.example.ui.theme.Amber600
import com.example.ui.theme.Amber900
import com.example.ui.theme.Cobalt600
import com.example.ui.theme.Coral100
import com.example.ui.theme.Coral600
import com.example.ui.theme.Coral900
import com.example.ui.theme.Cyan400
import com.example.ui.theme.Emerald100
import com.example.ui.theme.Emerald600
import com.example.ui.theme.Emerald900
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.Navy800
import com.example.ui.theme.Navy900
import com.example.ui.theme.PureWhite
import com.example.util.GeoAndTimeUtils
import com.example.viewmodel.FieldPulseUiState
import com.example.viewmodel.FieldPulseViewModel
import java.util.Locale

private enum class EmployeeTab(val label: String) {
    DUTY("Duty Hub"),
    VISITS("Visits"),
    TIMELINE("Timeline"),
    PROFILE("Profile")
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EmployeeAppScaffold(
    state: FieldPulseUiState,
    viewModel: FieldPulseViewModel,
    onSignOut: () -> Unit
) {
    var selectedTab by remember { mutableStateOf(EmployeeTab.DUTY) }
    var showCoAdminUnlockDialog by remember { mutableStateOf(false) }
    val snackbarHostState = remember { SnackbarHostState() }

    if (showCoAdminUnlockDialog) {
        CoAdminPasswordUnlockDialog(
            email = state.userAccount?.email ?: "",
            viewModel = viewModel,
            onDismiss = { showCoAdminUnlockDialog = false }
        )
    }

    BackHandler(enabled = selectedTab != EmployeeTab.DUTY) {
        selectedTab = EmployeeTab.DUTY
    }

    LaunchedEffect(state.statusBanner, state.errorMessage) {
        val msg = state.errorMessage ?: state.statusBanner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Navy900,
                    titleContentColor = PureWhite,
                    actionIconContentColor = PureWhite
                ),
                title = {
                    Column {
                        Text(
                            text = "FieldPulse Employee",
                            style = MaterialTheme.typography.titleMedium,
                            color = PureWhite
                        )
                        Text(
                            text = state.userAccount?.orgName ?: "Field Force",
                            style = MaterialTheme.typography.bodySmall,
                            color = PureWhite.copy(alpha = 0.78f)
                        )
                    }
                },
                actions = {
                    if (state.isOrgOwner) {
                        FilledTonalButton(
                            onClick = { viewModel.switchMode(WorkspaceMode.ADMIN) },
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .testTag("switch_to_admin_button")
                        ) {
                            Icon(
                                Icons.Default.AdminPanelSettings,
                                contentDescription = "Admin View",
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text("Admin", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        }
                    } else if (state.hasPendingCoAdminInvite) {
                        Button(
                            onClick = { showCoAdminUnlockDialog = true },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = Cyan400,
                                contentColor = Navy900
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .testTag("topbar_coadmin_login_button")
                        ) {
                            Icon(
                                Icons.Default.Key,
                                contentDescription = "Co-Admin Login",
                                modifier = Modifier.size(15.dp)
                            )
                            Spacer(Modifier.width(4.dp))
                            Text("Co-Admin", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            )
        },
        bottomBar = {
            NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                NavigationBarItem(
                    selected = selectedTab == EmployeeTab.DUTY,
                    onClick = { selectedTab = EmployeeTab.DUTY },
                    icon = {
                        Icon(
                            if (selectedTab == EmployeeTab.DUTY) Icons.Filled.PlayArrow else Icons.Outlined.PlayArrow,
                            contentDescription = "Duty Hub"
                        )
                    },
                    label = { Text("Duty Hub") },
                    modifier = Modifier.testTag("emp_tab_duty")
                )
                NavigationBarItem(
                    selected = selectedTab == EmployeeTab.VISITS,
                    onClick = { selectedTab = EmployeeTab.VISITS },
                    icon = {
                        Icon(
                            if (selectedTab == EmployeeTab.VISITS) Icons.Filled.Business else Icons.Outlined.Business,
                            contentDescription = "Visits"
                        )
                    },
                    label = { Text("Visits") },
                    modifier = Modifier.testTag("emp_tab_visits")
                )
                NavigationBarItem(
                    selected = selectedTab == EmployeeTab.TIMELINE,
                    onClick = { selectedTab = EmployeeTab.TIMELINE },
                    icon = {
                        Icon(
                            if (selectedTab == EmployeeTab.TIMELINE) Icons.Filled.Timeline else Icons.Outlined.Timeline,
                            contentDescription = "Timeline"
                        )
                    },
                    label = { Text("Timeline") },
                    modifier = Modifier.testTag("emp_tab_timeline")
                )
                NavigationBarItem(
                    selected = selectedTab == EmployeeTab.PROFILE,
                    onClick = { selectedTab = EmployeeTab.PROFILE },
                    icon = {
                        Icon(
                            if (selectedTab == EmployeeTab.PROFILE) Icons.Filled.Person else Icons.Outlined.Person,
                            contentDescription = "Profile"
                        )
                    },
                    label = { Text("Profile") },
                    modifier = Modifier.testTag("emp_tab_profile")
                )
            }
        }
    ) { innerPadding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .background(MaterialTheme.colorScheme.background)
        ) {
            when (selectedTab) {
                EmployeeTab.DUTY -> EmployeeDutyHubScreen(state, viewModel)
                EmployeeTab.VISITS -> EmployeeVisitsScreen(state, viewModel)
                EmployeeTab.TIMELINE -> EmployeeDailyTimelineScreen(state)
                EmployeeTab.PROFILE -> EmployeeProfileScreen(state, viewModel, onSignOut)
            }
        }
    }
}

@Composable
private fun EmployeeDutyHubScreen(
    state: FieldPulseUiState,
    viewModel: FieldPulseViewModel
) {
    val context = LocalContext.current
    val emp = state.myEmployee
    val activeAtt = state.activeAttendance
    val activeBreak = state.activeBreak
    val isOnDuty = activeAtt != null
    val isOnBreak = activeBreak != null

    var showConsentDialog by remember { mutableStateOf(false) }
    var showBreakDialog by remember { mutableStateOf(false) }
    var breakReason by remember { mutableStateOf("Lunch Break") }

    val requiredPermissions = remember {
        buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val locGranted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (locGranted) {
            viewModel.startDuty()
        }
    }

    fun requestStartDutyFlow() {
        val consentGiven = state.userAccount?.locationConsentGiven == true
        if (!consentGiven) {
            showConsentDialog = true
            return
        }
        val fineOk = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarseOk = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!fineOk && !coarseOk) {
            permissionLauncher.launch(requiredPermissions)
        } else {
            viewModel.startDuty()
        }
    }

    if (showConsentDialog) {
        AlertDialog(
            onDismissRequest = { showConsentDialog = false },
            icon = { Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = Emerald600) },
            title = { Text(stringResource(R.string.consent_title)) },
            text = { Text(stringResource(R.string.consent_body)) },
            confirmButton = {
                Button(
                    onClick = {
                        showConsentDialog = false
                        viewModel.grantLocationConsent()
                        permissionLauncher.launch(requiredPermissions)
                    },
                    modifier = Modifier.testTag("consent_accept_button")
                ) {
                    Text(stringResource(R.string.consent_accept))
                }
            },
            dismissButton = {
                TextButton(onClick = { showConsentDialog = false }) { Text("Not Now") }
            }
        )
    }

    if (showBreakDialog) {
        AlertDialog(
            onDismissRequest = { showBreakDialog = false },
            title = { Text("Start Break") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Select or enter break reason:", style = MaterialTheme.typography.bodyMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("Lunch", "Tea", "Fuel", "Rest").forEach { preset ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (breakReason == "$preset Break") Navy900 else MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.clickable { breakReason = "$preset Break" }
                            ) {
                                Text(
                                    text = preset,
                                    color = if (breakReason == "$preset Break") PureWhite else MaterialTheme.colorScheme.onSurface,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = breakReason,
                        onValueChange = { breakReason = it },
                        label = { Text("Reason") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showBreakDialog = false
                        viewModel.startBreak(breakReason)
                    },
                    modifier = Modifier.testTag("confirm_start_break_button")
                ) { Text("Start Break") }
            },
            dismissButton = {
                TextButton(onClick = { showBreakDialog = false }) { Text("Cancel") }
            }
        )
    }

    val today = GeoAndTimeUtils.todayDateKey()
    val myBreaksToday = state.breaks.filter { it.employeeId == emp?.id && it.dateKey == today }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // 1. Transparent Live Tracking & Connectivity Status Strip
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isOnDuty) Emerald100 else MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            Icons.Default.GpsFixed,
                            contentDescription = "GPS Signal",
                            tint = if (isOnDuty) Emerald600 else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (isOnDuty) state.gpsSignalStatus else "GPS Off (Not on Duty)",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isOnDuty) Emerald900 else MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1
                        )
                    }
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (state.isNetworkOnline) Cobalt600.copy(alpha = 0.12f) else Coral100,
                    modifier = Modifier.clickable(enabled = state.pendingOfflineCount > 0) {
                        viewModel.syncPendingLocations()
                    }
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Icon(
                            if (state.isNetworkOnline) Icons.Default.CloudDone else Icons.Default.CloudOff,
                            contentDescription = "Network Sync",
                            tint = if (state.isNetworkOnline) Cobalt600 else Coral600,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(5.dp))
                        Text(
                            text = when {
                                state.pendingOfflineCount > 0 -> "Sync (${state.pendingOfflineCount})"
                                state.isNetworkOnline -> "Live Sync"
                                else -> "Offline"
                            },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (state.isNetworkOnline) Navy900 else Coral900
                        )
                    }
                }
            }
        }

        // 2. Primary Duty Control Card (Navy Gradient)
        item {
            Card(
                shape = RoundedCornerShape(22.dp),
                colors = CardDefaults.cardColors(containerColor = Navy900),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Brush.linearGradient(listOf(Navy900, Navy800)))
                        .padding(20.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column {
                            Text(
                                text = emp?.fullName ?: state.userAccount?.displayName ?: "Field Employee",
                                style = MaterialTheme.typography.titleLarge,
                                color = PureWhite
                            )
                            Text(
                                text = "${emp?.employeeCode ?: "EMP"} · Shift ${emp?.shiftStart ?: "09:00"} - ${emp?.shiftEnd ?: "18:00"}",
                                style = MaterialTheme.typography.bodySmall,
                                color = PureWhite.copy(alpha = 0.78f)
                            )
                        }
                        StatusPill(
                            label = when {
                                isOnBreak -> "ON BREAK"
                                isOnDuty -> "ON DUTY"
                                else -> "OFF DUTY"
                            },
                            tone = when {
                                isOnBreak -> "ON_BREAK"
                                isOnDuty -> "ON_DUTY"
                                else -> "OFF_DUTY"
                            }
                        )
                    }

                    Spacer(Modifier.height(18.dp))

                    // Live Elapsed Working Timer
                    Text(
                        text = if (isOnDuty) "ACTIVE DUTY DURATION" else "READY TO START SHIFT",
                        style = MaterialTheme.typography.labelSmall,
                        color = Cyan400
                    )
                    Text(
                        text = GeoAndTimeUtils.formatElapsedSeconds(state.dutyElapsedSeconds),
                        fontFamily = JetBrainsMono,
                        fontWeight = FontWeight.Bold,
                        fontSize = 36.sp,
                        color = PureWhite
                    )
                    if (state.latestFix != null) {
                        Text(
                            text = "GPS: ${GeoAndTimeUtils.formatCoord(state.latestFix.latitude, state.latestFix.longitude)} · Acc ±${state.latestFix.accuracyMeters.toInt()}m",
                            style = MaterialTheme.typography.labelSmall,
                            color = PureWhite.copy(alpha = 0.8f)
                        )
                    }

                    Spacer(Modifier.height(18.dp))

                    // START DUTY / END DUTY Primary Button
                    Button(
                        onClick = { if (isOnDuty) viewModel.endDuty() else requestStartDutyFlow() },
                        shape = RoundedCornerShape(14.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isOnDuty) Coral600 else Emerald600,
                            contentColor = PureWhite
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(54.dp)
                            .testTag(if (isOnDuty) "end_duty_button" else "start_duty_button")
                    ) {
                        Icon(
                            imageVector = if (isOnDuty) Icons.Default.Stop else Icons.Default.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = if (isOnDuty) "END DUTY & GENERATE SUMMARY" else "START DUTY & LIVE GPS",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )
                    }

                    if (isOnDuty) {
                        Spacer(Modifier.height(10.dp))
                        OutlinedButton(
                            onClick = { if (isOnBreak) viewModel.endBreak() else showBreakDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = PureWhite),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag(if (isOnBreak) "end_break_button" else "start_break_button")
                        ) {
                            Icon(Icons.Default.Coffee, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(if (isOnBreak) "End Break (${activeBreak?.reason})" else "Take Break")
                        }
                    }
                }
            }
        }

        // 3. Today's Field Telemetry Summary
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                MiniStatTile(
                    label = "Distance",
                    value = "${String.format(Locale.US, "%.1f", emp?.todayDistanceKm ?: 0.0)} km",
                    modifier = Modifier.weight(1f)
                )
                MiniStatTile(
                    label = "Visits",
                    value = "${emp?.todayVisitsCount ?: 0}",
                    modifier = Modifier.weight(1f)
                )
                MiniStatTile(
                    label = "Stops",
                    value = "${emp?.todayStopsCount ?: 0}",
                    modifier = Modifier.weight(1f)
                )
                MiniStatTile(
                    label = "Score",
                    value = "${emp?.performanceScore ?: 0}",
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // 4. Battery-Efficient Tracking Control
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp)
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.BatterySaver, contentDescription = null, tint = Emerald600)
                        Spacer(Modifier.width(12.dp))
                        Column {
                            Text("Battery-Efficient GPS Mode", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "Interval: ${state.userAccount?.gpsIntervalSeconds ?: 15}s · Balanced power accuracy",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    Switch(
                        checked = state.batterySaverTracking,
                        onCheckedChange = { viewModel.toggleBatterySaver(it) },
                        modifier = Modifier.testTag("battery_saver_switch")
                    )
                }
            }
        }

        // 5. Today's Break History
        item {
            SectionHeader(
                title = "Break History",
                subtitle = "Total break today: ${activeAtt?.breakMinutes ?: myBreaksToday.sumOf { it.durationMinutes }} min"
            )
        }
        if (myBreaksToday.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                ) {
                    Text(
                        text = "No breaks logged today. Tap 'Take Break' during active duty to pause working hours.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(myBreaksToday, key = { it.id }) { brk ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp)
                    ) {
                        Column {
                            Text(brk.reason, style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${GeoAndTimeUtils.formatTime(brk.startMillis)} → ${if (brk.active) "Ongoing" else GeoAndTimeUtils.formatTime(brk.endMillis)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        StatusPill(
                            label = if (brk.active) "ACTIVE" else "${brk.durationMinutes} min",
                            tone = if (brk.active) "ON_BREAK" else "COMPLETED"
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniStatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp, horizontal = 6.dp)
        ) {
            Text(
                text = value,
                fontFamily = JetBrainsMono,
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp,
                color = Navy900
            )
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun EmployeeVisitsScreen(
    state: FieldPulseUiState,
    viewModel: FieldPulseViewModel
) {
    val context = LocalContext.current
    val emp = state.myEmployee
    val activeVisit = state.activeVisit
    val myVisits = state.customerVisits.filter { it.employeeId == emp?.id }

    var showCheckInDialog by remember { mutableStateOf(false) }
    var customerName by remember { mutableStateOf("") }
    var customerAddress by remember { mutableStateOf("") }
    var visitNotes by remember { mutableStateOf("") }
    var pendingPhotoBase64 by remember { mutableStateOf<String?>(null) }
    var attachTargetVisitId by remember { mutableStateOf<String?>(null) }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            val encoded = GeoAndTimeUtils.encodeUriToThumbnailBase64(context, uri)
            if (encoded != null) {
                val targetId = attachTargetVisitId
                if (targetId != null) {
                    viewModel.attachVisitPhoto(targetId, encoded)
                    attachTargetVisitId = null
                } else {
                    pendingPhotoBase64 = encoded
                }
            }
        }
    }

    val cameraLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.TakePicturePreview()
    ) { bitmap ->
        if (bitmap != null) {
            val encoded = GeoAndTimeUtils.encodeBitmapToThumbnailBase64(bitmap)
            val targetId = attachTargetVisitId
            if (targetId != null) {
                viewModel.attachVisitPhoto(targetId, encoded)
                attachTargetVisitId = null
            } else {
                pendingPhotoBase64 = encoded
            }
        }
    }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) cameraLauncher.launch(null)
    }

    fun launchCamera(targetVisitId: String?) {
        attachTargetVisitId = targetVisitId
        val granted = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED
        if (granted) cameraLauncher.launch(null) else cameraPermissionLauncher.launch(Manifest.permission.CAMERA)
    }

    if (showCheckInDialog) {
        AlertDialog(
            onDismissRequest = { showCheckInDialog = false },
            title = { Text("Customer Visit Check-In") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = customerName,
                        onValueChange = { customerName = it },
                        label = { Text("Customer / Business Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("visit_customer_name_input")
                    )
                    OutlinedTextField(
                        value = customerAddress,
                        onValueChange = { customerAddress = it },
                        label = { Text("Site Address / Landmark") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = visitNotes,
                        onValueChange = { visitNotes = it },
                        label = { Text("Visit Purpose / Notes") },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { launchCamera(null) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.CameraAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Camera", fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = {
                                attachTargetVisitId = null
                                photoPickerLauncher.launch(
                                    PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                )
                            },
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Gallery", fontSize = 12.sp)
                        }
                    }
                    if (!pendingPhotoBase64.isNullOrBlank()) {
                        Text(
                            "Photo proof ready to attach",
                            style = MaterialTheme.typography.labelMedium,
                            color = Emerald600
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.checkInVisit(customerName, customerAddress, visitNotes, pendingPhotoBase64)
                        showCheckInDialog = false
                        customerName = ""
                        customerAddress = ""
                        visitNotes = ""
                        pendingPhotoBase64 = null
                    },
                    enabled = customerName.isNotBlank(),
                    modifier = Modifier.testTag("confirm_visit_checkin_button")
                ) { Text("Verify GPS & Check-In") }
            },
            dismissButton = {
                TextButton(onClick = { showCheckInDialog = false }) { Text("Cancel") }
            }
        )
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            SectionHeader(
                title = "Customer Visits & Photo Proof",
                subtitle = "GPS-verified check-in, work completion photos & check-out",
                trailing = {
                    if (activeVisit == null) {
                        Button(
                            onClick = { showCheckInDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("open_visit_checkin_button")
                        ) {
                            Icon(Icons.Default.LocationOn, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Check-In")
                        }
                    }
                }
            )
        }

        // Active Visit Banner
        if (activeVisit != null) {
            item {
                var checkoutNotes by remember(activeVisit.id) { mutableStateOf(activeVisit.notes) }
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = Amber100),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.5.dp, Amber600, RoundedCornerShape(18.dp))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "ACTIVE CUSTOMER VISIT",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = Amber900
                                )
                                Text(
                                    activeVisit.customerName,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = Navy900
                                )
                                Text(
                                    "Checked in at ${GeoAndTimeUtils.formatTime(activeVisit.checkInMillis)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Amber900
                                )
                            }
                            StatusPill("CHECKED IN", "CHECKED_IN")
                        }
                        OutlinedTextField(
                            value = checkoutNotes,
                            onValueChange = { checkoutNotes = it },
                            label = { Text("Completion Summary / Work Notes") },
                            modifier = Modifier.fillMaxWidth()
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = { launchCamera(activeVisit.id) },
                                modifier = Modifier.weight(1f).testTag("visit_take_photo_button")
                            ) {
                                Icon(Icons.Default.AddAPhoto, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Snap Proof", fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = {
                                    attachTargetVisitId = activeVisit.id
                                    photoPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                                    )
                                },
                                modifier = Modifier.weight(1f).testTag("visit_pick_photo_button")
                            ) {
                                Icon(Icons.Default.PhotoLibrary, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Pick Photo", fontSize = 12.sp)
                            }
                        }
                        Button(
                            onClick = { viewModel.checkOutVisit(activeVisit, checkoutNotes, activeVisit.photoProofBase64) },
                            colors = ButtonDefaults.buttonColors(containerColor = Emerald600),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("visit_checkout_button")
                        ) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Complete Visit & Check-Out", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        if (myVisits.isEmpty()) {
            item {
                EmptyFeatureState(
                    title = "No Customer Visits Yet",
                    message = "Tap Check-In when you arrive at a client location to verify GPS coordinates and upload work completion photo proof."
                )
            }
        } else {
            items(myVisits, key = { it.id }) { visit ->
                VisitCard(visit = visit)
            }
        }
    }
}

@Composable
fun VisitCard(visit: CustomerVisit) {
    val bmp = remember(visit.photoProofBase64) {
        GeoAndTimeUtils.decodeBase64ToBitmap(visit.photoProofBase64)
    }
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(visit.customerName, style = MaterialTheme.typography.titleMedium)
                    Text(
                        visit.customerAddress,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                StatusPill(
                    label = if (visit.status == VisitStatus.COMPLETED.name) "${visit.durationMinutes} min" else "ACTIVE",
                    tone = visit.status
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "${visit.dateKey} · ${GeoAndTimeUtils.formatTime(visit.checkInMillis)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (visit.verifiedByGps) {
                    StatusPill("GPS VERIFIED", "VERIFIED")
                }
            }
            if (visit.notes.isNotBlank()) {
                Text(visit.notes, style = MaterialTheme.typography.bodyMedium)
            }
            if (bmp != null) {
                Image(
                    bitmap = bmp.asImageBitmap(),
                    contentDescription = "Work completion photo proof for ${visit.customerName}",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp)
                        .clip(RoundedCornerShape(12.dp))
                )
            }
        }
    }
}

@Composable
private fun EmployeeDailyTimelineScreen(state: FieldPulseUiState) {
    val emp = state.myEmployee
    val today = GeoAndTimeUtils.todayDateKey()
    val todayAtt = state.attendance.filter { it.employeeId == emp?.id && it.dateKey == today }
    val todayStops = state.stops.filter { it.employeeId == emp?.id && it.dateKey == today }
    val todayVisits = state.customerVisits.filter { it.employeeId == emp?.id && it.dateKey == today }
    val todayBreaks = state.breaks.filter { it.employeeId == emp?.id && it.dateKey == today }
    val todayRoute = state.routes.firstOrNull { it.employeeId == emp?.id && it.dateKey == today }

    val timelineEvents = remember(todayAtt, todayStops, todayVisits, todayBreaks) {
        buildList {
            todayAtt.forEach { a ->
                add(TimelineEntry(a.dutyStartMillis, "Duty Started", a.startAddress, "ON_DUTY"))
                if (a.dutyEndMillis > 0L) {
                    add(TimelineEntry(a.dutyEndMillis, "Duty Ended", "Worked ${GeoAndTimeUtils.formatDurationMinutes(a.workingMinutes)}", "COMPLETED"))
                }
            }
            todayStops.forEach { s ->
                add(TimelineEntry(s.arrivalMillis, "Stop · ${s.locationName}", "Waiting Time: ${s.durationMinutes} min (${s.stopType})", if (s.planned) "WAITING" else "UNPLANNED"))
            }
            todayVisits.forEach { v ->
                add(TimelineEntry(v.checkInMillis, "Customer Visit · ${v.customerName}", "${v.customerAddress} · ${if (v.status == "COMPLETED") "${v.durationMinutes} min" else "In Progress"}", "VERIFIED"))
            }
            todayBreaks.forEach { b ->
                add(TimelineEntry(b.startMillis, "Break · ${b.reason}", if (b.active) "Ongoing break" else "Duration: ${b.durationMinutes} min", "ON_BREAK"))
            }
        }.sortedBy { it.timestampMillis }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            SectionHeader(
                title = "Daily Activity Timeline",
                subtitle = "Complete chronological log for $today"
            )
        }
        item {
            InteractiveFleetMap(
                employees = listOfNotNull(emp),
                selectedEmployeeId = emp?.id,
                routeWaypoints = GeoAndTimeUtils.parseWaypoints(todayRoute?.waypoints ?: emptyList()),
                stops = todayStops,
                geofences = state.geofences,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(210.dp)
            )
        }
        if (timelineEvents.isEmpty()) {
            item {
                EmptyFeatureState(
                    title = "Timeline Starts When Duty Begins",
                    message = "Start your duty to build a live chronological timeline of stops, waiting durations, breaks, and customer visits.",
                    showIllustration = false
                )
            }
        } else {
            items(timelineEvents) { entry ->
                Row(
                    verticalAlignment = Alignment.Top,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.width(68.dp)) {
                        Text(
                            text = GeoAndTimeUtils.formatTime(entry.timestampMillis),
                            style = MaterialTheme.typography.labelSmall,
                            color = Navy900,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(4.dp))
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(Cobalt600)
                        )
                        Box(
                            modifier = Modifier
                                .width(2.dp)
                                .height(36.dp)
                                .background(MaterialTheme.colorScheme.outlineVariant)
                        )
                    }
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier
                            .weight(1f)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(entry.title, style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                                StatusPill(entry.tone.replace("_", " "), entry.tone)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                entry.detail,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class TimelineEntry(
    val timestampMillis: Long,
    val title: String,
    val detail: String,
    val tone: String
)

@Composable
private fun EmployeeProfileScreen(
    state: FieldPulseUiState,
    viewModel: FieldPulseViewModel,
    onSignOut: () -> Unit
) {
    val account = state.userAccount
    val emp = state.myEmployee
    var inviteCode by remember { mutableStateOf("") }
    var joinName by remember(account?.displayName) { mutableStateOf(account?.displayName ?: "") }
    var joinEmpCode by remember(account?.employeeCode) { mutableStateOf(account?.employeeCode ?: "") }
    var joinPhone by remember(emp?.phone) { mutableStateOf(emp?.phone ?: "") }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(16.dp)
                ) {
                    EmployeeAvatarBadge(
                        fullName = emp?.fullName ?: account?.displayName ?: "User",
                        online = emp?.online == true
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(emp?.fullName ?: account?.displayName ?: "Employee", style = MaterialTheme.typography.titleMedium)
                        Text(account?.email ?: "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(
                            "${emp?.employeeCode ?: "EMP"} · ${emp?.teamName ?: "Field Team"} · ${emp?.roleTitle ?: "Executive"}",
                            style = MaterialTheme.typography.labelMedium,
                            color = Cobalt600
                        )
                    }
                }
            }
        }

        // Co-Admin Access Card (Password Login or Revoked Notice)
        if (!state.isMainAdmin && !state.isActiveCoAdmin) {
            item {
                if (state.wasRevokedAsCoAdmin) {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = Coral100),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, Coral600.copy(alpha = 0.45f), RoundedCornerShape(18.dp))
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("CO-ADMIN ACCESS REVOKED", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = Coral900)
                            Text(
                                text = "Main Admin has revoked Co-Admin privileges for ${account?.email ?: "this account"}. Contact Main Admin to re-enable access.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Coral900
                            )
                        }
                    }
                } else {
                    CoAdminInlineUnlockCard(
                        email = account?.email ?: "",
                        invitedOrgName = state.myCoAdminRecord?.orgName,
                        hasActiveInvite = state.hasPendingCoAdminInvite,
                        viewModel = viewModel
                    )
                }
            }
        }

        // Join an Organization Workspace via Invite Code
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Join Organization Workspace", style = MaterialTheme.typography.titleMedium)
                    Text(
                        "Enter the organization invite code provided by your Admin (e.g. FP-XXXXXX) to sync your live GPS and attendance to their dashboard.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = inviteCode,
                        onValueChange = { inviteCode = it.uppercase(Locale.US) },
                        label = { Text("Organization Invite Code") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("join_org_code_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = joinEmpCode,
                            onValueChange = { joinEmpCode = it },
                            label = { Text("Employee ID") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = joinPhone,
                            onValueChange = { joinPhone = it },
                            label = { Text("Mobile Number") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Button(
                        onClick = {
                            viewModel.joinOrganization(inviteCode, joinName, joinEmpCode, joinPhone)
                            inviteCode = ""
                        },
                        enabled = inviteCode.isNotBlank(),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().testTag("join_org_submit_button")
                    ) {
                        Text("Connect to Organization")
                    }
                }
            }
        }

        // Privacy & Consent Card
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = Emerald600)
                        Spacer(Modifier.width(8.dp))
                        Text("Privacy & Tracking Policy", style = MaterialTheme.typography.titleSmall)
                    }
                    Text(
                        "• GPS tracking activates only after tapping Start Duty.\n• Persistent status notification remains visible during tracking.\n• Tracking halts immediately on End Duty.\n• Retention policy: ${account?.retentionDays ?: 90} days.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        item {
            HorizontalDivider()
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = onSignOut,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Coral600),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("employee_sign_out_button")
            ) {
                Icon(Icons.Default.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(R.string.sign_out))
            }
        }
    }
}

@Composable
private fun CoAdminInlineUnlockCard(
    email: String,
    invitedOrgName: String?,
    hasActiveInvite: Boolean,
    viewModel: FieldPulseViewModel
) {
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var submitting by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (hasActiveInvite) Navy900 else MaterialTheme.colorScheme.surface
        ),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                1.dp,
                if (hasActiveInvite) Cyan400.copy(alpha = 0.5f) else MaterialTheme.colorScheme.outlineVariant,
                RoundedCornerShape(18.dp)
            )
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Default.AdminPanelSettings,
                    contentDescription = null,
                    tint = if (hasActiveInvite) Cyan400 else Navy900,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    text = if (hasActiveInvite) "Co-Admin Access Assigned" else "Co-Admin Login",
                    style = MaterialTheme.typography.titleMedium,
                    color = if (hasActiveInvite) PureWhite else MaterialTheme.colorScheme.onSurface
                )
            }
            Text(
                text = if (hasActiveInvite) {
                    "Main Admin authorized $email for ${invitedOrgName ?: "FieldPulse"}. Enter the Co-Admin password set by Main Admin to open the Admin Dashboard."
                } else {
                    "If Main Admin created a Co-Admin account for $email, enter your assigned Co-Admin password below."
                },
                style = MaterialTheme.typography.bodySmall,
                color = if (hasActiveInvite) PureWhite.copy(alpha = 0.85f) else MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(
                value = password,
                onValueChange = {
                    password = it
                    localError = null
                },
                label = { Text("Co-Admin Password") },
                singleLine = true,
                visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                trailingIcon = {
                    IconButton(onClick = { showPassword = !showPassword }) {
                        Icon(
                            if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                            contentDescription = "Toggle password"
                        )
                    }
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .background(if (hasActiveInvite) PureWhite else MaterialTheme.colorScheme.surface, RoundedCornerShape(10.dp))
                    .testTag("coadmin_unlock_password_input")
            )
            if (!localError.isNullOrBlank()) {
                Text(
                    text = localError ?: "",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (hasActiveInvite) Coral100 else Coral600
                )
            }
            Button(
                onClick = {
                    submitting = true
                    localError = null
                    viewModel.unlockCoAdminAccess(password) { ok, err ->
                        submitting = false
                        if (ok) password = "" else localError = err
                    }
                },
                enabled = password.trim().length >= 6 && !submitting,
                colors = if (hasActiveInvite) {
                    ButtonDefaults.buttonColors(containerColor = Cyan400, contentColor = Navy900)
                } else {
                    ButtonDefaults.buttonColors(containerColor = Navy900, contentColor = PureWhite)
                },
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("coadmin_unlock_submit_button")
            ) {
                if (submitting) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                } else {
                    Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(17.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Unlock Co-Admin Dashboard", fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun CoAdminPasswordUnlockDialog(
    email: String,
    viewModel: FieldPulseViewModel,
    onDismiss: () -> Unit
) {
    var password by remember { mutableStateOf("") }
    var showPassword by remember { mutableStateOf(false) }
    var submitting by remember { mutableStateOf(false) }
    var localError by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Co-Admin Verification") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    text = "Enter the Co-Admin password created by Main Admin for $email.",
                    style = MaterialTheme.typography.bodySmall
                )
                OutlinedTextField(
                    value = password,
                    onValueChange = {
                        password = it
                        localError = null
                    },
                    label = { Text("Co-Admin Password") },
                    singleLine = true,
                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { showPassword = !showPassword }) {
                            Icon(
                                if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                contentDescription = "Toggle password"
                            )
                        }
                    },
                    modifier = Modifier.fillMaxWidth().testTag("dialog_coadmin_password_input")
                )
                if (!localError.isNullOrBlank()) {
                    Text(localError ?: "", style = MaterialTheme.typography.bodySmall, color = Coral600)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    submitting = true
                    localError = null
                    viewModel.unlockCoAdminAccess(password) { ok, err ->
                        submitting = false
                        if (ok) onDismiss() else localError = err
                    }
                },
                enabled = password.trim().length >= 6 && !submitting,
                modifier = Modifier.testTag("dialog_coadmin_unlock_button")
            ) {
                Text(if (submitting) "Verifying..." else "Unlock Admin")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

