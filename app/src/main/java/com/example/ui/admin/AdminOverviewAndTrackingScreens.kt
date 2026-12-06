package com.example.ui.admin

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccessTime
import androidx.compose.material.icons.filled.GpsFixed
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PersonOff
import androidx.compose.material.icons.filled.PinDrop
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.WorkHistory
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.data.model.AlertNotification
import com.example.data.model.Employee
import com.example.ui.components.EmployeeAvatarBadge
import com.example.ui.components.EmptyFeatureState
import com.example.ui.components.InteractiveFleetMap
import com.example.ui.components.KpiMetricCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.Amber600
import com.example.ui.theme.Cobalt600
import com.example.ui.theme.Coral600
import com.example.ui.theme.Cyan400
import com.example.ui.theme.Emerald600
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.Navy900
import com.example.ui.theme.Navy950
import com.example.ui.theme.PureWhite
import com.example.ui.theme.Sky500
import com.example.ui.theme.Slate500
import com.example.util.GeoAndTimeUtils
import com.example.viewmodel.FieldPulseUiState
import com.example.viewmodel.FieldPulseViewModel
import java.util.Locale

@Composable
fun AdminOverviewScreen(
    state: FieldPulseUiState,
    viewModel: FieldPulseViewModel,
    onOpenLiveTracking: (String?) -> Unit
) {
    val totalEmployees = state.employees.size
    val workingCount = state.employees.count { it.online }
    val offlineCount = (totalEmployees - workingCount).coerceAtLeast(0)
    val totalDistanceKm = state.employees.sumOf { it.todayDistanceKm }
    val totalWorkingMins = state.employees.sumOf { it.todayWorkingMinutes }
    val today = GeoAndTimeUtils.todayDateKey()
    val totalStopsToday = state.stops.count { it.dateKey == today }

    var selectedEmpId by remember { mutableStateOf(state.employees.firstOrNull()?.id) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // 1. Executive Hero Strip
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(126.dp)
                    .clip(RoundedCornerShape(20.dp))
                    .background(Navy950)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_hero_banner_1796562749639),
                    contentDescription = "FieldPulse Command Center",
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.horizontalGradient(
                                listOf(Navy950.copy(alpha = 0.94f), Navy900.copy(alpha = 0.65f), Color.Transparent)
                            )
                        )
                )
                Column(
                    verticalArrangement = Arrangement.Center,
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(18.dp)
                ) {
                    Text(
                        text = state.userAccount?.orgName ?: "FieldPulse Enterprise",
                        style = MaterialTheme.typography.headlineSmall,
                        color = PureWhite
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "$workingCount of $totalEmployees field staff live · ${String.format(Locale.US, "%.1f", totalDistanceKm)} km covered today",
                        style = MaterialTheme.typography.bodySmall,
                        color = Cyan400
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = "Invite Code: ${state.orgInvites.firstOrNull()?.id ?: "Generating..."}",
                        style = MaterialTheme.typography.labelSmall,
                        color = PureWhite.copy(alpha = 0.85f)
                    )
                }
            }
        }

        // 2. Top 6 Statistics Cards (3 rows x 2 cols on mobile, adapts smoothly)
        item {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    KpiMetricCard(
                        title = "Total Employees",
                        value = totalEmployees.toString(),
                        subtitle = "${state.teams.size} active teams",
                        icon = Icons.Default.Groups,
                        accentColor = Navy900,
                        modifier = Modifier.weight(1f)
                    )
                    KpiMetricCard(
                        title = "Currently Working",
                        value = workingCount.toString(),
                        subtitle = "Live GPS active",
                        icon = Icons.Default.WorkHistory,
                        accentColor = Emerald600,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    KpiMetricCard(
                        title = "Employees Offline",
                        value = offlineCount.toString(),
                        subtitle = "Off duty / logged out",
                        icon = Icons.Default.PersonOff,
                        accentColor = Slate500,
                        modifier = Modifier.weight(1f)
                    )
                    KpiMetricCard(
                        title = "Distance Today",
                        value = "${String.format(Locale.US, "%.1f", totalDistanceKm)} km",
                        subtitle = "${state.routes.count { it.dateKey == today }} routes logged",
                        icon = Icons.Default.Route,
                        accentColor = Cobalt600,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    KpiMetricCard(
                        title = "Working Hours",
                        value = GeoAndTimeUtils.formatDurationMinutes(totalWorkingMins),
                        subtitle = "Combined field hrs",
                        icon = Icons.Default.AccessTime,
                        accentColor = Sky500,
                        modifier = Modifier.weight(1f)
                    )
                    KpiMetricCard(
                        title = "Total Stops Today",
                        value = totalStopsToday.toString(),
                        subtitle = "${state.stops.count { it.dateKey == today && !it.planned }} unplanned",
                        icon = Icons.Default.PinDrop,
                        accentColor = Amber600,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        // 3. Center Interactive Live Fleet Map
        item {
            SectionHeader(
                title = "Live Workforce Map",
                subtitle = "Tap any marker to track live telemetry",
                trailing = {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Cobalt600.copy(alpha = 0.12f),
                        modifier = Modifier
                            .clickable { onOpenLiveTracking(selectedEmpId) }
                            .testTag("overview_expand_map_button")
                    ) {
                        Text(
                            text = "Full Map",
                            style = MaterialTheme.typography.labelLarge,
                            color = Cobalt600,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                        )
                    }
                }
            )
            Spacer(Modifier.height(8.dp))
            val selectedRoute = state.routes.firstOrNull { it.employeeId == selectedEmpId && it.dateKey == today }
            InteractiveFleetMap(
                employees = state.employees,
                selectedEmployeeId = selectedEmpId,
                routeWaypoints = GeoAndTimeUtils.parseWaypoints(selectedRoute?.waypoints ?: emptyList()),
                stops = state.stops.filter { it.dateKey == today },
                geofences = state.geofences,
                onSelectEmployee = { selectedEmpId = it.id },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp)
            )
        }

        // 4. Live Activity Feed
        item {
            SectionHeader(
                title = "Employee Live Activity Feed",
                subtitle = "${state.notifications.count { !it.read }} unread alerts"
            )
        }
        if (state.notifications.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
                ) {
                    Text(
                        text = "Live operational alerts (duty check-ins, geofence entries, customer visits, long stops, route deviations) appear here in real time.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            items(state.notifications.take(8), key = { it.id }) { alert ->
                ActivityAlertCard(alert = alert, onMarkRead = { viewModel.markAlertRead(alert.id) })
            }
        }

        // 5. Bottom Employee Performance Table
        item {
            SectionHeader(
                title = "Employee Performance Table",
                subtitle = "Real-time daily productivity breakdown"
            )
            Spacer(Modifier.height(8.dp))
            EmployeePerformanceTableCard(
                employees = state.employees,
                onRowClick = { onOpenLiveTracking(it.id) }
            )
        }
    }
}

