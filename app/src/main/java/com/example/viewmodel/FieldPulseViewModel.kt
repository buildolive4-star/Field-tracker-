package com.example.viewmodel

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.util.Log
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.local.PendingLocationDao
import com.example.data.local.PendingLocationEntity
import com.example.data.model.AlertEventType
import com.example.data.model.AlertNotification
import com.example.data.model.AlertSeverity
import com.example.data.model.AttendanceRecord
import com.example.data.model.BreakRecord
import com.example.data.model.CoAdminAccount
import com.example.data.model.CoAdminSession
import com.example.data.model.CustomerVisit
import com.example.data.model.DailyReport
import com.example.data.model.DutyStatus
import com.example.data.model.Employee
import com.example.data.model.EmployeeStop
import com.example.data.model.GeofenceType
import com.example.data.model.GeofenceZone
import com.example.data.model.LocationPoint
import com.example.data.model.OrgInvite
import com.example.data.model.RouteHistory
import com.example.data.model.StopType
import com.example.data.model.Team
import com.example.data.model.UserAccount
import com.example.data.model.VisitStatus
import com.example.data.model.WorkspaceMode
import com.example.data.repository.FieldPulseReadRepository
import com.example.data.repository.FieldPulseWriteRepository
import com.example.export.ReportTableData
import com.example.export.ReportType
import com.example.location.FieldTrackingService
import com.example.location.LiveGpsFix
import com.example.location.LocationTelemetryBus
import com.example.util.CoAdminCrypto
import com.example.util.GeoAndTimeUtils
import com.google.firebase.firestore.FirebaseFirestoreException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.util.Locale

data class FieldPulseUiState(
    val isLoading: Boolean = true,
    val errorMessage: String? = null,
    val statusBanner: String? = null,
    val userAccount: UserAccount? = null,
    val orgInvites: List<OrgInvite> = emptyList(),
    val employees: List<Employee> = emptyList(),
    val teams: List<Team> = emptyList(),
    val attendance: List<AttendanceRecord> = emptyList(),
    val locationHistory: List<LocationPoint> = emptyList(),
    val routes: List<RouteHistory> = emptyList(),
    val stops: List<EmployeeStop> = emptyList(),
    val breaks: List<BreakRecord> = emptyList(),
    val customerVisits: List<CustomerVisit> = emptyList(),
    val geofences: List<GeofenceZone> = emptyList(),
    val notifications: List<AlertNotification> = emptyList(),
    val dailyReports: List<DailyReport> = emptyList(),
    val coAdmins: List<CoAdminAccount> = emptyList(),
    val myCoAdminRecord: CoAdminAccount? = null,
    val myCoAdminSession: CoAdminSession? = null,
    val forcedRevocationMessage: String? = null,
    val pendingOfflineCount: Int = 0,
    val isNetworkOnline: Boolean = true,
    val latestFix: LiveGpsFix? = null,
    val gpsSignalStatus: String = "Idle",
    val isTrackingServiceActive: Boolean = false,
    val dutyElapsedSeconds: Long = 0L,
    val batterySaverTracking: Boolean = false
) {
    val isMainAdmin: Boolean
        get() = CoAdminCrypto.isMainAdminEmail(userAccount?.email)

    val isActiveCoAdmin: Boolean
        get() = !isMainAdmin &&
            myCoAdminSession != null &&
            myCoAdminSession.active &&
            myCoAdminRecord != null &&
            myCoAdminRecord.active &&
            myCoAdminSession.passwordVersion == myCoAdminRecord.passwordVersion

    val isOrgOwner: Boolean
        get() = isMainAdmin || isActiveCoAdmin

    val effectiveOrgId: String
        get() = when {
            isMainAdmin -> userAccount?.userId ?: ""
            isActiveCoAdmin -> myCoAdminSession?.orgId ?: ""
            else -> userAccount?.orgId ?: ""
        }

    val hasPendingCoAdminInvite: Boolean
        get() = !isMainAdmin && myCoAdminRecord != null && myCoAdminRecord.active && !isActiveCoAdmin

    val wasRevokedAsCoAdmin: Boolean
        get() = !isMainAdmin && myCoAdminRecord != null && !myCoAdminRecord.active

    val activeMode: WorkspaceMode
        get() = if (userAccount?.workspaceMode == WorkspaceMode.EMPLOYEE.name || !isOrgOwner) {
            WorkspaceMode.EMPLOYEE
        } else {
            WorkspaceMode.ADMIN
        }

    val myEmployee: Employee?
        get() {
            val uid = userAccount?.userId ?: return null
            val linkedId = userAccount.linkedEmployeeId
            return employees.firstOrNull { it.id == linkedId }
                ?: employees.firstOrNull { it.userId == uid }
        }

    val activeAttendance: AttendanceRecord?
        get() {
            val empId = myEmployee?.id ?: return null
            val today = GeoAndTimeUtils.todayDateKey()
            return attendance.firstOrNull {
                it.employeeId == empId && it.dateKey == today && it.status != "COMPLETED"
            }
        }

    val activeRoute: RouteHistory?
        get() {
            val empId = myEmployee?.id ?: return null
            val today = GeoAndTimeUtils.todayDateKey()
            return routes.firstOrNull {
                it.employeeId == empId && it.dateKey == today && it.status == "ACTIVE"
            }
        }

    val activeBreak: BreakRecord?
        get() {
            val empId = myEmployee?.id ?: return null
            return breaks.firstOrNull { it.employeeId == empId && it.active }
        }

    val activeVisit: CustomerVisit?
        get() {
            val empId = myEmployee?.id ?: return null
            return customerVisits.firstOrNull {
                it.employeeId == empId && it.status == VisitStatus.CHECKED_IN.name
            }
        }
}

