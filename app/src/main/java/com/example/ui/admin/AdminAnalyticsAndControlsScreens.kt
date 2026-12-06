package com.example.ui.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Fence
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Logout
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.PinDrop
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.GeofenceType
import com.example.data.model.StopType
import com.example.export.ExportFormat
import com.example.export.ReportExporter
import com.example.export.ReportType
import com.example.ui.components.EmptyFeatureState
import com.example.ui.components.InteractiveFleetMap
import com.example.ui.components.KpiMetricCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.employee.VisitCard
import com.example.ui.theme.Amber600
import com.example.ui.theme.Cobalt600
import com.example.ui.theme.Coral600
import com.example.ui.theme.Emerald600
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.Navy900
import com.example.ui.theme.PureWhite
import com.example.ui.theme.Sky500
import com.example.ui.theme.Slate500
import com.example.util.GeoAndTimeUtils
import com.example.viewmodel.FieldPulseUiState
import com.example.viewmodel.FieldPulseViewModel
import java.util.Locale
import kotlin.math.roundToInt

@Composable
fun AdminStopMonitoringScreen(state: FieldPulseUiState) {
    val totalStops = state.stops.size
    val totalWaitMins = state.stops.sumOf { it.durationMinutes }
    val longStops = state.stops.count { it.durationMinutes >= 20L || it.stopType == StopType.LONG_STOP.name }
    val unplannedStops = state.stops.count { !it.planned || it.stopType == StopType.UNPLANNED.name }
    var focusedStopLatLng by remember { mutableStateOf<Pair<Double, Double>?>(null) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            SectionHeader(
                title = "Stop & Waiting Time Monitoring",
                subtitle = "Automatic threshold-based stationary stop & waiting duration analytics"
            )
        }

        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                KpiMetricCard(
                    title = "Total Stops",
                    value = totalStops.toString(),
                    subtitle = "$longStops long · $unplannedStops unplanned",
                    icon = Icons.Default.PinDrop,
                    accentColor = Coral600,
                    modifier = Modifier.weight(1f)
                )
                KpiMetricCard(
                    title = "Waiting Time",
                    value = GeoAndTimeUtils.formatDurationMinutes(totalWaitMins),
                    subtitle = "Threshold: ${state.userAccount?.stopMinMinutes ?: 5}m / ${state.userAccount?.stopRadiusMeters ?: 50}m",
                    icon = Icons.Default.Timer,
                    accentColor = Amber600,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        item {
            InteractiveFleetMap(
                employees = state.employees,
                selectedEmployeeId = null,
                stops = state.stops,
                geofences = state.geofences,
                focusLatLng = focusedStopLatLng,
                onSelectStop = { focusedStopLatLng = Pair(it.latitude, it.longitude) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(240.dp)
            )
        }

        if (state.stops.isEmpty()) {
            item {
                EmptyFeatureState(
                    title = "No Stationary Stops Detected Yet",
                    message = "When a field employee stays within ${state.userAccount?.stopRadiusMeters ?: 50}m for at least ${state.userAccount?.stopMinMinutes ?: 5} minutes during duty, stops and waiting times appear here with map markers.",
                    showIllustration = false
                )
            }
        } else {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                ) {
                    Column {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                        ) {
                            Text("EMPLOYEE / LOCATION", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(2f))
                            Text("ARRIVAL", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                            Text("WAIT", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(0.9f))
                        }
                        state.stops.forEachIndexed { idx, stop ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 10.dp)
                            ) {
                                Column(modifier = Modifier.weight(2f)) {
                                    Text(stop.employeeName, style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        stop.locationName,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Spacer(Modifier.height(3.dp))
                                    StatusPill(
                                        label = if (!stop.planned) "UNPLANNED" else stop.stopType.replace("_", " "),
                                        tone = if (!stop.planned) "UNPLANNED" else stop.stopType
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(GeoAndTimeUtils.formatTime(stop.arrivalMillis), fontFamily = JetBrainsMono, fontSize = 11.sp)
                                    Text(
                                        if (stop.departureMillis > 0) GeoAndTimeUtils.formatTime(stop.departureMillis) else "Active",
                                        fontFamily = JetBrainsMono,
                                        fontSize = 11.sp,
                                        color = Slate500
                                    )
                                }
                                Text(
                                    "${stop.durationMinutes}m",
                                    fontFamily = JetBrainsMono,
                                    fontWeight = FontWeight.Bold,
                                    color = if (stop.durationMinutes >= 20L) Coral600 else Amber600,
                                    fontSize = 13.sp,
                                    modifier = Modifier.weight(0.9f)
                                )
                            }
                            if (idx < state.stops.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AdminPerformanceScreen(state: FieldPulseUiState) {
    val sorted = remember(state.employees) {
        state.employees.sortedByDescending { it.performanceScore }
    }
    val avgVisitDuration = remember(state.customerVisits) {
        val completed = state.customerVisits.filter { it.durationMinutes > 0 }
        if (completed.isEmpty()) 0L else completed.map { it.durationMinutes }.average().toLong()
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            SectionHeader(
                title = "Employee Performance Analytics",
                subtitle = "Working vs travel vs waiting time, customer visits & daily score comparison"
            )
        }

        // Productive vs Non-Productive Visual Comparison Chart
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("Productive vs Waiting Breakdown", style = MaterialTheme.typography.titleMedium)
                        Text("Avg Visit: ${avgVisitDuration}m", style = MaterialTheme.typography.labelSmall, color = Cobalt600)
                    }
                    if (sorted.isEmpty()) {
                        Text("No employee metrics yet.", style = MaterialTheme.typography.bodySmall, color = Slate500)
                    } else {
                        sorted.forEach { emp ->
                            val total = (emp.todayWorkingMinutes.coerceAtLeast(1L)).toFloat()
                            val waitFrac = (emp.todayWaitingMinutes / total).coerceIn(0f, 1f)
                            val prodFrac = (1f - waitFrac).coerceIn(0f, 1f)
                            val prodPct = GeoAndTimeUtils.calculateProductivePercent(emp.todayWorkingMinutes, emp.todayWaitingMinutes)
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text("${emp.fullName} (${emp.employeeCode})", style = MaterialTheme.typography.titleSmall)
                                    Text(
                                        "Score ${emp.performanceScore}/100 · $prodPct% productive",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Navy900
                                    )
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(10.dp)
                                        .clip(RoundedCornerShape(999.dp))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                ) {
                                    if (prodFrac > 0f) {
                                        Box(
                                            modifier = Modifier
                                                .weight(prodFrac.coerceAtLeast(0.01f))
                                                .fillMaxHeight()
                                                .background(Emerald600)
                                        )
                                    }
                                    if (waitFrac > 0f) {
                                        Box(
                                            modifier = Modifier
                                                .weight(waitFrac.coerceAtLeast(0.01f))
                                                .fillMaxHeight()
                                                .background(Amber600)
                                        )
                                    }
                                }
                                Text(
                                    "Work ${GeoAndTimeUtils.formatDurationMinutes(emp.todayWorkingMinutes)} · Travel ${GeoAndTimeUtils.formatDurationMinutes(emp.todayTravelMinutes)} · Wait ${GeoAndTimeUtils.formatDurationMinutes(emp.todayWaitingMinutes)} · ${String.format(Locale.US, "%.1f", emp.todayDistanceKm)} km · ${emp.todayVisitsCount} visits",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Slate500
                                )
                            }
                        }
                    }
                }
            }
        }

        // Verified Customer Visits & Photo Proofs
        item {
            SectionHeader(
                title = "Customer Visits & Photo Proof",
                subtitle = "${state.customerVisits.size} verified client check-ins"
            )
        }
        if (state.customerVisits.isEmpty()) {
            item {
                EmptyFeatureState(
                    title = "No Customer Visits Logged",
                    message = "When field staff check into customer sites with GPS verification and work-completion photos, they appear here for review.",
                    showIllustration = false
                )
            }
        } else {
            items(state.customerVisits, key = { it.id }) { visit ->
                VisitCard(visit = visit)
            }
        }
    }
}