@Composable
fun ActivityAlertCard(alert: AlertNotification, onMarkRead: () -> Unit) {
    val accent = when (alert.severity) {
        "CRITICAL" -> Coral600
        "WARNING" -> Amber600
        else -> Cobalt600
    }
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(14.dp))
            .clickable { if (!alert.read) onMarkRead() }
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier.padding(12.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(accent.copy(alpha = 0.12f))
            ) {
                Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = accent, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = alert.title,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    if (!alert.read) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(Cobalt600)
                        )
                    }
                }
                Text(
                    text = alert.message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = GeoAndTimeUtils.formatRelativeAge(alert.eventMillis),
                    style = MaterialTheme.typography.labelSmall,
                    color = Slate500
                )
            }
        }
    }
}

@Composable
private fun EmployeePerformanceTableCard(
    employees: List<Employee>,
    onRowClick: (Employee) -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
    ) {
        if (employees.isEmpty()) {
            Text(
                text = "No employees in roster yet. Add employees or share your invite code.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp)
            )
        } else {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(MaterialTheme.colorScheme.surfaceVariant)
                        .padding(horizontal = 12.dp, vertical = 10.dp)
                ) {
                    Text("EMPLOYEE", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(2.1f))
                    Text("KM", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(0.9f))
                    Text("VISITS", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(0.9f))
                    Text("SCORE", style = MaterialTheme.typography.labelSmall, modifier = Modifier.weight(1f))
                }
                employees.forEachIndexed { idx, emp ->
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onRowClick(emp) }
                            .padding(horizontal = 12.dp, vertical = 11.dp)
                    ) {
                        Column(modifier = Modifier.weight(2.1f)) {
                            Text(emp.fullName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(
                                "${emp.employeeCode} · ${emp.dutyStatus.replace("_", " ")}",
                                style = MaterialTheme.typography.bodySmall,
                                color = if (emp.online) Emerald600 else Slate500,
                                maxLines = 1
                            )
                        }
                        Text(
                            String.format(Locale.US, "%.1f", emp.todayDistanceKm),
                            fontFamily = JetBrainsMono,
                            fontSize = 12.sp,
                            modifier = Modifier.weight(0.9f)
                        )
                        Text(
                            emp.todayVisitsCount.toString(),
                            fontFamily = JetBrainsMono,
                            fontSize = 12.sp,
                            modifier = Modifier.weight(0.9f)
                        )
                        StatusPill(
                            label = "${emp.performanceScore}%",
                            tone = when {
                                emp.performanceScore >= 75 -> "SUCCESS"
                                emp.performanceScore >= 40 -> "WARNING"
                                else -> "OFFLINE"
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (idx < employees.lastIndex) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
            }
        }
    }
}