@OptIn(ExperimentalCoroutinesApi::class)
class FieldPulseViewModel(
    private val currentUserId: String,
    private val readRepo: FieldPulseReadRepository,
    private val writeRepo: FieldPulseWriteRepository,
    private val pendingLocationDao: PendingLocationDao,
    private val appContext: Context
) : ViewModel() {

    private val _statusBanner = MutableStateFlow<String?>(null)
    private val _errorBanner = MutableStateFlow<String?>(null)
    private val _forcedRevocationMessage = MutableStateFlow<String?>(null)
    private val _networkOnline = MutableStateFlow(checkCurrentNetwork())
    private val _dutyElapsedSeconds = MutableStateFlow(0L)
    private val _batterySaver = MutableStateFlow(false)
    private var hadVerifiedCoAdminSession = false

    // Runtime geospatial tracking state
    private var lastFixLat: Double = 0.0
    private var lastFixLng: Double = 0.0
    private var cumulativeDistanceKm: Double = 0.0
    private var sessionWaypoints = mutableListOf<String>()
    private var stationaryAnchorLat: Double = 0.0
    private var stationaryAnchorLng: Double = 0.0
    private var stationarySinceMillis: Long = 0L
    private var activeStopDocId: String? = null
    private var longStopAlertSent: Boolean = false
    private var routeDeviationAlertSent: Boolean = false
    private val activeGeofenceEntries = mutableMapOf<String, Long>() // geofenceId -> enteredMillis

    private val connectivityManager =
        appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) {
            _networkOnline.value = true
            syncPendingLocations()
        }

        override fun onLost(network: Network) {
            _networkOnline.value = checkCurrentNetwork()
        }
    }

    private fun <T> Flow<T>.safeCatch(fallback: T, label: String): Flow<T> = this.catch { error ->
        val firestoreError = generateSequence(error) { it.cause }
            .filterIsInstance<FirebaseFirestoreException>()
            .firstOrNull()
        if (firestoreError == null && error is CancellationException) throw error
        val root = firestoreError ?: error
        Log.w(TAG, "Stream error ($label): ${root.message}", root)
        _errorBanner.value = root.localizedMessage ?: "Failed to sync $label"
        emit(fallback)
    }

    private val userAccountFlow: Flow<UserAccount?> =
        readRepo.observeUserAccount(currentUserId).safeCatch(null, "profile")

    private val authContextFlow: Flow<AuthRoleContext> = userAccountFlow.flatMapLatest { account ->
        if (account == null) {
            flowOf(AuthRoleContext(account = null, loaded = false))
        } else {
            val isMain = CoAdminCrypto.isMainAdminEmail(account.email)
            if (isMain) {
                flowOf(AuthRoleContext(account = account, loaded = true))
            } else {
                combine(
                    readRepo.observeMyCoAdminRecord(account.email).safeCatch(null, "co_admin_record"),
                    readRepo.observeMyCoAdminSession(currentUserId).safeCatch(null, "co_admin_session")
                ) { myRec, mySess ->
                    val activeCoAdmin = mySess != null &&
                        mySess.active &&
                        myRec != null &&
                        myRec.active &&
                        mySess.passwordVersion == myRec.passwordVersion

                    if (activeCoAdmin) {
                        hadVerifiedCoAdminSession = true
                    } else if (
                        hadVerifiedCoAdminSession ||
                        (account.workspaceMode == WorkspaceMode.ADMIN.name && myRec != null && !myRec.active)
                    ) {
                        FieldTrackingService.stop(appContext)
                        if (_forcedRevocationMessage.value == null) {
                            _forcedRevocationMessage.value =
                                "Your Co-Admin access was revoked or updated by Main Admin (${CoAdminCrypto.MAIN_ADMIN_EMAIL}). You have been logged out immediately."
                        }
                    }

                    AuthRoleContext(
                        account = account,
                        loaded = true,
                        myCoAdminRecord = myRec,
                        myCoAdminSession = mySess
                    )
                }
            }
        }
    }

    private val coreCollectionsFlow = authContextFlow.flatMapLatest { ctx ->
        val account = ctx.account
        if (account == null || account.orgId.isBlank()) {
            flowOf(
                CoreCollections(
                    account = account,
                    loaded = ctx.loaded,
                    myCoAdminRecord = ctx.myCoAdminRecord,
                    myCoAdminSession = ctx.myCoAdminSession
                )
            )
        } else {
            val isMain = CoAdminCrypto.isMainAdminEmail(account.email)
            val isActiveCoAdmin = !isMain &&
                ctx.myCoAdminSession != null &&
                ctx.myCoAdminSession.active &&
                ctx.myCoAdminRecord != null &&
                ctx.myCoAdminRecord.active &&
                ctx.myCoAdminSession.passwordVersion == ctx.myCoAdminRecord.passwordVersion

            val hasAdminScope = isMain || isActiveCoAdmin
            val orgId = when {
                isMain -> account.userId
                isActiveCoAdmin -> ctx.myCoAdminSession!!.orgId
                else -> account.orgId
            }

            val f1 = combine(
                readRepo.observeEmployees(orgId, hasAdminScope).safeCatch(emptyList(), "employees"),
                readRepo.observeTeams(orgId, hasAdminScope).safeCatch(emptyList(), "teams"),
                readRepo.observeAttendance(orgId, hasAdminScope).safeCatch(emptyList(), "attendance"),
                readRepo.observeLocationHistory(orgId, hasAdminScope).safeCatch(emptyList(), "locations"),
                readRepo.observeRoutes(orgId, hasAdminScope).safeCatch(emptyList(), "routes")
            ) { emps, teams, att, locs, routes ->
                GroupA(emps, teams, att, locs, routes)
            }
            val f2 = combine(
                readRepo.observeStops(orgId, hasAdminScope).safeCatch(emptyList(), "stops"),
                readRepo.observeBreaks(orgId, hasAdminScope).safeCatch(emptyList(), "breaks"),
                readRepo.observeCustomerVisits(orgId, hasAdminScope).safeCatch(emptyList(), "visits"),
                readRepo.observeGeofences(orgId, hasAdminScope).safeCatch(emptyList(), "geofences"),
                readRepo.observeNotifications(orgId, hasAdminScope).safeCatch(emptyList(), "notifications")
            ) { stops, breaks, visits, fences, alerts ->
                GroupB(stops, breaks, visits, fences, alerts)
            }
            val invitesFlow = if (hasAdminScope) {
                readRepo.observeOrgInvites(orgId).safeCatch(emptyList(), "invites")
            } else {
                flowOf(emptyList())
            }
            val coAdminsFlow = if (isMain) {
                readRepo.observeCoAdminsForMainAdmin(orgId).safeCatch(emptyList(), "co_admins")
            } else {
                flowOf(emptyList())
            }
            val reportsFlow = readRepo.observeDailyReports(orgId, hasAdminScope).safeCatch(emptyList(), "reports")

            combine(f1, f2, invitesFlow, reportsFlow, coAdminsFlow) { a, b, invites, reports, coAdmins ->
                CoreCollections(
                    account = account,
                    loaded = true,
                    orgInvites = invites,
                    employees = a.employees,
                    teams = a.teams,
                    attendance = a.attendance,
                    locations = a.locations,
                    routes = a.routes,
                    stops = b.stops,
                    breaks = b.breaks,
                    visits = b.visits,
                    geofences = b.geofences,
                    notifications = b.notifications,
                    dailyReports = reports,
                    coAdmins = coAdmins,
                    myCoAdminRecord = ctx.myCoAdminRecord,
                    myCoAdminSession = ctx.myCoAdminSession
                )
            }
        }
    }

    private val telemetryStateFlow = combine(
        pendingLocationDao.observePendingCount(),
        _networkOnline,
        LocationTelemetryBus.latestFix,
        LocationTelemetryBus.gpsSignalStatus,
        LocationTelemetryBus.isTrackingActive
    ) { pending, online, fix, signal, tracking ->
        TelemetrySnapshot(pending, online, fix, signal, tracking)
    }

    private val uiBannerFlow = combine(_statusBanner, _errorBanner, _batterySaver, _forcedRevocationMessage) {
        status, err, saver, revoked -> BannerTuple(status, err, saver, revoked)
    }

    val uiState: StateFlow<FieldPulseUiState> = combine(
        coreCollectionsFlow,
        telemetryStateFlow,
        _dutyElapsedSeconds,
        uiBannerFlow
    ) { core, tele, elapsed, banners ->
        FieldPulseUiState(
            isLoading = !core.loaded,
            errorMessage = banners.error,
            statusBanner = banners.status,
            userAccount = core.account,
            orgInvites = core.orgInvites,
            employees = core.employees,
            teams = core.teams,
            attendance = core.attendance,
            locationHistory = core.locations,
            routes = core.routes,
            stops = core.stops,
            breaks = core.breaks,
            customerVisits = core.visits,
            geofences = core.geofences,
            notifications = core.notifications,
            dailyReports = core.dailyReports,
            coAdmins = core.coAdmins,
            myCoAdminRecord = core.myCoAdminRecord,
            myCoAdminSession = core.myCoAdminSession,
            forcedRevocationMessage = banners.revokedMsg,
            pendingOfflineCount = tele.pendingOfflineCount,
            isNetworkOnline = tele.isOnline,
            latestFix = tele.latestFix,
            gpsSignalStatus = tele.signalStatus,
            isTrackingServiceActive = tele.isTracking,
            dutyElapsedSeconds = elapsed,
            batterySaverTracking = banners.batterySaver
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000L),
        initialValue = FieldPulseUiState(isLoading = true)
    )

    init {
        viewModelScope.launch {
            val res = writeRepo.ensureUserBootstrap()
            res.onFailure { e -> _errorBanner.value = e.localizedMessage ?: "Failed to initialize profile" }
        }
        runCatching { connectivityManager?.registerDefaultNetworkCallback(networkCallback) }
        observeLiveGpsFixes()
        startDutyClockLoop()
    }

    private fun checkCurrentNetwork(): Boolean {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return true
        val active = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(active) ?: return false
        return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
    }

    private fun startDutyClockLoop() {
        viewModelScope.launch {
            while (true) {
                val activeAtt = uiState.value.activeAttendance
                if (activeAtt != null && activeAtt.dutyStartMillis > 0L) {
                    _dutyElapsedSeconds.value =
                        ((System.currentTimeMillis() - activeAtt.dutyStartMillis) / 1000L).coerceAtLeast(0L)
                } else {
                    _dutyElapsedSeconds.value = 0L
                }
                delay(1000L)
            }
        }
    }

    private fun observeLiveGpsFixes() {
        viewModelScope.launch {
            LocationTelemetryBus.fixEvents.collect { fix ->
                processIncomingGpsFix(fix)
            }
        }
    }

    private suspend fun processIncomingGpsFix(fix: LiveGpsFix) {
        val state = uiState.value
        val account = state.userAccount ?: return
        val employee = state.myEmployee ?: return
        val activeAtt = state.activeAttendance ?: return // Track strictly during authorized duty hours!

        val prevLat = lastFixLat
        val prevLng = lastFixLng
        if (prevLat != 0.0 || prevLng != 0.0) {
            val stepMeters = GeoAndTimeUtils.distanceMeters(prevLat, prevLng, fix.latitude, fix.longitude)
            if (stepMeters in 4.0..5000.0) {
                cumulativeDistanceKm += stepMeters / 1000.0
            }
        } else {
            cumulativeDistanceKm = state.activeRoute?.distanceKm ?: employee.todayDistanceKm
            sessionWaypoints = state.activeRoute?.waypoints?.toMutableList() ?: mutableListOf()
        }
        lastFixLat = fix.latitude
        lastFixLng = fix.longitude

        val wp = String.format(Locale.US, "%.5f,%.5f", fix.latitude, fix.longitude)
        if (sessionWaypoints.lastOrNull() != wp) {
            sessionWaypoints.add(wp)
            if (sessionWaypoints.size > 120) {
                sessionWaypoints = sessionWaypoints.takeLast(120).toMutableList()
            }
        }

        // Geofence detection (entry / exit + time inside)
        var insideGeofenceName: String? = null
        state.geofences.filter { it.active }.forEach { fence ->
            val dist = GeoAndTimeUtils.distanceMeters(fix.latitude, fix.longitude, fence.latitude, fence.longitude)
            val isInside = dist <= fence.radiusMeters.toDouble()
            val wasInsideAt = activeGeofenceEntries[fence.id]
            if (isInside) {
                insideGeofenceName = fence.name
                if (wasInsideAt == null) {
                    activeGeofenceEntries[fence.id] = fix.timestampMillis
                    writeRepo.incrementGeofenceStats(fence.id, addEntry = true, addMinutes = 0L)
                    writeRepo.sendNotification(
                        orgId = account.orgId,
                        employeeId = employee.id,
                        employeeName = employee.fullName,
                        eventType = AlertEventType.GEOFENCE_ENTER,
                        title = "Arrived at ${fence.name}",
                        message = "${employee.fullName} entered ${fence.fenceType.lowercase()} geofence (${fence.radiusMeters}m)",
                        severity = AlertSeverity.INFO
                    )
                }
            } else if (wasInsideAt != null) {
                activeGeofenceEntries.remove(fence.id)
                val minsInside = ((fix.timestampMillis - wasInsideAt) / 60000L).coerceAtLeast(1L)
                writeRepo.incrementGeofenceStats(fence.id, addEntry = false, addMinutes = minsInside)
                writeRepo.sendNotification(
                    orgId = account.orgId,
                    employeeId = employee.id,
                    employeeName = employee.fullName,
                    eventType = AlertEventType.GEOFENCE_EXIT,
                    title = "Departed ${fence.name}",
                    message = "${employee.fullName} exited ${fence.name} after ${minsInside}m inside",
                    severity = AlertSeverity.INFO
                )
            }
        }

        val locationLabel = insideGeofenceName ?: GeoAndTimeUtils.formatCoord(fix.latitude, fix.longitude)

        // Automatic Stop & Waiting Time Detection
        val stopRadius = account.stopRadiusMeters.toDouble().coerceAtLeast(15.0)
        val stopMinMins = account.stopMinMinutes.toLong().coerceAtLeast(1L)
        if (stationaryAnchorLat == 0.0 && stationaryAnchorLng == 0.0) {
            stationaryAnchorLat = fix.latitude
            stationaryAnchorLng = fix.longitude
            stationarySinceMillis = fix.timestampMillis
        } else {
            val drift = GeoAndTimeUtils.distanceMeters(stationaryAnchorLat, stationaryAnchorLng, fix.latitude, fix.longitude)
            if (drift <= stopRadius) {
                val minsStopped = (fix.timestampMillis - stationarySinceMillis) / 60000L
                if (minsStopped >= stopMinMins) {
                    val isPlanned = insideGeofenceName != null || state.activeVisit != null
                    val stopType = when {
                        state.activeVisit != null -> StopType.CUSTOMER_VISIT
                        minsStopped >= 20L -> StopType.LONG_STOP
                        !isPlanned -> StopType.UNPLANNED
                        else -> StopType.WAITING
                    }
                    val stopRes = writeRepo.createOrUpdateStop(
                        existingStopId = activeStopDocId,
                        orgId = account.orgId,
                        employeeId = employee.id,
                        employeeName = employee.fullName,
                        locationName = locationLabel,
                        latitude = stationaryAnchorLat,
                        longitude = stationaryAnchorLng,
                        arrivalMillis = stationarySinceMillis,
                        departureMillis = 0L,
                        durationMinutes = minsStopped,
                        stopType = stopType,
                        planned = isPlanned,
                        active = true
                    )
                    stopRes.onSuccess { activeStopDocId = it }

                    if (minsStopped >= 20L && !longStopAlertSent) {
                        longStopAlertSent = true
                        writeRepo.sendNotification(
                            orgId = account.orgId,
                            employeeId = employee.id,
                            employeeName = employee.fullName,
                            eventType = AlertEventType.LONG_STOP,
                            title = "Long Stop Detected (${minsStopped}m)",
                            message = "${employee.fullName} stationary at $locationLabel for ${minsStopped}m",
                            severity = AlertSeverity.WARNING
                        )
                    }
                }
            } else {
                // Employee started moving again -> close active stop
                activeStopDocId?.let { stopId ->
                    val finalMins = ((fix.timestampMillis - stationarySinceMillis) / 60000L).coerceAtLeast(1L)
                    writeRepo.createOrUpdateStop(
                        existingStopId = stopId,
                        orgId = account.orgId,
                        employeeId = employee.id,
                        employeeName = employee.fullName,
                        locationName = locationLabel,
                        latitude = stationaryAnchorLat,
                        longitude = stationaryAnchorLng,
                        arrivalMillis = stationarySinceMillis,
                        departureMillis = fix.timestampMillis,
                        durationMinutes = finalMins,
                        stopType = if (finalMins >= 20L) StopType.LONG_STOP else StopType.WAITING,
                        planned = insideGeofenceName != null,
                        active = false
                    )
                }
                activeStopDocId = null
                longStopAlertSent = false
                stationaryAnchorLat = fix.latitude
                stationaryAnchorLng = fix.longitude
                stationarySinceMillis = fix.timestampMillis
            }
        }

        // Route deviation check
        val activeRoute = state.activeRoute
        val directKm = if (activeRoute != null && (activeRoute.startLat != 0.0 || activeRoute.startLng != 0.0)) {
            GeoAndTimeUtils.distanceKm(activeRoute.startLat, activeRoute.startLng, fix.latitude, fix.longitude)
        } else 0.0
        val deviationKm = if (cumulativeDistanceKm > 2.0 && cumulativeDistanceKm > directKm * 1.4) {
            (cumulativeDistanceKm - directKm * 1.3).coerceAtLeast(0.0)
        } else 0.0
        if (deviationKm > 1.5 && !routeDeviationAlertSent) {
            routeDeviationAlertSent = true
            writeRepo.sendNotification(
                orgId = account.orgId,
                employeeId = employee.id,
                employeeName = employee.fullName,
                eventType = AlertEventType.ROUTE_DEVIATION,
                title = "Route Deviation Alert",
                message = "${employee.fullName} deviated ${String.format(Locale.US, "%.1f", deviationKm)} km from optimal path",
                severity = AlertSeverity.WARNING
            )
        }

        val today = GeoAndTimeUtils.todayDateKey(fix.timestampMillis)
        val empStopsToday = state.stops.filter { it.employeeId == employee.id && it.dateKey == today }
        val waitingMins = empStopsToday.sumOf { it.durationMinutes }
        val workingMins = ((fix.timestampMillis - activeAtt.dutyStartMillis) / 60000L - activeAtt.breakMinutes).coerceAtLeast(0L)
        val travelMins = (workingMins - waitingMins).coerceAtLeast(0L)
        val visitsCount = state.customerVisits.count { it.employeeId == employee.id && it.dateKey == today }.toLong()

        if (!_networkOnline.value) {
            pendingLocationDao.insert(
                PendingLocationEntity(
                    orgId = account.orgId,
                    userId = currentUserId,
                    employeeId = employee.id,
                    dateKey = today,
                    latitude = fix.latitude,
                    longitude = fix.longitude,
                    accuracyMeters = fix.accuracyMeters,
                    speedMps = fix.speedMps,
                    source = fix.source,
                    batteryPercent = fix.batteryPercent,
                    recordedAtMillis = fix.timestampMillis
                )
            )
            return
        }

        val writeRes = writeRepo.recordLocationFix(
            orgId = account.orgId,
            employeeId = employee.id,
            routeId = activeRoute?.id,
            latitude = fix.latitude,
            longitude = fix.longitude,
            accuracyMeters = fix.accuracyMeters,
            speedMps = fix.speedMps,
            source = fix.source,
            batteryPercent = fix.batteryPercent,
            recordedAtMillis = fix.timestampMillis,
            locationName = locationLabel,
            cumulativeDistanceKm = cumulativeDistanceKm,
            workingMinutes = workingMins,
            travelMinutes = travelMins,
            waitingMinutes = waitingMins,
            stopsCount = empStopsToday.size.toLong(),
            visitsCount = visitsCount,
            waypoints = sessionWaypoints,
            deviationKm = deviationKm
        )
        if (writeRes.isFailure) {
            pendingLocationDao.insert(
                PendingLocationEntity(
                    orgId = account.orgId,
                    userId = currentUserId,
                    employeeId = employee.id,
                    dateKey = today,
                    latitude = fix.latitude,
                    longitude = fix.longitude,
                    accuracyMeters = fix.accuracyMeters,
                    speedMps = fix.speedMps,
                    source = fix.source,
                    batteryPercent = fix.batteryPercent,
                    recordedAtMillis = fix.timestampMillis
                )
            )
        }
    }

    fun syncPendingLocations() {
        viewModelScope.launch {
            val queued = pendingLocationDao.getAllPending()
            if (queued.isEmpty()) return@launch
            val state = uiState.value
            val routeId = state.activeRoute?.id
            var syncedCount = 0
            for (item in queued) {
                val res = writeRepo.recordLocationFix(
                    orgId = item.orgId,
                    employeeId = item.employeeId,
                    routeId = routeId,
                    latitude = item.latitude,
                    longitude = item.longitude,
                    accuracyMeters = item.accuracyMeters,
                    speedMps = item.speedMps,
                    source = item.source,
                    batteryPercent = item.batteryPercent,
                    recordedAtMillis = item.recordedAtMillis,
                    locationName = GeoAndTimeUtils.formatCoord(item.latitude, item.longitude),
                    cumulativeDistanceKm = cumulativeDistanceKm,
                    workingMinutes = state.myEmployee?.todayWorkingMinutes ?: 0L,
                    travelMinutes = state.myEmployee?.todayTravelMinutes ?: 0L,
                    waitingMinutes = state.myEmployee?.todayWaitingMinutes ?: 0L,
                    stopsCount = state.myEmployee?.todayStopsCount ?: 0L,
                    visitsCount = state.myEmployee?.todayVisitsCount ?: 0L,
                    waypoints = sessionWaypoints,
                    deviationKm = 0.0
                )
                if (res.isSuccess) {
                    pendingLocationDao.deleteById(item.localId)
                    syncedCount++
                } else {
                    break
                }
            }
            if (syncedCount > 0) {
                showStatus("Synced $syncedCount offline GPS points to cloud")
            }
        }
    }

    fun clearBanner() {
        _statusBanner.value = null
        _errorBanner.value = null
    }

    private fun showStatus(msg: String) {
        _statusBanner.value = msg
        _errorBanner.value = null
    }

    fun switchMode(mode: WorkspaceMode) {
        if (mode == WorkspaceMode.ADMIN && !uiState.value.isOrgOwner) {
            _errorBanner.value = "Admin Dashboard requires Main Admin or active Co-Admin verification."
            return
        }
        viewModelScope.launch {
            writeRepo.switchWorkspaceMode(mode)
                .onSuccess { showStatus("Switched to ${if (mode == WorkspaceMode.ADMIN) "Admin Dashboard" else "Field Employee App"}") }
                .onFailure { _errorBanner.value = it.localizedMessage }
        }
    }

    // --- MAIN ADMIN CO-ADMIN ACTIONS ---

    fun createOrReactivateCoAdmin(fullName: String, email: String, password: String) {
        val state = uiState.value
        if (!state.isMainAdmin) {
            _errorBanner.value = "Only Main Admin (${CoAdminCrypto.MAIN_ADMIN_EMAIL}) can add Co-Admins."
            return
        }
        val orgId = state.effectiveOrgId
        val orgName = state.userAccount?.orgName ?: "FieldPulse Enterprise"
        viewModelScope.launch {
            writeRepo.createOrReactivateCoAdmin(orgId, orgName, fullName, email, password)
                .onSuccess { showStatus("Co-Admin ${email.trim().lowercase()} created with password") }
                .onFailure { _errorBanner.value = it.localizedMessage ?: "Failed to create Co-Admin" }
        }
    }

    fun resetCoAdminPassword(coAdmin: CoAdminAccount, newPassword: String) {
        if (!uiState.value.isMainAdmin) {
            _errorBanner.value = "Only Main Admin can reset Co-Admin passwords."
            return
        }
        viewModelScope.launch {
            writeRepo.resetCoAdminPassword(coAdmin, newPassword)
                .onSuccess { showStatus("Password updated for ${coAdmin.fullName}. Previous session logged out.") }
                .onFailure { _errorBanner.value = it.localizedMessage ?: "Failed to update password" }
        }
    }

    fun revokeCoAdmin(coAdmin: CoAdminAccount) {
        if (!uiState.value.isMainAdmin) {
            _errorBanner.value = "Only Main Admin can revoke Co-Admins."
            return
        }
        viewModelScope.launch {
            writeRepo.revokeCoAdmin(coAdmin)
                .onSuccess { showStatus("Revoked ${coAdmin.fullName} — logged out immediately!") }
                .onFailure { _errorBanner.value = it.localizedMessage ?: "Failed to revoke Co-Admin" }
        }
    }

    fun deleteCoAdminPermanently(coAdmin: CoAdminAccount) {
        if (!uiState.value.isMainAdmin) {
            _errorBanner.value = "Only Main Admin can delete Co-Admins."
            return
        }
        viewModelScope.launch {
            writeRepo.deleteCoAdminPermanently(coAdmin)
                .onSuccess { showStatus("Removed ${coAdmin.fullName} permanently") }
                .onFailure { _errorBanner.value = it.localizedMessage ?: "Failed to remove Co-Admin" }
        }
    }

    fun unlockCoAdminAccess(password: String, onResult: (Boolean, String?) -> Unit) {
        viewModelScope.launch {
            writeRepo.authenticateAsCoAdmin(password)
                .onSuccess {
                    hadVerifiedCoAdminSession = true
                    showStatus("Co-Admin access unlocked")
                    onResult(true, null)
                }
                .onFailure { err ->
                    val msg = err.localizedMessage ?: "Invalid Co-Admin password"
                    _errorBanner.value = msg
                    onResult(false, msg)
                }
        }
    }

    fun toggleBatterySaver(enabled: Boolean) {
        _batterySaver.value = enabled
        val account = uiState.value.userAccount
        if (LocationTelemetryBus.isTrackingActive.value && account != null) {
            FieldTrackingService.start(appContext, account.gpsIntervalSeconds, enabled)
        }
    }

    fun grantLocationConsent() {
        viewModelScope.launch {
            writeRepo.grantLocationConsent()
                .onSuccess { showStatus("Location consent recorded") }
                .onFailure { _errorBanner.value = it.localizedMessage }
        }
    }

    fun startDuty() {
        val state = uiState.value
        val account = state.userAccount ?: return
        val employee = state.myEmployee ?: run {
            _errorBanner.value = "No employee profile linked to this account yet."
            return
        }
        viewModelScope.launch {
            val fix = LocationTelemetryBus.latestFix.value
            val lat = fix?.latitude ?: employee.lastLat
            val lng = fix?.longitude ?: employee.lastLng
            val acc = fix?.accuracyMeters ?: 0.0
            val locName = if (lat != 0.0 || lng != 0.0) GeoAndTimeUtils.formatCoord(lat, lng) else "Duty Start Point"

            cumulativeDistanceKm = 0.0
            sessionWaypoints.clear()
            stationaryAnchorLat = lat
            stationaryAnchorLng = lng
            stationarySinceMillis = System.currentTimeMillis()
            activeStopDocId = null
            longStopAlertSent = false
            routeDeviationAlertSent = false

            writeRepo.startDuty(
                orgId = account.orgId,
                employeeId = employee.id,
                employeeName = employee.fullName,
                shiftStart = employee.shiftStart,
                lat = lat,
                lng = lng,
                accuracyMeters = acc,
                locationName = locName
            ).onSuccess {
                FieldTrackingService.start(appContext, account.gpsIntervalSeconds, _batterySaver.value)
                showStatus("Duty Started — Live GPS Tracking Active")
            }.onFailure { e ->
                _errorBanner.value = e.localizedMessage ?: "Failed to start duty"
            }
        }
    }

    fun endDuty() {
        val state = uiState.value
        val account = state.userAccount ?: return
        val employee = state.myEmployee ?: return
        val activeAtt = state.activeAttendance
        val activeRoute = state.activeRoute
        val today = GeoAndTimeUtils.todayDateKey()

        viewModelScope.launch {
            FieldTrackingService.stop(appContext)
            val empStops = state.stops.filter { it.employeeId == employee.id && it.dateKey == today }
            val empVisits = state.customerVisits.filter { it.employeeId == employee.id && it.dateKey == today }
            val waitingMins = empStops.sumOf { it.durationMinutes }
            val avgVisitMins = if (empVisits.isNotEmpty()) empVisits.map { it.durationMinutes }.average().toLong() else 0L
            val fix = LocationTelemetryBus.latestFix.value
            val lat = fix?.latitude ?: employee.lastLat
            val lng = fix?.longitude ?: employee.lastLng
            val dutyStart = activeAtt?.dutyStartMillis ?: (System.currentTimeMillis() - 60000L)
            val totalMins = ((System.currentTimeMillis() - dutyStart) / 60000L).coerceAtLeast(1L)
            val travelMins = (totalMins - (activeAtt?.breakMinutes ?: 0L) - waitingMins).coerceAtLeast(0L)

            // Close any active stop cleanly
            activeStopDocId?.let { stopId ->
                val dur = ((System.currentTimeMillis() - stationarySinceMillis) / 60000L).coerceAtLeast(1L)
                writeRepo.createOrUpdateStop(
                    existingStopId = stopId,
                    orgId = account.orgId,
                    employeeId = employee.id,
                    employeeName = employee.fullName,
                    locationName = GeoAndTimeUtils.formatCoord(stationaryAnchorLat, stationaryAnchorLng),
                    latitude = stationaryAnchorLat,
                    longitude = stationaryAnchorLng,
                    arrivalMillis = stationarySinceMillis,
                    departureMillis = System.currentTimeMillis(),
                    durationMinutes = dur,
                    stopType = StopType.WAITING,
                    planned = false,
                    active = false
                )
            }
            activeStopDocId = null

            writeRepo.endDuty(
                orgId = account.orgId,
                employeeId = employee.id,
                employeeName = employee.fullName,
                shiftEnd = employee.shiftEnd,
                attendanceId = activeAtt?.id,
                routeId = activeRoute?.id,
                dutyStartMillis = dutyStart,
                breakMinutes = activeAtt?.breakMinutes ?: 0L,
                distanceKm = maxOf(cumulativeDistanceKm, activeRoute?.distanceKm ?: 0.0),
                travelMinutes = travelMins,
                waitingMinutes = waitingMins,
                stopsCount = empStops.size.toLong(),
                visitsCount = empVisits.size.toLong(),
                lateMinutes = activeAtt?.lateMinutes ?: 0L,
                avgVisitMinutes = avgVisitMins,
                lat = lat,
                lng = lng,
                endLocationName = GeoAndTimeUtils.formatCoord(lat, lng)
            ).onSuccess {
                showStatus("Duty Ended — Daily Summary Saved")
            }.onFailure { e ->
                _errorBanner.value = e.localizedMessage ?: "Failed to end duty"
            }
        }
    }

    fun startBreak(reason: String) {
        val state = uiState.value
        val account = state.userAccount ?: return
        val employee = state.myEmployee ?: return
        val att = state.activeAttendance ?: run {
            _errorBanner.value = "Start duty before taking a break."
            return
        }
        viewModelScope.launch {
            writeRepo.startBreak(account.orgId, employee.id, att.id, reason)
                .onSuccess { showStatus("Break started: $reason") }
                .onFailure { _errorBanner.value = it.localizedMessage }
        }
    }

    fun endBreak() {
        val state = uiState.value
        val employee = state.myEmployee ?: return
        val att = state.activeAttendance ?: return
        val activeBrk = state.activeBreak ?: return
        val mins = ((System.currentTimeMillis() - activeBrk.startMillis) / 60000L).coerceAtLeast(1L)
        viewModelScope.launch {
            writeRepo.endBreak(
                employeeId = employee.id,
                attendanceId = att.id,
                breakId = activeBrk.id,
                startMillis = activeBrk.startMillis,
                totalBreakMinutesAfter = att.breakMinutes + mins
            ).onSuccess { showStatus("Break ended (${mins}m)") }
                .onFailure { _errorBanner.value = it.localizedMessage }
        }
    }

    fun checkInVisit(customerName: String, address: String, notes: String, photoBase64: String?) {
        val state = uiState.value
        val account = state.userAccount ?: return
        val employee = state.myEmployee ?: return
        val fix = LocationTelemetryBus.latestFix.value
        val lat = fix?.latitude ?: employee.lastLat
        val lng = fix?.longitude ?: employee.lastLng
        val verified = fix != null && fix.accuracyMeters <= 80.0
        viewModelScope.launch {
            writeRepo.checkInCustomerVisit(
                orgId = account.orgId,
                employeeId = employee.id,
                employeeName = employee.fullName,
                customerName = customerName,
                customerAddress = address,
                notes = notes,
                latitude = lat,
                longitude = lng,
                verifiedByGps = verified,
                photoProofBase64 = photoBase64
            ).onSuccess { showStatus("Checked in at $customerName") }
                .onFailure { _errorBanner.value = it.localizedMessage }
        }
    }

    fun checkOutVisit(visit: CustomerVisit, notes: String, photoBase64: String?) {
        val account = uiState.value.userAccount ?: return
        val employee = uiState.value.myEmployee ?: return
        viewModelScope.launch {
            writeRepo.checkOutCustomerVisit(
                visitId = visit.id,
                orgId = account.orgId,
                employeeId = employee.id,
                employeeName = employee.fullName,
                customerName = visit.customerName,
                checkInMillis = visit.checkInMillis,
                notes = notes,
                photoProofBase64 = photoBase64
            ).onSuccess { showStatus("Visit completed at ${visit.customerName}") }
                .onFailure { _errorBanner.value = it.localizedMessage }
        }
    }

    fun attachVisitPhoto(visitId: String, photoBase64: String) {
        viewModelScope.launch {
            writeRepo.attachPhotoProofToVisit(visitId, photoBase64)
                .onSuccess { showStatus("Photo proof attached to visit") }
                .onFailure { _errorBanner.value = it.localizedMessage }
        }
    }

    fun joinOrganization(inviteCode: String, fullName: String, empCode: String, phone: String) {
        viewModelScope.launch {
            writeRepo.joinOrganizationByInvite(inviteCode, fullName, empCode, phone)
                .onSuccess { showStatus("Joined organization successfully!") }
                .onFailure { _errorBanner.value = it.localizedMessage }
        }
    }

    // --- ADMIN CONTROL PANEL ACTIONS ---

    fun addEmployee(
        fullName: String,
        employeeCode: String,
        phone: String,
        department: String,
        teamId: String,
        teamName: String,
        supervisorName: String,
        roleTitle: String,
        shiftStart: String,
        shiftEnd: String
    ) {
        val orgId = uiState.value.effectiveOrgId.takeIf(String::isNotBlank) ?: return
        viewModelScope.launch {
            writeRepo.addEmployee(
                orgId, fullName, employeeCode, phone, department,
                teamId, teamName, supervisorName, roleTitle, shiftStart, shiftEnd
            ).onSuccess { showStatus("Added employee $fullName ($employeeCode)") }
                .onFailure { _errorBanner.value = it.localizedMessage }
        }
    }

    fun updateEmployee(
        employeeId: String,
        fullName: String,
        phone: String,
        department: String,
        teamId: String,
        teamName: String,
        supervisorName: String,
        roleTitle: String,
        shiftStart: String,
        shiftEnd: String
    ) {
        viewModelScope.launch {
            writeRepo.updateEmployeeProfile(
                employeeId, fullName, phone, department,
                teamId, teamName, supervisorName, roleTitle, shiftStart, shiftEnd
            ).onSuccess { showStatus("Updated $fullName") }
                .onFailure { _errorBanner.value = it.localizedMessage }
        }
    }

    fun toggleEmployeeActive(employeeId: String, active: Boolean) {
        viewModelScope.launch {
            writeRepo.setEmployeeActive(employeeId, active)
                .onSuccess { showStatus(if (active) "Employee activated" else "Employee deactivated") }
                .onFailure { _errorBanner.value = it.localizedMessage }
        }
    }

    fun deleteEmployee(employeeId: String) {
        viewModelScope.launch {
            writeRepo.deleteEmployee(employeeId)
                .onSuccess { showStatus("Employee removed") }
                .onFailure { _errorBanner.value = it.localizedMessage }
        }
    }

    fun addTeam(name: String, supervisorName: String, region: String) {
        val state = uiState.value
        val orgId = state.effectiveOrgId.takeIf(String::isNotBlank) ?: return
        val memberUids = state.employees.mapNotNull { it.userId.takeIf(String::isNotBlank) }.distinct()
        viewModelScope.launch {
            writeRepo.addTeam(orgId, name, supervisorName, region, memberUids)
                .onSuccess { showStatus("Team '$name' created") }
                .onFailure { _errorBanner.value = it.localizedMessage }
        }
    }

    fun deleteTeam(teamId: String) {
        viewModelScope.launch {
            writeRepo.deleteTeam(teamId)
                .onSuccess { showStatus("Team deleted") }
                .onFailure { _errorBanner.value = it.localizedMessage }
        }
    }

    fun addGeofence(name: String, type: GeofenceType, lat: Double, lng: Double, radiusMeters: Int) {
        val state = uiState.value
        val orgId = state.effectiveOrgId.takeIf(String::isNotBlank) ?: return
        val memberUids = state.employees.mapNotNull { it.userId.takeIf(String::isNotBlank) }.distinct()
        viewModelScope.launch {
            writeRepo.addGeofence(orgId, name, type, lat, lng, radiusMeters, memberUids)
                .onSuccess { showStatus("Geofence '$name' created (${radiusMeters}m)") }
                .onFailure { _errorBanner.value = it.localizedMessage }
        }
    }

    fun toggleGeofence(geofenceId: String, active: Boolean) {
        viewModelScope.launch {
            writeRepo.toggleGeofenceActive(geofenceId, active)
                .onFailure { _errorBanner.value = it.localizedMessage }
        }
    }

    fun deleteGeofence(geofenceId: String) {
        viewModelScope.launch {
            writeRepo.deleteGeofence(geofenceId)
                .onSuccess { showStatus("Geofence removed") }
                .onFailure { _errorBanner.value = it.localizedMessage }
        }
    }

    fun saveSettings(
        orgName: String,
        gpsIntervalSeconds: Int,
        stopRadiusMeters: Int,
        stopMinMinutes: Int,
        retentionDays: Int
    ) {
        viewModelScope.launch {
            writeRepo.updateTrackingSettings(orgName, gpsIntervalSeconds, stopRadiusMeters, stopMinMinutes, retentionDays)
                .onSuccess { showStatus("Tracking & compliance settings saved") }
                .onFailure { _errorBanner.value = it.localizedMessage }
        }
    }

    fun markAlertRead(notificationId: String) {
        viewModelScope.launch {
            writeRepo.markNotificationRead(notificationId)
        }
    }

    fun buildReportTable(type: ReportType): ReportTableData {
        val state = uiState.value
        val orgName = state.userAccount?.orgName ?: "FieldPulse Enterprise"
        return when (type) {
            ReportType.DAILY_ACTIVITY -> ReportTableData(
                title = type.title,
                orgName = orgName,
                summaryMetrics = listOf(
                    "Employees" to "${state.employees.size}",
                    "On Duty" to "${state.employees.count { it.online }}",
                    "Distance" to "${String.format(Locale.US, "%.1f", state.employees.sumOf { it.todayDistanceKm })} km",
                    "Visits" to "${state.customerVisits.size}"
                ),
                headers = listOf("Employee", "ID", "Status", "Work Hrs", "Dist (KM)", "Visits", "Stops", "Score"),
                rows = state.employees.map { e ->
                    listOf(
                        e.fullName,
                        e.employeeCode,
                        e.dutyStatus,
                        GeoAndTimeUtils.formatDurationMinutes(e.todayWorkingMinutes),
                        String.format(Locale.US, "%.1f", e.todayDistanceKm),
                        e.todayVisitsCount.toString(),
                        e.todayStopsCount.toString(),
                        "${e.performanceScore}/100"
                    )
                }
            )
            ReportType.ATTENDANCE -> ReportTableData(
                title = type.title,
                orgName = orgName,
                summaryMetrics = listOf(
                    "Records" to "${state.attendance.size}",
                    "Late Arrivals" to "${state.attendance.count { it.lateMinutes > 10 }}",
                    "Avg Work" to GeoAndTimeUtils.formatDurationMinutes(
                        state.attendance.map { it.workingMinutes }.average().takeIf { !it.isNaN() }?.toLong() ?: 0L
                    )
                ),
                headers = listOf("Date", "Employee", "Start", "End", "Work", "Break", "Late", "Status"),
                rows = state.attendance.map { a ->
                    listOf(
                        a.dateKey,
                        a.employeeName,
                        GeoAndTimeUtils.formatTime(a.dutyStartMillis),
                        GeoAndTimeUtils.formatTime(a.dutyEndMillis),
                        GeoAndTimeUtils.formatDurationMinutes(a.workingMinutes),
                        "${a.breakMinutes}m",
                        "${a.lateMinutes}m",
                        a.status
                    )
                }
            )
            ReportType.ROUTE_HISTORY -> ReportTableData(
                title = type.title,
                orgName = orgName,
                summaryMetrics = listOf(
                    "Routes" to "${state.routes.size}",
                    "Total KM" to "${String.format(Locale.US, "%.1f", state.routes.sumOf { it.distanceKm })} km",
                    "Deviations" to "${state.routes.count { it.deviationKm > 0.5 }}"
                ),
                headers = listOf("Date", "Employee", "Start", "Destination", "KM", "Actual", "Est.", "Deviation"),
                rows = state.routes.map { r ->
                    listOf(
                        r.dateKey,
                        r.employeeName,
                        r.startLocationName.take(18),
                        r.endLocationName.take(18),
                        String.format(Locale.US, "%.1f", r.distanceKm),
                        "${r.travelMinutes}m",
                        "${r.estimatedMinutes}m",
                        "${String.format(Locale.US, "%.1f", r.deviationKm)} km"
                    )
                }
            )
            ReportType.STOP_DURATION -> ReportTableData(
                title = type.title,
                orgName = orgName,
                summaryMetrics = listOf(
                    "Total Stops" to "${state.stops.size}",
                    "Wait Time" to GeoAndTimeUtils.formatDurationMinutes(state.stops.sumOf { it.durationMinutes }),
                    "Unplanned" to "${state.stops.count { !it.planned }}"
                ),
                headers = listOf("Date", "Employee", "Location", "Arrival", "Departure", "Wait", "Type"),
                rows = state.stops.map { s ->
                    listOf(
                        s.dateKey,
                        s.employeeName,
                        s.locationName.take(20),
                        GeoAndTimeUtils.formatTime(s.arrivalMillis),
                        if (s.departureMillis > 0) GeoAndTimeUtils.formatTime(s.departureMillis) else "Active",
                        "${s.durationMinutes}m",
                        s.stopType
                    )
                }
            )
            ReportType.TRAVEL_EXPENSE -> ReportTableData(
                title = type.title,
                orgName = orgName,
                summaryMetrics = listOf(
                    "Total Distance" to "${String.format(Locale.US, "%.1f", state.routes.sumOf { it.distanceKm })} km",
                    "Rate" to "₹12 / KM",
                    "Total Claim" to "₹${String.format(Locale.US, "%.0f", state.routes.sumOf { it.distanceKm } * 12.0)}"
                ),
                headers = listOf("Date", "Employee", "Route KM", "Travel Time", "Rate/KM", "Expense (₹)", "Status"),
                rows = state.routes.map { r ->
                    listOf(
                        r.dateKey,
                        r.employeeName,
                        String.format(Locale.US, "%.2f", r.distanceKm),
                        "${r.travelMinutes}m",
                        "₹12.00",
                        "₹${String.format(Locale.US, "%.0f", r.distanceKm * 12.0)}",
                        r.status
                    )
                }
            )
            ReportType.WEEKLY_PERFORMANCE, ReportType.MONTHLY_EMPLOYEE -> ReportTableData(
                title = type.title,
                orgName = orgName,
                summaryMetrics = listOf(
                    "Reports" to "${state.dailyReports.size}",
                    "Avg Score" to "${state.employees.map { it.performanceScore }.average().takeIf { !it.isNaN() }?.toInt() ?: 0}/100",
                    "Total Visits" to "${state.customerVisits.size}"
                ),
                headers = listOf("Employee", "Team", "Work Hrs", "Travel", "Wait", "KM", "Visits", "Score"),
                rows = state.employees.map { e ->
                    listOf(
                        e.fullName,
                        e.teamName,
                        GeoAndTimeUtils.formatDurationMinutes(e.todayWorkingMinutes),
                        GeoAndTimeUtils.formatDurationMinutes(e.todayTravelMinutes),
                        GeoAndTimeUtils.formatDurationMinutes(e.todayWaitingMinutes),
                        String.format(Locale.US, "%.1f", e.todayDistanceKm),
                        e.todayVisitsCount.toString(),
                        "${e.performanceScore}/100"
                    )
                }
            )
        }
    }

    fun stopTrackingBeforeSignOut() {
        FieldTrackingService.stop(appContext)
        hadVerifiedCoAdminSession = false
        if (uiState.value.isActiveCoAdmin) {
            viewModelScope.launch { writeRepo.clearOwnCoAdminSession() }
        }
    }

    override fun onCleared() {
        super.onCleared()
        runCatching { connectivityManager?.unregisterNetworkCallback(networkCallback) }
    }

    private data class AuthRoleContext(
        val account: UserAccount? = null,
        val loaded: Boolean = false,
        val myCoAdminRecord: CoAdminAccount? = null,
        val myCoAdminSession: CoAdminSession? = null
    )

    private data class BannerTuple(
        val status: String?,
        val error: String?,
        val batterySaver: Boolean,
        val revokedMsg: String?
    )

    private data class GroupA(
        val employees: List<Employee>,
        val teams: List<Team>,
        val attendance: List<AttendanceRecord>,
        val locations: List<LocationPoint>,
        val routes: List<RouteHistory>
    )

    private data class GroupB(
        val stops: List<EmployeeStop>,
        val breaks: List<BreakRecord>,
        val visits: List<CustomerVisit>,
        val geofences: List<GeofenceZone>,
        val notifications: List<AlertNotification>
    )

    private data class CoreCollections(
        val account: UserAccount? = null,
        val loaded: Boolean = false,
        val orgInvites: List<OrgInvite> = emptyList(),
        val employees: List<Employee> = emptyList(),
        val teams: List<Team> = emptyList(),
        val attendance: List<AttendanceRecord> = emptyList(),
        val locations: List<LocationPoint> = emptyList(),
        val routes: List<RouteHistory> = emptyList(),
        val stops: List<EmployeeStop> = emptyList(),
        val breaks: List<BreakRecord> = emptyList(),
        val visits: List<CustomerVisit> = emptyList(),
        val geofences: List<GeofenceZone> = emptyList(),
        val notifications: List<AlertNotification> = emptyList(),
        val dailyReports: List<DailyReport> = emptyList(),
        val coAdmins: List<CoAdminAccount> = emptyList(),
        val myCoAdminRecord: CoAdminAccount? = null,
        val myCoAdminSession: CoAdminSession? = null
    )

    private data class TelemetrySnapshot(
        val pendingOfflineCount: Int,
        val isOnline: Boolean,
        val latestFix: LiveGpsFix?,
        val signalStatus: String,
        val isTracking: Boolean
    )

    companion object {
        private const val TAG = "FieldPulseVM"
    }
}