@Composable
fun AdminReportsScreen(
    state: FieldPulseUiState,
    viewModel: FieldPulseViewModel
) {
    val context = LocalContext.current
    var exportStatus by remember { mutableStateOf<String?>(null) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            SectionHeader(
                title = "Reports & Export Center",
                subtitle = "Generate real PDF, Excel (.xls), and CSV reports from live Firestore data"
            )
        }

        if (!exportStatus.isNullOrBlank()) {
            item {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Cobalt600.copy(alpha = 0.12f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = exportStatus ?: "",
                        style = MaterialTheme.typography.bodySmall,
                        color = Navy900,
                        modifier = Modifier.padding(12.dp)
                    )
                }
            }
        }

        items(ReportType.entries) { reportType ->
            val tablePreview = remember(reportType, state.employees, state.attendance, state.routes, state.stops, state.dailyReports) {
                viewModel.buildReportTable(reportType)
            }
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            contentAlignment = Alignment.Center,
                            modifier = Modifier
                                .size(38.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Navy900.copy(alpha = 0.1f))
                        ) {
                            Icon(Icons.Default.Description, contentDescription = null, tint = Navy900, modifier = Modifier.size(20.dp))
                        }
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(reportType.title, style = MaterialTheme.typography.titleMedium)
                            Text(
                                "${reportType.subtitle} · ${tablePreview.rows.size} rows",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        ExportFormat.entries.forEach { format ->
                            OutlinedButton(
                                onClick = {
                                    val result = ReportExporter.exportAndShare(context, tablePreview, format)
                                    exportStatus = result.fold(
                                        onSuccess = { file -> "Exported ${reportType.title} (${format.label}): ${file.name}" },
                                        onFailure = { err -> "Export failed: ${err.localizedMessage}" }
                                    )
                                },
                                shape = RoundedCornerShape(10.dp),
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("export_${reportType.name.lowercase()}_${format.name.lowercase()}")
                            ) {
                                Icon(
                                    if (format == ExportFormat.PDF) Icons.Default.Download else Icons.Default.TableChart,
                                    contentDescription = null,
                                    modifier = Modifier.size(15.dp)
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(format.label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun AdminSettingsScreen(
    state: FieldPulseUiState,
    viewModel: FieldPulseViewModel,
    onSignOut: () -> Unit
) {
    val account = state.userAccount
    var orgName by remember(account?.orgName) { mutableStateOf(account?.orgName ?: "FieldPulse Enterprise") }
    var gpsInterval by remember(account?.gpsIntervalSeconds) { mutableFloatStateOf((account?.gpsIntervalSeconds ?: 15).toFloat()) }
    var stopRadius by remember(account?.stopRadiusMeters) { mutableFloatStateOf((account?.stopRadiusMeters ?: 50).toFloat()) }
    var stopMinMins by remember(account?.stopMinMinutes) { mutableFloatStateOf((account?.stopMinMinutes ?: 5).toFloat()) }
    var retentionDays by remember(account?.retentionDays) { mutableFloatStateOf((account?.retentionDays ?: 90).toFloat()) }

    var showGeofenceDialog by remember { mutableStateOf(false) }
    var showTeamDialog by remember { mutableStateOf(false) }

    if (showGeofenceDialog) {
        CreateGeofenceDialog(
            defaultLat = state.latestFix?.latitude ?: state.employees.firstOrNull { it.lastLat != 0.0 }?.lastLat ?: 28.6139,
            defaultLng = state.latestFix?.longitude ?: state.employees.firstOrNull { it.lastLng != 0.0 }?.lastLng ?: 77.2090,
            onDismiss = { showGeofenceDialog = false },
            onSave = { name, type, lat, lng, radius ->
                viewModel.addGeofence(name, type, lat, lng, radius)
                showGeofenceDialog = false
            }
        )
    }

    if (showTeamDialog) {
        var tName by remember { mutableStateOf("") }
        var tSup by remember { mutableStateOf("") }
        var tRegion by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showTeamDialog = false },
            title = { Text("Create Field Team") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = tName, onValueChange = { tName = it }, label = { Text("Team Name") }, singleLine = true)
                    OutlinedTextField(value = tSup, onValueChange = { tSup = it }, label = { Text("Supervisor Name") }, singleLine = true)
                    OutlinedTextField(value = tRegion, onValueChange = { tRegion = it }, label = { Text("Territory / Region") }, singleLine = true)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.addTeam(tName, tSup, tRegion)
                        showTeamDialog = false
                    },
                    enabled = tName.isNotBlank() && tSup.isNotBlank()
                ) { Text("Create") }
            },
            dismissButton = { TextButton(onClick = { showTeamDialog = false }) { Text("Cancel") } }
        )
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // 1. Organization Invite Code Card
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Navy900),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("EMPLOYEE ONBOARDING INVITE CODE", style = MaterialTheme.typography.labelSmall, color = PureWhite.copy(alpha = 0.75f))
                    Text(
                        text = state.orgInvites.firstOrNull()?.id ?: "FP-ACTIVE",
                        fontFamily = JetBrainsMono,
                        fontWeight = FontWeight.Bold,
                        fontSize = 26.sp,
                        color = PureWhite
                    )
                    Text(
                        text = "Field employees enter this code in Profile → Join Organization to stream live GPS, routes, attendance, and photo-verified visits directly to your dashboard.",
                        style = MaterialTheme.typography.bodySmall,
                        color = PureWhite.copy(alpha = 0.85f)
                    )
                }
            }
        }

        // 2. Geofence Manager
        item {
            SectionHeader(
                title = "Geofences (Office, Customer & Site)",
                subtitle = "${state.geofences.size} active boundaries for entry/exit notifications",
                trailing = {
                    Button(
                        onClick = { showGeofenceDialog = true },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("add_geofence_button")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Zone")
                    }
                }
            )
        }
        if (state.geofences.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                ) {
                    Text(
                        text = "Create Office, Customer, or Site geofences to receive automatic arrival/departure alerts and track time spent inside each zone.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Slate500,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            }
        } else {
            items(state.geofences, key = { it.id }) { fence ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(12.dp)
                    ) {
                        Icon(Icons.Default.Fence, contentDescription = null, tint = Cobalt600)
                        Spacer(Modifier.width(10.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(fence.name, style = MaterialTheme.typography.titleSmall)
                                StatusPill(fence.fenceType, fence.fenceType)
                            }
                            Text(
                                "${GeoAndTimeUtils.formatCoord(fence.latitude, fence.longitude)} · ${fence.radiusMeters}m",
                                style = MaterialTheme.typography.labelSmall,
                                color = Slate500
                            )
                            Text(
                                "Entries: ${fence.entryCount} · Time inside: ${fence.totalMinutesInside}m",
                                style = MaterialTheme.typography.bodySmall,
                                color = Emerald600
                            )
                        }
                        Switch(checked = fence.active, onCheckedChange = { viewModel.toggleGeofence(fence.id, it) })
                        IconButton(onClick = { viewModel.deleteGeofence(fence.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Delete geofence", tint = Coral600)
                        }
                    }
                }
            }
        }

        // 3. Teams Management
        item {
            SectionHeader(
                title = "Teams & Supervisors",
                subtitle = "${state.teams.size} field teams configured",
                trailing = {
                    OutlinedButton(
                        onClick = { showTeamDialog = true },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.testTag("add_team_button")
                    ) {
                        Icon(Icons.Default.Groups, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Add Team")
                    }
                }
            )
        }
        items(state.teams, key = { it.id }) { team ->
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
                        .padding(12.dp)
                ) {
                    Column {
                        Text(team.name, style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Supervisor: ${team.supervisorName} · ${team.region}",
                            style = MaterialTheme.typography.bodySmall,
                            color = Slate500
                        )
                    }
                    IconButton(onClick = { viewModel.deleteTeam(team.id) }) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete team", tint = Coral600)
                    }
                }
            }
        }

        // 4. Smart GPS, Stop Detection Thresholds & Retention Policy
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Tracking & Stop Threshold Configuration", style = MaterialTheme.typography.titleMedium)
                    OutlinedTextField(
                        value = orgName,
                        onValueChange = { orgName = it },
                        label = { Text("Organization Display Name") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    ThresholdSlider(
                        label = "GPS Update Interval",
                        valueText = "${gpsInterval.roundToInt()} sec",
                        value = gpsInterval,
                        range = 10f..120f,
                        onChange = { gpsInterval = it }
                    )
                    ThresholdSlider(
                        label = "Stop Detection Radius",
                        valueText = "${stopRadius.roundToInt()} m",
                        value = stopRadius,
                        range = 20f..250f,
                        onChange = { stopRadius = it }
                    )
                    ThresholdSlider(
                        label = "Minimum Stop Duration",
                        valueText = "${stopMinMins.roundToInt()} min",
                        value = stopMinMins,
                        range = 1f..30f,
                        onChange = { stopMinMins = it }
                    )
                    ThresholdSlider(
                        label = "Location Data Retention Policy",
                        valueText = "${retentionDays.roundToInt()} days",
                        value = retentionDays,
                        range = 15f..365f,
                        onChange = { retentionDays = it }
                    )
                    Button(
                        onClick = {
                            viewModel.saveSettings(
                                orgName = orgName,
                                gpsIntervalSeconds = gpsInterval.roundToInt(),
                                stopRadiusMeters = stopRadius.roundToInt(),
                                stopMinMinutes = stopMinMins.roundToInt(),
                                retentionDays = retentionDays.roundToInt()
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp)
                            .testTag("save_settings_button")
                    ) {
                        Text("Save Organization Configuration")
                    }
                }
            }
        }

        // 5. Privacy, Audit & Sign Out
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = Emerald600)
                        Spacer(Modifier.width(8.dp))
                        Text("Governance & Security Audit", style = MaterialTheme.typography.titleSmall)
                    }
                    Text(
                        "• Informed consent required before employee GPS activation.\n• Zero covert tracking: persistent Android foreground notification shown during duty.\n• Role-based Firestore isolation & immutable location audit trail.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Slate500
                    )
                }
            }
        }

        item {
            OutlinedButton(
                onClick = onSignOut,
                colors = ButtonDefaults.outlinedButtonColors(contentColor = Coral600),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("admin_sign_out_button")
            ) {
                Icon(Icons.Default.Logout, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Sign Out")
            }
        }
    }
}

