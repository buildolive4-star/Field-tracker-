package com.example.ui.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Timeline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.model.AttendanceRecord
import com.example.data.model.Employee
import com.example.data.model.RouteHistory
import com.example.ui.components.EmployeeAvatarBadge
import com.example.ui.components.EmptyFeatureState
import com.example.ui.components.InteractiveFleetMap
import com.example.ui.components.KpiMetricCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusPill
import com.example.ui.theme.Amber600
import com.example.ui.theme.Cobalt600
import com.example.ui.theme.Coral600
import com.example.ui.theme.Emerald600
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.Navy900
import com.example.ui.theme.Slate500
import com.example.util.GeoAndTimeUtils
import com.example.viewmodel.FieldPulseUiState
import com.example.viewmodel.FieldPulseViewModel
import java.util.Locale

@Composable
fun AdminEmployeesScreen(
    state: FieldPulseUiState,
    viewModel: FieldPulseViewModel,
    onTrackEmployee: (String) -> Unit
) {
    var searchQuery by remember { mutableStateOf("") }
    var editingEmployee by remember { mutableStateOf<Employee?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var inspectingEmployee by remember { mutableStateOf<Employee?>(null) }

    val filtered = remember(state.employees, searchQuery) {
        if (searchQuery.isBlank()) state.employees
        else state.employees.filter {
            it.fullName.contains(searchQuery, ignoreCase = true) ||
                it.employeeCode.contains(searchQuery, ignoreCase = true) ||
                it.teamName.contains(searchQuery, ignoreCase = true)
        }
    }

    if (showAddDialog || editingEmployee != null) {
        EmployeeFormDialog(
            existing = editingEmployee,
            teamNames = state.teams.map { it.name },
            onDismiss = {
                showAddDialog = false
                editingEmployee = null
            },
            onSave = { name, code, phone, dept, teamName, supervisor, role, shiftStart, shiftEnd ->
                val matchedTeamId = state.teams.firstOrNull { it.name == teamName }?.id ?: ""
                val editTarget = editingEmployee
                if (editTarget == null) {
                    viewModel.addEmployee(name, code, phone, dept, matchedTeamId, teamName, supervisor, role, shiftStart, shiftEnd)
                } else {
                    viewModel.updateEmployee(editTarget.id, name, phone, dept, matchedTeamId, teamName, supervisor, role, shiftStart, shiftEnd)
                }
                showAddDialog = false
                editingEmployee = null
            }
        )
    }

    inspectingEmployee?.let { emp ->
        EmployeeDetailTimelineDialog(
            employee = emp,
            state = state,
            onDismiss = { inspectingEmployee = null },
            onTrackOnMap = {
                inspectingEmployee = null
                onTrackEmployee(emp.id)
            }
        )
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            SectionHeader(
                title = "Field Workforce Directory",
                subtitle = "${state.employees.size} employees · ${state.employees.count { it.active }} active",
                trailing = {
                    Button(
                        onClick = { showAddDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.testTag("add_employee_button")
                    ) {
                        Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Add")
                    }
                }
            )
        }

        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                placeholder = { Text("Search by name, Employee ID, or team...") },
                singleLine = true,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("employee_search_input")
            )
        }

        if (filtered.isEmpty()) {
            item {
                EmptyFeatureState(
                    title = "No Employees Found",
                    message = "Add field staff profiles or share your organization invite code so employees link automatically."
                )
            }
        } else {
            items(filtered, key = { it.id }) { emp ->
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            EmployeeAvatarBadge(emp.fullName, emp.online)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(emp.fullName, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "${emp.employeeCode} · ${emp.roleTitle} · ${emp.teamName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    "Supervisor: ${emp.supervisorName} · Shift ${emp.shiftStart}-${emp.shiftEnd}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Slate500
                                )
                            }
                            StatusPill(
                                label = if (!emp.active) "INACTIVE" else emp.dutyStatus.replace("_", " "),
                                tone = if (!emp.active) "OFFLINE" else emp.dutyStatus
                            )
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                OutlinedButton(
                                    onClick = { inspectingEmployee = emp },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Icon(Icons.Default.Timeline, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Timeline", fontSize = 12.sp)
                                }
                                OutlinedButton(
                                    onClick = { onTrackEmployee(emp.id) },
                                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                                ) {
                                    Icon(Icons.Default.LocationOn, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Track", fontSize = 12.sp)
                                }
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Switch(
                                    checked = emp.active,
                                    onCheckedChange = { viewModel.toggleEmployeeActive(emp.id, it) }
                                )
                                IconButton(onClick = { editingEmployee = emp }) {
                                    Icon(Icons.Default.Edit, contentDescription = "Edit employee", tint = Cobalt600)
                                }
                                if (emp.userId != state.userAccount?.userId) {
                                    IconButton(onClick = { viewModel.deleteEmployee(emp.id) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Delete employee", tint = Coral600)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmployeeFormDialog(
    existing: Employee?,
    teamNames: List<String>,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String, String, String, String, String, String) -> Unit
) {
    var fullName by remember { mutableStateOf(existing?.fullName ?: "") }
    var empCode by remember { mutableStateOf(existing?.employeeCode ?: "EMP-${(101..999).random()}") }
    var phone by remember { mutableStateOf(existing?.phone ?: "") }
    var department by remember { mutableStateOf(existing?.department ?: "Field Sales") }
    var teamName by remember { mutableStateOf(existing?.teamName ?: teamNames.firstOrNull() ?: "Core Field Team") }
    var supervisor by remember { mutableStateOf(existing?.supervisorName ?: "Operations Lead") }
    var roleTitle by remember { mutableStateOf(existing?.roleTitle ?: "Field Executive") }
    var shiftStart by remember { mutableStateOf(existing?.shiftStart ?: "09:00") }
    var shiftEnd by remember { mutableStateOf(existing?.shiftEnd ?: "18:00") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Field Employee" else "Edit Employee Profile") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = fullName,
                    onValueChange = { fullName = it },
                    label = { Text("Full Name *") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("emp_form_name")
                )
                OutlinedTextField(
                    value = empCode,
                    onValueChange = { empCode = it },
                    label = { Text("Employee ID *") },
                    enabled = existing == null,
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("emp_form_code")
                )
                OutlinedTextField(
                    value = phone,
                    onValueChange = { phone = it },
                    label = { Text("Mobile Number") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = department,
                        onValueChange = { department = it },
                        label = { Text("Department") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = roleTitle,
                        onValueChange = { roleTitle = it },
                        label = { Text("Role") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = teamName,
                        onValueChange = { teamName = it },
                        label = { Text("Team") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = supervisor,
                        onValueChange = { supervisor = it },
                        label = { Text("Supervisor") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = shiftStart,
                        onValueChange = { shiftStart = it },
                        label = { Text("Shift Start (HH:mm)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = shiftEnd,
                        onValueChange = { shiftEnd = it },
                        label = { Text("Shift End (HH:mm)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(fullName, empCode, phone, department, teamName, supervisor, roleTitle, shiftStart, shiftEnd) },
                enabled = fullName.isNotBlank() && empCode.isNotBlank(),
                modifier = Modifier.testTag("emp_form_save")
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun EmployeeDetailTimelineDialog(
    employee: Employee,
    state: FieldPulseUiState,
    onDismiss: () -> Unit,
    onTrackOnMap: () -> Unit
) {
    val stops = state.stops.filter { it.employeeId == employee.id }.take(6)
    val visits = state.customerVisits.filter { it.employeeId == employee.id }.take(6)
    val att = state.attendance.filter { it.employeeId == employee.id }.take(5)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("${employee.fullName} (${employee.employeeCode})") },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Text(
                    "Work: ${GeoAndTimeUtils.formatDurationMinutes(employee.todayWorkingMinutes)} · Dist: ${String.format(Locale.US, "%.1f", employee.todayDistanceKm)} km · Score: ${employee.performanceScore}/100",
                    style = MaterialTheme.typography.labelMedium,
                    color = Cobalt600
                )
                HorizontalDivider()
                Text("Recent Attendance (${att.size})", style = MaterialTheme.typography.titleSmall)
                if (att.isEmpty()) Text("No attendance logs yet", style = MaterialTheme.typography.bodySmall, color = Slate500)
                att.forEach { a ->
                    Text(
                        "${a.dateKey}: ${GeoAndTimeUtils.formatTime(a.dutyStartMillis)} → ${GeoAndTimeUtils.formatTime(a.dutyEndMillis)} (${a.workingMinutes}m)",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                HorizontalDivider()
                Text("Detected Stops (${stops.size})", style = MaterialTheme.typography.titleSmall)
                if (stops.isEmpty()) Text("No stops logged yet", style = MaterialTheme.typography.bodySmall, color = Slate500)
                stops.forEach { s ->
                    Text(
                        "${GeoAndTimeUtils.formatTime(s.arrivalMillis)} · ${s.locationName} (${s.durationMinutes}m wait)",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                HorizontalDivider()
                Text("Customer Visits (${visits.size})", style = MaterialTheme.typography.titleSmall)
                if (visits.isEmpty()) Text("No customer visits yet", style = MaterialTheme.typography.bodySmall, color = Slate500)
                visits.forEach { v ->
                    Text(
                        "${v.customerName} · ${v.status} (${v.durationMinutes}m)",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        },
        confirmButton = {
            Button(onClick = onTrackOnMap) { Text("Track Live") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Close") }
        }
    )
}

@Composable
fun AdminAttendanceScreen(state: FieldPulseUiState) {
    val today = GeoAndTimeUtils.todayDateKey()
    val presentToday = state.attendance.count { it.dateKey == today }
    val lateToday = state.attendance.count { it.dateKey == today && it.lateMinutes > 10L }
    val totalBreakMins = state.attendance.filter { it.dateKey == today }.sumOf { it.breakMinutes }
    val attendanceDaysByEmp = remember(state.attendance) {
        state.attendance.groupBy { it.employeeName }.mapValues { (_, list) ->
            list.map { it.dateKey }.distinct().size
        }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            SectionHeader(
                title = "Employee Attendance Management",
                subtitle = "Daily duty check-ins, breaks, late arrivals, early departures & monthly days"
            )
        }
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                KpiMetricCard(
                    title = "Present Today",
                    value = presentToday.toString(),
                    subtitle = "Checked in on $today",
                    icon = Icons.Default.Schedule,
                    accentColor = Emerald600,
                    modifier = Modifier.weight(1f)
                )
                KpiMetricCard(
                    title = "Late Arrivals",
                    value = lateToday.toString(),
                    subtitle = "Total break: ${totalBreakMins}m",
                    icon = Icons.Default.Add,
                    accentColor = Amber600,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Monthly Attendance Summary Chips
        if (attendanceDaysByEmp.isNotEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Monthly Attendance Days", style = MaterialTheme.typography.titleSmall)
                        attendanceDaysByEmp.forEach { (name, days) ->
                            Row(
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(name, style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    "$days days present",
                                    fontFamily = JetBrainsMono,
                                    fontWeight = FontWeight.SemiBold,
                                    fontSize = 12.sp,
                                    color = Cobalt600
                                )
                            }
                        }
                    }
                }
            }
        }

        if (state.attendance.isEmpty()) {
            item {
                EmptyFeatureState(
                    title = "No Attendance Records Yet",
                    message = "Attendance logs are recorded automatically whenever an employee taps Start Duty or End Duty."
                )
            }
        } else {
            items(state.attendance, key = { it.id }) { att ->
                AttendanceCard(att)
            }
        }
    }
}

@Composable
private fun AttendanceCard(att: AttendanceRecord) {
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
                    Text(att.employeeName, style = MaterialTheme.typography.titleMedium)
                    Text(att.dateKey, style = MaterialTheme.typography.labelSmall, color = Slate500)
                }
                StatusPill(att.status.replace("_", " "), att.status)
            }
            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Column {
                    Text("START DUTY", style = MaterialTheme.typography.labelSmall, color = Slate500)
                    Text(GeoAndTimeUtils.formatTime(att.dutyStartMillis), fontFamily = JetBrainsMono, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                Column {
                    Text("END DUTY", style = MaterialTheme.typography.labelSmall, color = Slate500)
                    Text(GeoAndTimeUtils.formatTime(att.dutyEndMillis), fontFamily = JetBrainsMono, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text("WORK / BREAK", style = MaterialTheme.typography.labelSmall, color = Slate500)
                    Text(
                        "${GeoAndTimeUtils.formatDurationMinutes(att.workingMinutes)} / ${att.breakMinutes}m",
                        fontFamily = JetBrainsMono,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = Navy900
                    )
                }
            }
            if (att.lateMinutes > 0L || att.earlyDepartureMinutes > 0L) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (att.lateMinutes > 0L) StatusPill("Late +${att.lateMinutes}m", "LATE")
                    if (att.earlyDepartureMinutes > 0L) StatusPill("Early -${att.earlyDepartureMinutes}m", "WARNING")
                }
            }
        }
    }
}

@Composable
fun AdminRouteHistoryScreen(state: FieldPulseUiState) {
    val availableDates = remember(state.routes) {
        (listOf(GeoAndTimeUtils.todayDateKey()) + state.routes.map { it.dateKey }).distinct().sortedDescending()
    }
    var selectedDate by remember(availableDates) { mutableStateOf(availableDates.first()) }
    val routesForDate = state.routes.filter { it.dateKey == selectedDate }
    var selectedRouteId by remember(routesForDate) { mutableStateOf(routesForDate.firstOrNull()?.id) }
    val selectedRoute = routesForDate.firstOrNull { it.id == selectedRouteId } ?: routesForDate.firstOrNull()

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            SectionHeader(
                title = "Route Tracking & History",
                subtitle = "Date-wise GPS polylines, KM travelled, estimated vs actual time & deviations"
            )
        }

        // Date Filter Row
        item {
            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
            ) {
                availableDates.forEach { date ->
                    FilterChip(
                        selected = date == selectedDate,
                        onClick = { selectedDate = date },
                        label = { Text(date) }
                    )
                }
            }
        }

        // Route Map Replay
        item {
            val waypoints = GeoAndTimeUtils.parseWaypoints(selectedRoute?.waypoints ?: emptyList())
            val stopsForRoute = state.stops.filter {
                it.dateKey == selectedDate && (selectedRoute == null || it.employeeId == selectedRoute.employeeId)
            }
            InteractiveFleetMap(
                employees = state.employees.filter { selectedRoute == null || it.id == selectedRoute.employeeId },
                selectedEmployeeId = selectedRoute?.employeeId,
                routeWaypoints = waypoints,
                stops = stopsForRoute,
                geofences = state.geofences,
                focusLatLng = waypoints.lastOrNull(),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(260.dp)
            )
        }

        if (routesForDate.isEmpty()) {
            item {
                EmptyFeatureState(
                    title = "No Routes Recorded on $selectedDate",
                    message = "Routes are built automatically from live GPS waypoints while employees are on duty.",
                    showIllustration = false
                )
            }
        } else {
            items(routesForDate, key = { it.id }) { route ->
                RouteDetailCard(
                    route = route,
                    selected = route.id == selectedRoute?.id,
                    onClick = { selectedRouteId = route.id }
                )
            }
        }
    }
}

@Composable
private fun RouteDetailCard(
    route: RouteHistory,
    selected: Boolean,
    onClick: () -> Unit
) {
    Card(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .fillMaxWidth()
            .border(
                width = if (selected) 2.dp else 1.dp,
                color = if (selected) Cobalt600 else MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(16.dp)
            )
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Route, contentDescription = null, tint = Cobalt600, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(route.employeeName, style = MaterialTheme.typography.titleMedium)
                }
                StatusPill(route.status, route.status)
            }
            Text(
                "Start: ${route.startLocationName} (${GeoAndTimeUtils.formatTime(route.startedAtMillis)})",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                "End: ${route.endLocationName} (${if (route.endedAtMillis > 0) GeoAndTimeUtils.formatTime(route.endedAtMillis) else "Ongoing"})",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                Text(
                    "${String.format(Locale.US, "%.2f", route.distanceKm)} km",
                    fontFamily = JetBrainsMono,
                    fontWeight = FontWeight.Bold,
                    color = Navy900,
                    fontSize = 13.sp
                )
                Text(
                    "Actual ${route.travelMinutes}m · Est ${route.estimatedMinutes}m",
                    fontFamily = JetBrainsMono,
                    fontSize = 12.sp,
                    color = Slate500
                )
                Text(
                    "${route.stopsCount} stops",
                    fontFamily = JetBrainsMono,
                    fontSize = 12.sp,
                    color = Amber600
                )
            }
            if (route.deviationKm > 0.5) {
                StatusPill("Deviation: ${String.format(Locale.US, "%.1f", route.deviationKm)} km", "WARNING")
            }
        }
    }
}
