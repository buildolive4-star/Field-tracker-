package com.example.ui.admin

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Analytics
import androidx.compose.material.icons.filled.Dashboard
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.EventAvailable
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Map
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PinDrop
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.PermanentDrawerSheet
import androidx.compose.material3.PermanentNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.WorkspaceMode
import com.example.ui.theme.Cyan400
import com.example.ui.theme.Navy900
import com.example.ui.theme.PureWhite
import com.example.viewmodel.FieldPulseUiState
import com.example.viewmodel.FieldPulseViewModel
import kotlinx.coroutines.launch

enum class AdminSection(val label: String, val icon: ImageVector) {
    OVERVIEW("Overview", Icons.Default.Dashboard),
    LIVE_TRACKING("Live Tracking", Icons.Default.Map),
    EMPLOYEES("Employees", Icons.Default.Groups),
    ATTENDANCE("Attendance", Icons.Default.EventAvailable),
    ROUTE_HISTORY("Route History", Icons.Default.Route),
    STOP_MONITORING("Stop Monitoring", Icons.Default.PinDrop),
    PERFORMANCE("Performance", Icons.Default.Analytics),
    REPORTS("Reports", Icons.Default.Description),
    CO_ADMINS("Co-Admins", Icons.Default.AdminPanelSettings),
    SETTINGS("Settings", Icons.Default.Settings)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminDashboardShell(
    state: FieldPulseUiState,
    viewModel: FieldPulseViewModel,
    onSignOut: () -> Unit
) {
    var currentSection by remember { mutableStateOf(AdminSection.OVERVIEW) }
    var focusedEmployeeId by remember { mutableStateOf<String?>(null) }
    val drawerState = rememberDrawerState(initialValue = DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val snackbarHostState = remember { SnackbarHostState() }

    BackHandler(enabled = currentSection != AdminSection.OVERVIEW) {
        currentSection = AdminSection.OVERVIEW
    }

    LaunchedEffect(state.statusBanner, state.errorMessage) {
        val msg = state.errorMessage ?: state.statusBanner
        if (!msg.isNullOrBlank()) {
            snackbarHostState.showSnackbar(msg)
            viewModel.clearBanner()
        }
    }

    val openSection: (AdminSection) -> Unit = { section ->
        currentSection = section
        scope.launch { if (drawerState.isOpen) drawerState.close() }
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val isExpanded = maxWidth >= 840.dp

        val drawerContent: @Composable () -> Unit = {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .verticalScroll(rememberScrollState())
                    .padding(vertical = 12.dp)
            ) {
                // Brand Header
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp)
                ) {
                    Text(
                        text = "FieldPulse",
                        style = MaterialTheme.typography.headlineSmall,
                        color = Navy900,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = state.userAccount?.orgName ?: "Admin Command Center",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = if (state.isMainAdmin) "MAIN ADMIN · ${state.userAccount?.email}" else "CO-ADMIN · ${state.userAccount?.email}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (state.isMainAdmin) Navy900 else MaterialTheme.colorScheme.primary
                    )
                }
                HorizontalDivider(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))

                val visibleSections = AdminSection.entries.filter {
                    it != AdminSection.CO_ADMINS || state.isMainAdmin
                }
                visibleSections.forEach { section ->
                    NavigationDrawerItem(
                        label = { Text(section.label, fontWeight = if (section == currentSection) FontWeight.Bold else FontWeight.Medium) },
                        selected = section == currentSection,
                        onClick = { openSection(section) },
                        icon = { Icon(section.icon, contentDescription = section.label) },
                        colors = NavigationDrawerItemDefaults.colors(
                            selectedContainerColor = Navy900,
                            selectedTextColor = PureWhite,
                            selectedIconColor = Cyan400
                        ),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .padding(horizontal = 12.dp, vertical = 2.dp)
                            .testTag("admin_drawer_${section.name.lowercase()}")
                    )
                }
            }
        }

        val mainScaffold: @Composable () -> Unit = {
            Scaffold(
                snackbarHost = { SnackbarHost(snackbarHostState) },
                topBar = {
                    TopAppBar(
                        colors = TopAppBarDefaults.topAppBarColors(
                            containerColor = Navy900,
                            titleContentColor = PureWhite,
                            navigationIconContentColor = PureWhite,
                            actionIconContentColor = PureWhite
                        ),
                        navigationIcon = {
                            if (!isExpanded) {
                                IconButton(
                                    onClick = { scope.launch { drawerState.open() } },
                                    modifier = Modifier.testTag("admin_menu_button")
                                ) {
                                    Icon(Icons.Default.Menu, contentDescription = "Open navigation sidebar")
                                }
                            }
                        },
                        title = {
                            Column {
                                Text(
                                    text = currentSection.label,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = PureWhite
                                )
                                Text(
                                    text = "${state.employees.count { it.online }} online · ${state.employees.size} staff",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Cyan400
                                )
                            }
                        },
                        actions = {
                            FilledTonalButton(
                                onClick = { viewModel.switchMode(WorkspaceMode.EMPLOYEE) },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                                modifier = Modifier
                                    .padding(end = 8.dp)
                                    .testTag("switch_to_employee_button")
                            ) {
                                Icon(Icons.Default.Smartphone, contentDescription = "Employee App", modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text("Employee App", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    )
                },
                bottomBar = {
                    if (!isExpanded) {
                        val quickTabs = listOf(
                            AdminSection.OVERVIEW,
                            AdminSection.LIVE_TRACKING,
                            AdminSection.ROUTE_HISTORY,
                            AdminSection.STOP_MONITORING,
                            AdminSection.REPORTS
                        )
                        NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
                            quickTabs.forEach { tab ->
                                NavigationBarItem(
                                    selected = currentSection == tab,
                                    onClick = { currentSection = tab },
                                    icon = { Icon(tab.icon, contentDescription = tab.label) },
                                    label = {
                                        Text(
                                            text = when (tab) {
                                                AdminSection.LIVE_TRACKING -> "Live"
                                                AdminSection.ROUTE_HISTORY -> "Routes"
                                                AdminSection.STOP_MONITORING -> "Stops"
                                                else -> tab.label
                                            },
                                            maxLines = 1
                                        )
                                    },
                                    modifier = Modifier.testTag("admin_tab_${tab.name.lowercase()}")
                                )
                            }
                        }
                    }
                }
            ) { innerPadding ->
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                        .background(MaterialTheme.colorScheme.background)
                ) {
                    when (currentSection) {
                        AdminSection.OVERVIEW -> AdminOverviewScreen(
                            state = state,
                            viewModel = viewModel,
                            onOpenLiveTracking = { empId ->
                                focusedEmployeeId = empId
                                currentSection = AdminSection.LIVE_TRACKING
                            }
                        )
                        AdminSection.LIVE_TRACKING -> AdminLiveTrackingScreen(
                            state = state,
                            initialEmployeeId = focusedEmployeeId
                        )
                        AdminSection.EMPLOYEES -> AdminEmployeesScreen(
                            state = state,
                            viewModel = viewModel,
                            onTrackEmployee = { empId ->
                                focusedEmployeeId = empId
                                currentSection = AdminSection.LIVE_TRACKING
                            }
                        )
                        AdminSection.ATTENDANCE -> AdminAttendanceScreen(state = state)
                        AdminSection.ROUTE_HISTORY -> AdminRouteHistoryScreen(state = state)
                        AdminSection.STOP_MONITORING -> AdminStopMonitoringScreen(state = state)
                        AdminSection.PERFORMANCE -> AdminPerformanceScreen(state = state)
                        AdminSection.REPORTS -> AdminReportsScreen(state = state, viewModel = viewModel)
                        AdminSection.CO_ADMINS -> AdminCoAdminsScreen(state = state, viewModel = viewModel)
                        AdminSection.SETTINGS -> AdminSettingsScreen(
                            state = state,
                            viewModel = viewModel,
                            onSignOut = onSignOut
                        )
                    }
                }
            }
        }

        if (isExpanded) {
            PermanentNavigationDrawer(
                drawerContent = {
                    PermanentDrawerSheet(
                        modifier = Modifier.width(260.dp),
                        drawerContainerColor = MaterialTheme.colorScheme.surface
                    ) { drawerContent() }
                },
                content = mainScaffold
            )
        } else {
            ModalNavigationDrawer(
                drawerState = drawerState,
                drawerContent = {
                    ModalDrawerSheet(
                        modifier = Modifier.width(280.dp),
                        drawerContainerColor = MaterialTheme.colorScheme.surface
                    ) { drawerContent() }
                },
                content = mainScaffold
            )
        }
    }
}