@Composable
fun AdminLiveTrackingScreen(
    state: FieldPulseUiState,
    initialEmployeeId: String?
) {
    var selectedEmployeeId by remember(initialEmployeeId, state.employees) {
        mutableStateOf(initialEmployeeId ?: state.employees.firstOrNull { it.online }?.id ?: state.employees.firstOrNull()?.id)
    }
    val selectedEmployee = state.employees.firstOrNull { it.id == selectedEmployeeId }
    val today = GeoAndTimeUtils.todayDateKey()
    val empRoute = state.routes.firstOrNull { it.employeeId == selectedEmployeeId && it.dateKey == today }
    val empStops = state.stops.filter { it.employeeId == selectedEmployeeId && it.dateKey == today }
    val empLocations = state.locationHistory
        .filter { it.employeeId == selectedEmployeeId }
        .take(20)

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            SectionHeader(
                title = "Live Employee GPS Tracking",
                subtitle = "${state.employees.count { it.online }} online · Real-time coordinates & location history"
            )
        }

        // Employee Selector Chips
        if (state.employees.isNotEmpty()) {
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState())
                ) {
                    state.employees.forEach { emp ->
                        FilterChip(
                            selected = emp.id == selectedEmployeeId,
                            onClick = { selectedEmployeeId = emp.id },
                            label = { Text("${emp.fullName.substringBefore(" ")} (${emp.employeeCode})") },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(if (emp.online) Emerald600 else Slate500)
                                )
                            }
                        )
                    }
                }
            }
        }

        // Large Interactive Map
        item {
            InteractiveFleetMap(
                employees = state.employees,
                selectedEmployeeId = selectedEmployeeId,
                routeWaypoints = GeoAndTimeUtils.parseWaypoints(empRoute?.waypoints ?: emptyList()),
                stops = empStops,
                geofences = state.geofences,
                focusLatLng = selectedEmployee?.let { Pair(it.lastLat, it.lastLng) },
                onSelectEmployee = { selectedEmployeeId = it.id },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(320.dp)
            )
        }

        // Selected Employee Telemetry Details Card
        if (selectedEmployee != null) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            EmployeeAvatarBadge(selectedEmployee.fullName, selectedEmployee.online)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(selectedEmployee.fullName, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${selectedEmployee.employeeCode} · ${selectedEmployee.teamName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusPill(
                                label = selectedEmployee.dutyStatus.replace("_", " "),
                                tone = selectedEmployee.dutyStatus
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Column {
                                Text("LAST GPS COORDINATES", style = MaterialTheme.typography.labelSmall, color = Slate500)
                                Text(
                                    GeoAndTimeUtils.formatCoord(selectedEmployee.lastLat, selectedEmployee.lastLng),
                                    fontFamily = JetBrainsMono,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 13.sp
                                )
                            }
                            Column(horizontalAlignment = Alignment.End) {
                                Text("UPDATED / ACCURACY", style = MaterialTheme.typography.labelSmall, color = Slate500)
                                Text(
                                    "${GeoAndTimeUtils.formatRelativeAge(selectedEmployee.lastUpdatedMillis)} · ±${selectedEmployee.lastAccuracyMeters.toInt()}m",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                        }
                        Text(
                            "Location: ${selectedEmployee.lastLocationName}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // Location History Feed with Timestamps
            item {
                SectionHeader(
                    title = "Location History Trail",
                    subtitle = "${empLocations.size} recent GPS breadcrumbs for ${selectedEmployee.fullName}"
                )
            }
            if (empLocations.isEmpty()) {
                item {
                    EmptyFeatureState(
                        title = "Awaiting GPS Breadcrumbs",
                        message = "Once ${selectedEmployee.fullName} taps Start Duty on their phone, timestamped GPS pings appear here automatically.",
                        showIllustration = false
                    )
                }
            } else {
                items(empLocations, key = { it.id }) { loc ->
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(12.dp))
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.GpsFixed, contentDescription = null, tint = Cobalt600, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(8.dp))
                                Column {
                                    Text(
                                        GeoAndTimeUtils.formatCoord(loc.latitude, loc.longitude),
                                        fontFamily = JetBrainsMono,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        "${loc.source} · ±${loc.accuracyMeters.toInt()}m · Bat ${loc.batteryPercent}%",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Text(
                                GeoAndTimeUtils.formatTime(loc.recordedAtMillis),
                                style = MaterialTheme.typography.labelSmall,
                                color = Navy900
                            )
                        }
                    }
                }
            }
        }
    }
}