@Composable
private fun ThresholdSlider(
    label: String,
    valueText: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    onChange: (Float) -> Unit
) {
    Column {
        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(valueText, fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold, color = Cobalt600, fontSize = 13.sp)
        }
        Slider(value = value, onValueChange = onChange, valueRange = range)
    }
}

@Composable
private fun CreateGeofenceDialog(
    defaultLat: Double,
    defaultLng: Double,
    onDismiss: () -> Unit,
    onSave: (String, GeofenceType, Double, Double, Int) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(GeofenceType.OFFICE) }
    var latText by remember { mutableStateOf(String.format(Locale.US, "%.5f", defaultLat)) }
    var lngText by remember { mutableStateOf(String.format(Locale.US, "%.5f", defaultLng)) }
    var radius by remember { mutableFloatStateOf(200f) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create Virtual Geofence") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Location / Fence Name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    GeofenceType.entries.forEach { t ->
                        FilterChip(
                            selected = type == t,
                            onClick = { type = t },
                            label = { Text(t.name) }
                        )
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = latText,
                        onValueChange = { latText = it },
                        label = { Text("Latitude") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = lngText,
                        onValueChange = { lngText = it },
                        label = { Text("Longitude") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Radius", style = MaterialTheme.typography.bodyMedium)
                    Text("${radius.roundToInt()} meters", fontFamily = JetBrainsMono, fontWeight = FontWeight.Bold, color = Sky500)
                }
                Slider(value = radius, onValueChange = { radius = it }, valueRange = 50f..2000f)
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val lat = latText.toDoubleOrNull() ?: defaultLat
                    val lng = lngText.toDoubleOrNull() ?: defaultLng
                    onSave(name, type, lat, lng, radius.roundToInt())
                },
                enabled = name.isNotBlank()
            ) {
                Icon(Icons.Default.MyLocation, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Create Fence")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
