package com.example.data.repository

import com.example.data.OperationType
import com.example.data.handleFirestoreError
import com.example.data.model.AlertEventType
import com.example.data.model.AlertSeverity
import com.example.data.model.AttendanceStatus
import com.example.data.model.CoAdminAccount
import com.example.data.model.DutyStatus
import com.example.data.model.GeofenceType
import com.example.data.model.RouteStatus
import com.example.data.model.StopType
import com.example.data.model.VisitStatus
import com.example.data.model.WorkspaceMode
import com.example.util.CoAdminCrypto
import com.example.util.GeoAndTimeUtils
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.tasks.await
import java.util.Locale

class FieldPulseWriteRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before writing.")

    private fun sanitizeId(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_\\-]"), "_").take(100).ifBlank { "fp_doc" }

    private fun generateInviteCode(uid: String): String {
        val clean = uid.replace(Regex("[^a-zA-Z0-9]"), "").uppercase(Locale.US)
        val suffix = clean.take(6).padEnd(6, '7')
        return "FP-$suffix"
    }

    private suspend inline fun <T> safeWrite(
        op: OperationType,
        path: String,
        block: () -> T
    ): Result<T> = try {
        Result.success(block())
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        handleFirestoreError(e, op, path)
        Result.failure(e)
    }

    suspend fun ensureUserBootstrap(): Result<Unit> {
        val user = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        val uid = user.uid
        val userPath = "users/$uid"
        return safeWrite(OperationType.WRITE, userPath) {
            val userDoc = db.collection("users").document(uid).get().await()
            val email = CoAdminCrypto.normalizeEmail(user.email ?: "").take(120)
            val isMainAdmin = CoAdminCrypto.isMainAdminEmail(email)
            if (!userDoc.exists()) {
                val displayName = (user.displayName?.trim().takeIf { !it.isNullOrBlank() }
                    ?: if (isMainAdmin) "Main Admin" else "Field User").take(80)
                val empId = sanitizeId("emp_$uid")
                val empCode = "EMP-${uid.take(4).uppercase(Locale.US)}"

                val userPayload = mapOf<String, Any?>(
                    "userId" to uid,
                    "displayName" to displayName,
                    "email" to email,
                    "orgId" to uid,
                    "orgName" to "FieldPulse Enterprise",
                    "workspaceMode" to if (isMainAdmin) WorkspaceMode.ADMIN.name else WorkspaceMode.EMPLOYEE.name,
                    "employeeCode" to empCode,
                    "linkedEmployeeId" to if (isMainAdmin) empId else null,
                    "locationConsentGiven" to false,
                    "gpsIntervalSeconds" to 15,
                    "stopRadiusMeters" to 50,
                    "stopMinMinutes" to 5,
                    "retentionDays" to 90,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                ).filterValues { it != null }
                db.collection("users").document(uid).set(userPayload).await()

                if (isMainAdmin) {
                    val inviteCode = generateInviteCode(uid)
                    val invitePayload = mapOf(
                        "orgId" to uid,
                        "orgName" to "FieldPulse Enterprise",
                        "createdByName" to displayName,
                        "active" to true,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    db.collection("org_invites").document(inviteCode).set(invitePayload).await()

                    val selfEmployeePayload = mapOf(
                        "orgId" to uid,
                        "userId" to uid,
                        "employeeCode" to empCode,
                        "fullName" to displayName,
                        "phone" to "",
                        "department" to "Field Operations",
                        "teamId" to "",
                        "teamName" to "HQ Operations",
                        "supervisorName" to displayName,
                        "roleTitle" to "Main Admin Lead",
                        "shiftStart" to "09:00",
                        "shiftEnd" to "18:00",
                        "dutyStatus" to DutyStatus.OFF_DUTY.name,
                        "online" to false,
                        "active" to true,
                        "lastLat" to 0.0,
                        "lastLng" to 0.0,
                        "lastAccuracyMeters" to 0.0,
                        "lastLocationName" to "Awaiting GPS fix",
                        "lastUpdatedMillis" to 0L,
                        "todayDistanceKm" to 0.0,
                        "todayWorkingMinutes" to 0L,
                        "todayTravelMinutes" to 0L,
                        "todayWaitingMinutes" to 0L,
                        "todayStopsCount" to 0L,
                        "todayVisitsCount" to 0L,
                        "performanceScore" to 0L,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    db.collection("employees").document(empId).set(selfEmployeePayload).await()
                }
            } else if (isMainAdmin) {
                // Ensure Main Admin always has an active org invite code
                val inviteCode = generateInviteCode(uid)
                val invDoc = db.collection("org_invites").document(inviteCode).get().await()
                if (!invDoc.exists()) {
                    db.collection("org_invites").document(inviteCode).set(
                        mapOf(
                            "orgId" to uid,
                            "orgName" to (userDoc.getString("orgName") ?: "FieldPulse Enterprise").take(80),
                            "createdByName" to (userDoc.getString("displayName") ?: "Main Admin").take(80),
                            "active" to true,
                            "createdAt" to FieldValue.serverTimestamp(),
                            "updatedAt" to FieldValue.serverTimestamp()
                        )
                    ).await()
                }
            }
        }
    }

    suspend fun switchWorkspaceMode(mode: WorkspaceMode): Result<Unit> {
        val uid = requireUserId()
        return safeWrite(OperationType.UPDATE, "users/$uid") {
            db.collection("users").document(uid).update(
                mapOf(
                    "workspaceMode" to mode.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun grantLocationConsent(): Result<Unit> {
        val uid = requireUserId()
        return safeWrite(OperationType.UPDATE, "users/$uid") {
            db.collection("users").document(uid).update(
                mapOf(
                    "locationConsentGiven" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun updateTrackingSettings(
        orgName: String,
        gpsIntervalSeconds: Int,
        stopRadiusMeters: Int,
        stopMinMinutes: Int,
        retentionDays: Int
    ): Result<Unit> {
        val uid = requireUserId()
        val safeName = orgName.trim().ifBlank { "FieldPulse Enterprise" }.take(80)
        return safeWrite(OperationType.UPDATE, "users/$uid") {
            db.collection("users").document(uid).update(
                mapOf(
                    "orgName" to safeName,
                    "gpsIntervalSeconds" to gpsIntervalSeconds.coerceIn(5, 300),
                    "stopRadiusMeters" to stopRadiusMeters.coerceIn(15, 500),
                    "stopMinMinutes" to stopMinMinutes.coerceIn(1, 120),
                    "retentionDays" to retentionDays.coerceIn(7, 365),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun joinOrganizationByInvite(
        inviteCodeRaw: String,
        employeeName: String,
        employeeCode: String,
        phone: String
    ): Result<Unit> {
        val uid = requireUserId()
        val code = inviteCodeRaw.trim().uppercase(Locale.US)
        if (!code.matches(Regex("^[a-zA-Z0-9_\\-]{3,32}$"))) {
            return Result.failure(IllegalArgumentException("Enter a valid invite code (e.g. FP-XXXXXX)."))
        }
        return safeWrite(OperationType.WRITE, "org_invites/$code") {
            val inviteSnap = db.collection("org_invites").document(code).get().await()
            if (!inviteSnap.exists() || inviteSnap.getBoolean("active") != true) {
                throw IllegalArgumentException("Invite code not found or inactive.")
            }
            val targetOrgId = inviteSnap.getString("orgId")
                ?: throw IllegalArgumentException("Invalid invite record.")
            val targetOrgName = inviteSnap.getString("orgName") ?: "Organization"
            val empDocId = sanitizeId("emp_${targetOrgId.take(12)}_$uid")
            val safeEmpCode = employeeCode.trim().ifBlank { "EMP-${uid.take(4).uppercase(Locale.US)}" }.take(32)
            val safeName = employeeName.trim().ifBlank { "Field Employee" }.take(80)

            val employeePayload = mapOf(
                "orgId" to targetOrgId,
                "userId" to uid,
                "inviteCode" to code,
                "employeeCode" to safeEmpCode,
                "fullName" to safeName,
                "phone" to phone.trim().take(30),
                "department" to "Field Force",
                "teamId" to "",
                "teamName" to "Assigned Field Team",
                "supervisorName" to (inviteSnap.getString("createdByName") ?: "Admin").take(80),
                "roleTitle" to "Field Executive",
                "shiftStart" to "09:00",
                "shiftEnd" to "18:00",
                "dutyStatus" to DutyStatus.OFF_DUTY.name,
                "online" to false,
                "active" to true,
                "lastLat" to 0.0,
                "lastLng" to 0.0,
                "lastAccuracyMeters" to 0.0,
                "lastLocationName" to "Awaiting GPS fix",
                "lastUpdatedMillis" to 0L,
                "todayDistanceKm" to 0.0,
                "todayWorkingMinutes" to 0L,
                "todayTravelMinutes" to 0L,
                "todayWaitingMinutes" to 0L,
                "todayStopsCount" to 0L,
                "todayVisitsCount" to 0L,
                "performanceScore" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            db.collection("employees").document(empDocId).set(employeePayload).await()

            db.collection("users").document(uid).update(
                mapOf(
                    "orgId" to targetOrgId,
                    "orgName" to targetOrgName.take(80),
                    "workspaceMode" to WorkspaceMode.EMPLOYEE.name,
                    "employeeCode" to safeEmpCode,
                    "linkedEmployeeId" to empDocId,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun addEmployee(
        orgId: String,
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
    ): Result<String> {
        val uid = requireUserId()
        if (orgId != uid) return Result.failure(IllegalAccessException("Only workspace owner can add employees."))
        val safeName = fullName.trim().take(80)
        val safeCode = employeeCode.trim().take(32)
        if (safeName.isBlank() || safeCode.isBlank()) {
            return Result.failure(IllegalArgumentException("Name and Employee ID are required."))
        }
        val docRef = db.collection("employees").document()
        return safeWrite(OperationType.CREATE, docRef.path) {
            val payload = mapOf(
                "orgId" to orgId,
                "userId" to "",
                "employeeCode" to safeCode,
                "fullName" to safeName,
                "phone" to phone.trim().take(30),
                "department" to department.trim().ifBlank { "Field Operations" }.take(60),
                "teamId" to teamId.trim().take(128),
                "teamName" to teamName.trim().ifBlank { "Unassigned" }.take(60),
                "supervisorName" to supervisorName.trim().ifBlank { "Operations Admin" }.take(80),
                "roleTitle" to roleTitle.trim().ifBlank { "Field Executive" }.take(60),
                "shiftStart" to shiftStart.trim().ifBlank { "09:00" }.take(10),
                "shiftEnd" to shiftEnd.trim().ifBlank { "18:00" }.take(10),
                "dutyStatus" to DutyStatus.OFF_DUTY.name,
                "online" to false,
                "active" to true,
                "lastLat" to 0.0,
                "lastLng" to 0.0,
                "lastAccuracyMeters" to 0.0,
                "lastLocationName" to "Awaiting GPS fix",
                "lastUpdatedMillis" to 0L,
                "todayDistanceKm" to 0.0,
                "todayWorkingMinutes" to 0L,
                "todayTravelMinutes" to 0L,
                "todayWaitingMinutes" to 0L,
                "todayStopsCount" to 0L,
                "todayVisitsCount" to 0L,
                "performanceScore" to 0L,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            docRef.id
        }
    }

    suspend fun updateEmployeeProfile(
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
    ): Result<Unit> {
        requireUserId()
        require(employeeId.isNotBlank())
        val path = "employees/$employeeId"
        return safeWrite(OperationType.UPDATE, path) {
            db.collection("employees").document(employeeId).update(
                mapOf(
                    "fullName" to fullName.trim().ifBlank { "Employee" }.take(80),
                    "phone" to phone.trim().take(30),
                    "department" to department.trim().take(60),
                    "teamId" to teamId.trim().take(128),
                    "teamName" to teamName.trim().take(60),
                    "supervisorName" to supervisorName.trim().take(80),
                    "roleTitle" to roleTitle.trim().take(60),
                    "shiftStart" to shiftStart.trim().ifBlank { "09:00" }.take(10),
                    "shiftEnd" to shiftEnd.trim().ifBlank { "18:00" }.take(10),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun setEmployeeActive(employeeId: String, active: Boolean): Result<Unit> {
        requireUserId()
        val path = "employees/$employeeId"
        return safeWrite(OperationType.UPDATE, path) {
            db.collection("employees").document(employeeId).update(
                mapOf(
                    "active" to active,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun deleteEmployee(employeeId: String): Result<Unit> {
        requireUserId()
        val path = "employees/$employeeId"
        return safeWrite(OperationType.DELETE, path) {
            db.collection("employees").document(employeeId).delete().await()
        }
    }

    suspend fun addTeam(
        orgId: String,
        name: String,
        supervisorName: String,
        region: String,
        memberUids: List<String>
    ): Result<String> {
        val uid = requireUserId()
        if (orgId != uid) return Result.failure(IllegalAccessException("Only admin can create teams."))
        val docRef = db.collection("teams").document()
        return safeWrite(OperationType.CREATE, docRef.path) {
            val payload = mapOf(
                "orgId" to orgId,
                "name" to name.trim().ifBlank { "Field Team" }.take(60),
                "supervisorName" to supervisorName.trim().ifBlank { "Supervisor" }.take(80),
                "region" to region.trim().take(80),
                "memberUids" to memberUids.distinct().take(50),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            docRef.id
        }
    }

    suspend fun deleteTeam(teamId: String): Result<Unit> {
        requireUserId()
        return safeWrite(OperationType.DELETE, "teams/$teamId") {
            db.collection("teams").document(teamId).delete().await()
        }
    }

    suspend fun addGeofence(
        orgId: String,
        name: String,
        fenceType: GeofenceType,
        latitude: Double,
        longitude: Double,
        radiusMeters: Int,
        memberUids: List<String>
    ): Result<String> {
        val uid = requireUserId()
        if (orgId != uid) return Result.failure(IllegalAccessException("Only admin can create geofences."))
        val docRef = db.collection("geofences").document()
        return safeWrite(OperationType.CREATE, docRef.path) {
            val payload = mapOf(
                "orgId" to orgId,
                "name" to name.trim().ifBlank { "Site Zone" }.take(80),
                "fenceType" to fenceType.name,
                "latitude" to latitude.coerceIn(-90.0, 90.0),
                "longitude" to longitude.coerceIn(-180.0, 180.0),
                "radiusMeters" to radiusMeters.coerceIn(25, 10000),
                "active" to true,
                "memberUids" to (memberUids + uid).distinct().take(50),
                "entryCount" to 0,
                "totalMinutesInside" to 0,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            docRef.set(payload).await()
            docRef.id
        }
    }

    suspend fun toggleGeofenceActive(geofenceId: String, active: Boolean): Result<Unit> {
        requireUserId()
        return safeWrite(OperationType.UPDATE, "geofences/$geofenceId") {
            db.collection("geofences").document(geofenceId).update(
                mapOf(
                    "active" to active,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun deleteGeofence(geofenceId: String): Result<Unit> {
        requireUserId()
        return safeWrite(OperationType.DELETE, "geofences/$geofenceId") {
            db.collection("geofences").document(geofenceId).delete().await()
        }
    }

    suspend fun incrementGeofenceStats(
        geofenceId: String,
        addEntry: Boolean,
        addMinutes: Long
    ): Result<Unit> {
        requireUserId()
        return safeWrite(OperationType.UPDATE, "geofences/$geofenceId") {
            val updates = mutableMapOf<String, Any>(
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (addEntry) updates["entryCount"] = FieldValue.increment(1L)
            if (addMinutes > 0L) updates["totalMinutesInside"] = FieldValue.increment(addMinutes)
            db.collection("geofences").document(geofenceId).update(updates).await()
        }
    }

    data class DutySessionIds(val attendanceId: String, val routeId: String)

    suspend fun startDuty(
        orgId: String,
        employeeId: String,
        employeeName: String,
        shiftStart: String,
        lat: Double,
        lng: Double,
        accuracyMeters: Double,
        locationName: String
    ): Result<DutySessionIds> {
        val uid = requireUserId()
        val now = System.currentTimeMillis()
        val dateKey = GeoAndTimeUtils.todayDateKey(now)
        val lateMins = GeoAndTimeUtils.calculateLateMinutes(now, shiftStart)
        val status = if (lateMins > 10L) AttendanceStatus.LATE.name else AttendanceStatus.ON_DUTY.name
        val attendanceRef = db.collection("attendance").document()
        val routeRef = db.collection("route_history").document()
        val safeLoc = locationName.ifBlank { GeoAndTimeUtils.formatCoord(lat, lng) }.take(160)
        val initialWaypoints = if (lat != 0.0 || lng != 0.0) {
            listOf(String.format(Locale.US, "%.5f,%.5f", lat, lng))
        } else emptyList()

        return safeWrite(OperationType.CREATE, attendanceRef.path) {
            val attendancePayload = mapOf(
                "orgId" to orgId,
                "userId" to uid,
                "employeeId" to employeeId,
                "employeeName" to employeeName.take(80),
                "dateKey" to dateKey,
                "loginTimeMillis" to now,
                "dutyStartMillis" to now,
                "dutyEndMillis" to 0L,
                "workingMinutes" to 0L,
                "breakMinutes" to 0L,
                "lateMinutes" to lateMins,
                "earlyDepartureMinutes" to 0L,
                "status" to status,
                "startAddress" to safeLoc,
                "endAddress" to "",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            attendanceRef.set(attendancePayload).await()

            val routePayload = mapOf(
                "orgId" to orgId,
                "userId" to uid,
                "employeeId" to employeeId,
                "employeeName" to employeeName.take(80),
                "dateKey" to dateKey,
                "startLocationName" to safeLoc,
                "endLocationName" to "In Progress",
                "startLat" to lat.coerceIn(-90.0, 90.0),
                "startLng" to lng.coerceIn(-180.0, 180.0),
                "endLat" to lat.coerceIn(-90.0, 90.0),
                "endLng" to lng.coerceIn(-180.0, 180.0),
                "distanceKm" to 0.0,
                "travelMinutes" to 0L,
                "estimatedMinutes" to 0L,
                "deviationKm" to 0.0,
                "stopsCount" to 0L,
                "startedAtMillis" to now,
                "endedAtMillis" to 0L,
                "status" to RouteStatus.ACTIVE.name,
                "waypoints" to initialWaypoints,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            routeRef.set(routePayload).await()

            db.collection("employees").document(employeeId).update(
                mapOf(
                    "dutyStatus" to DutyStatus.ON_DUTY.name,
                    "online" to true,
                    "lastLat" to lat.coerceIn(-90.0, 90.0),
                    "lastLng" to lng.coerceIn(-180.0, 180.0),
                    "lastAccuracyMeters" to accuracyMeters.coerceIn(0.0, 5000.0),
                    "lastLocationName" to safeLoc,
                    "lastUpdatedMillis" to now,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            emitNotificationInternal(
                orgId = orgId,
                userId = uid,
                employeeId = employeeId,
                employeeName = employeeName,
                eventType = AlertEventType.DUTY_STARTED,
                title = "$employeeName started duty",
                message = if (lateMins > 10L) "Checked in ${lateMins}m late at $safeLoc" else "On-time duty check-in at $safeLoc",
                severity = if (lateMins > 10L) AlertSeverity.WARNING else AlertSeverity.INFO,
                eventMillis = now
            )

            DutySessionIds(attendanceRef.id, routeRef.id)
        }
    }

    suspend fun endDuty(
        orgId: String,
        employeeId: String,
        employeeName: String,
        shiftEnd: String,
        attendanceId: String?,
        routeId: String?,
        dutyStartMillis: Long,
        breakMinutes: Long,
        distanceKm: Double,
        travelMinutes: Long,
        waitingMinutes: Long,
        stopsCount: Long,
        visitsCount: Long,
        lateMinutes: Long,
        avgVisitMinutes: Long,
        lat: Double,
        lng: Double,
        endLocationName: String
    ): Result<Unit> {
        val uid = requireUserId()
        val now = System.currentTimeMillis()
        val dateKey = GeoAndTimeUtils.todayDateKey(now)
        val totalElapsedMins = if (dutyStartMillis > 0L) ((now - dutyStartMillis) / 60000L).coerceAtLeast(1L) else 1L
        val workingMins = (totalElapsedMins - breakMinutes).coerceIn(0L, 1440L)
        val earlyDepMins = GeoAndTimeUtils.calculateEarlyDepartureMinutes(now, shiftEnd)
        val score = GeoAndTimeUtils.calculatePerformanceScore(
            workingMinutes = workingMins,
            waitingMinutes = waitingMinutes,
            visitsCount = visitsCount,
            lateMinutes = lateMinutes,
            distanceKm = distanceKm
        )
        val productivePct = GeoAndTimeUtils.calculateProductivePercent(workingMins, waitingMinutes)
        val safeEndLoc = endLocationName.ifBlank { GeoAndTimeUtils.formatCoord(lat, lng) }.take(160)

        return safeWrite(OperationType.UPDATE, "employees/$employeeId") {
            if (!attendanceId.isNullOrBlank()) {
                db.collection("attendance").document(attendanceId).update(
                    mapOf(
                        "dutyEndMillis" to now,
                        "workingMinutes" to workingMins,
                        "breakMinutes" to breakMinutes.coerceIn(0L, 720L),
                        "earlyDepartureMinutes" to earlyDepMins,
                        "status" to AttendanceStatus.COMPLETED.name,
                        "endAddress" to safeEndLoc,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            if (!routeId.isNullOrBlank()) {
                db.collection("route_history").document(routeId).update(
                    mapOf(
                        "endLocationName" to safeEndLoc,
                        "endLat" to lat.coerceIn(-90.0, 90.0),
                        "endLng" to lng.coerceIn(-180.0, 180.0),
                        "distanceKm" to distanceKm.coerceIn(0.0, 5000.0),
                        "travelMinutes" to travelMinutes.coerceIn(0L, 1440L),
                        "stopsCount" to stopsCount.coerceIn(0L, 500L),
                        "endedAtMillis" to now,
                        "status" to RouteStatus.COMPLETED.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            db.collection("employees").document(employeeId).update(
                mapOf(
                    "dutyStatus" to DutyStatus.OFF_DUTY.name,
                    "online" to false,
                    "lastLat" to lat.coerceIn(-90.0, 90.0),
                    "lastLng" to lng.coerceIn(-180.0, 180.0),
                    "lastLocationName" to safeEndLoc,
                    "lastUpdatedMillis" to now,
                    "todayDistanceKm" to distanceKm.coerceIn(0.0, 5000.0),
                    "todayWorkingMinutes" to workingMins,
                    "todayTravelMinutes" to travelMinutes.coerceIn(0L, 1440L),
                    "todayWaitingMinutes" to waitingMinutes.coerceIn(0L, 1440L),
                    "todayStopsCount" to stopsCount.coerceIn(0L, 500L),
                    "todayVisitsCount" to visitsCount.coerceIn(0L, 200L),
                    "performanceScore" to score,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            // Upsert daily report summary
            val reportId = sanitizeId("rep_${employeeId}_$dateKey")
            val reportDoc = db.collection("daily_reports").document(reportId)
            val existingReport = reportDoc.get().await()
            val expense = (distanceKm * 12.0).coerceIn(0.0, 1000000.0) // Rs 12 / KM standard field mileage
            if (existingReport.exists()) {
                reportDoc.update(
                    mapOf(
                        "workingHours" to (workingMins / 60.0).coerceIn(0.0, 24.0),
                        "travelHours" to (travelMinutes / 60.0).coerceIn(0.0, 24.0),
                        "waitingHours" to (waitingMinutes / 60.0).coerceIn(0.0, 24.0),
                        "distanceKm" to distanceKm.coerceIn(0.0, 5000.0),
                        "customerVisits" to visitsCount.coerceIn(0L, 200L),
                        "stopsCount" to stopsCount.coerceIn(0L, 500L),
                        "avgVisitMinutes" to avgVisitMinutes.coerceIn(0L, 1440L),
                        "productivePercent" to productivePct,
                        "performanceScore" to score,
                        "travelExpenseAmount" to expense,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            } else {
                reportDoc.set(
                    mapOf(
                        "orgId" to orgId,
                        "userId" to uid,
                        "employeeId" to employeeId,
                        "employeeName" to employeeName.take(80),
                        "dateKey" to dateKey,
                        "workingHours" to (workingMins / 60.0).coerceIn(0.0, 24.0),
                        "travelHours" to (travelMinutes / 60.0).coerceIn(0.0, 24.0),
                        "waitingHours" to (waitingMinutes / 60.0).coerceIn(0.0, 24.0),
                        "distanceKm" to distanceKm.coerceIn(0.0, 5000.0),
                        "customerVisits" to visitsCount.coerceIn(0L, 200L),
                        "stopsCount" to stopsCount.coerceIn(0L, 500L),
                        "avgVisitMinutes" to avgVisitMinutes.coerceIn(0L, 1440L),
                        "productivePercent" to productivePct,
                        "performanceScore" to score,
                        "travelExpenseAmount" to expense,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }

            emitNotificationInternal(
                orgId = orgId,
                userId = uid,
                employeeId = employeeId,
                employeeName = employeeName,
                eventType = AlertEventType.DUTY_ENDED,
                title = "$employeeName ended duty",
                message = "Worked ${GeoAndTimeUtils.formatDurationMinutes(workingMins)} • ${String.format(Locale.US, "%.1f", distanceKm)} km • Score $score/100",
                severity = AlertSeverity.INFO,
                eventMillis = now
            )
        }
    }

    suspend fun startBreak(
        orgId: String,
        employeeId: String,
        attendanceId: String,
        reason: String
    ): Result<String> {
        val uid = requireUserId()
        val now = System.currentTimeMillis()
        val docRef = db.collection("break_records").document()
        return safeWrite(OperationType.CREATE, docRef.path) {
            docRef.set(
                mapOf(
                    "orgId" to orgId,
                    "userId" to uid,
                    "employeeId" to employeeId,
                    "attendanceId" to attendanceId.take(128),
                    "dateKey" to GeoAndTimeUtils.todayDateKey(now),
                    "reason" to reason.trim().ifBlank { "Break" }.take(80),
                    "startMillis" to now,
                    "endMillis" to 0L,
                    "durationMinutes" to 0L,
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            db.collection("employees").document(employeeId).update(
                mapOf(
                    "dutyStatus" to DutyStatus.ON_BREAK.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            if (attendanceId.isNotBlank()) {
                db.collection("attendance").document(attendanceId).update(
                    mapOf(
                        "status" to AttendanceStatus.ON_BREAK.name,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
            docRef.id
        }
    }

    suspend fun endBreak(
        employeeId: String,
        attendanceId: String,
        breakId: String,
        startMillis: Long,
        totalBreakMinutesAfter: Long
    ): Result<Unit> {
        requireUserId()
        val now = System.currentTimeMillis()
        val mins = ((now - startMillis) / 60000L).coerceIn(1L, 720L)
        return safeWrite(OperationType.UPDATE, "break_records/$breakId") {
            db.collection("break_records").document(breakId).update(
                mapOf(
                    "endMillis" to now,
                    "durationMinutes" to mins,
                    "active" to false,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            db.collection("employees").document(employeeId).update(
                mapOf(
                    "dutyStatus" to DutyStatus.ON_DUTY.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            if (attendanceId.isNotBlank()) {
                db.collection("attendance").document(attendanceId).update(
                    mapOf(
                        "status" to AttendanceStatus.ON_DUTY.name,
                        "breakMinutes" to totalBreakMinutesAfter.coerceIn(0L, 720L),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }
    }

    suspend fun recordLocationFix(
        orgId: String,
        employeeId: String,
        routeId: String?,
        latitude: Double,
        longitude: Double,
        accuracyMeters: Double,
        speedMps: Double,
        source: String,
        batteryPercent: Int,
        recordedAtMillis: Long,
        locationName: String,
        cumulativeDistanceKm: Double,
        workingMinutes: Long,
        travelMinutes: Long,
        waitingMinutes: Long,
        stopsCount: Long,
        visitsCount: Long,
        waypoints: List<String>,
        deviationKm: Double
    ): Result<Unit> {
        val uid = requireUserId()
        val safeLat = latitude.coerceIn(-90.0, 90.0)
        val safeLng = longitude.coerceIn(-180.0, 180.0)
        val safeAcc = accuracyMeters.coerceIn(0.0, 5000.0)
        val safeSpeed = speedMps.coerceIn(0.0, 150.0)
        val safeSrc = if (source in listOf("GPS", "FUSED", "NETWORK")) source else "FUSED"
        val locRef = db.collection("location_history").document()
        return safeWrite(OperationType.CREATE, locRef.path) {
            locRef.set(
                mapOf(
                    "orgId" to orgId,
                    "userId" to uid,
                    "employeeId" to employeeId,
                    "dateKey" to GeoAndTimeUtils.todayDateKey(recordedAtMillis),
                    "latitude" to safeLat,
                    "longitude" to safeLng,
                    "accuracyMeters" to safeAcc,
                    "speedMps" to safeSpeed,
                    "source" to safeSrc,
                    "batteryPercent" to batteryPercent.coerceIn(0, 100),
                    "recordedAtMillis" to recordedAtMillis,
                    "createdAt" to FieldValue.serverTimestamp()
                )
            ).await()

            val score = GeoAndTimeUtils.calculatePerformanceScore(
                workingMinutes = workingMinutes,
                waitingMinutes = waitingMinutes,
                visitsCount = visitsCount,
                lateMinutes = 0L,
                distanceKm = cumulativeDistanceKm
            )
            db.collection("employees").document(employeeId).update(
                mapOf(
                    "online" to true,
                    "lastLat" to safeLat,
                    "lastLng" to safeLng,
                    "lastAccuracyMeters" to safeAcc,
                    "lastLocationName" to locationName.ifBlank { GeoAndTimeUtils.formatCoord(safeLat, safeLng) }.take(160),
                    "lastUpdatedMillis" to recordedAtMillis,
                    "todayDistanceKm" to cumulativeDistanceKm.coerceIn(0.0, 5000.0),
                    "todayWorkingMinutes" to workingMinutes.coerceIn(0L, 1440L),
                    "todayTravelMinutes" to travelMinutes.coerceIn(0L, 1440L),
                    "todayWaitingMinutes" to waitingMinutes.coerceIn(0L, 1440L),
                    "todayStopsCount" to stopsCount.coerceIn(0L, 500L),
                    "todayVisitsCount" to visitsCount.coerceIn(0L, 200L),
                    "performanceScore" to score,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()

            if (!routeId.isNullOrBlank()) {
                val estMins = ((cumulativeDistanceKm / 28.0) * 60.0).toLong().coerceIn(0L, 1440L)
                db.collection("route_history").document(routeId).update(
                    mapOf(
                        "endLocationName" to locationName.ifBlank { GeoAndTimeUtils.formatCoord(safeLat, safeLng) }.take(160),
                        "endLat" to safeLat,
                        "endLng" to safeLng,
                        "distanceKm" to cumulativeDistanceKm.coerceIn(0.0, 5000.0),
                        "travelMinutes" to travelMinutes.coerceIn(0L, 1440L),
                        "estimatedMinutes" to estMins,
                        "deviationKm" to deviationKm.coerceIn(0.0, 1000.0),
                        "stopsCount" to stopsCount.coerceIn(0L, 500L),
                        "waypoints" to waypoints.takeLast(120),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
            }
        }
    }

    suspend fun createOrUpdateStop(
        existingStopId: String?,
        orgId: String,
        employeeId: String,
        employeeName: String,
        locationName: String,
        latitude: Double,
        longitude: Double,
        arrivalMillis: Long,
        departureMillis: Long,
        durationMinutes: Long,
        stopType: StopType,
        planned: Boolean,
        active: Boolean
    ): Result<String> {
        val uid = requireUserId()
        return if (existingStopId.isNullOrBlank()) {
            val ref = db.collection("employee_stops").document()
            safeWrite(OperationType.CREATE, ref.path) {
                ref.set(
                    mapOf(
                        "orgId" to orgId,
                        "userId" to uid,
                        "employeeId" to employeeId,
                        "employeeName" to employeeName.take(80),
                        "dateKey" to GeoAndTimeUtils.todayDateKey(arrivalMillis),
                        "locationName" to locationName.ifBlank { GeoAndTimeUtils.formatCoord(latitude, longitude) }.take(160),
                        "latitude" to latitude.coerceIn(-90.0, 90.0),
                        "longitude" to longitude.coerceIn(-180.0, 180.0),
                        "arrivalMillis" to arrivalMillis,
                        "departureMillis" to departureMillis,
                        "durationMinutes" to durationMinutes.coerceIn(0L, 1440L),
                        "stopType" to stopType.name,
                        "planned" to planned,
                        "active" to active,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                ref.id
            }
        } else {
            safeWrite(OperationType.UPDATE, "employee_stops/$existingStopId") {
                db.collection("employee_stops").document(existingStopId).update(
                    mapOf(
                        "locationName" to locationName.ifBlank { GeoAndTimeUtils.formatCoord(latitude, longitude) }.take(160),
                        "departureMillis" to departureMillis,
                        "durationMinutes" to durationMinutes.coerceIn(0L, 1440L),
                        "stopType" to stopType.name,
                        "active" to active,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                ).await()
                existingStopId
            }
        }
    }

    suspend fun checkInCustomerVisit(
        orgId: String,
        employeeId: String,
        employeeName: String,
        customerName: String,
        customerAddress: String,
        notes: String,
        latitude: Double,
        longitude: Double,
        verifiedByGps: Boolean,
        photoProofBase64: String?
    ): Result<String> {
        val uid = requireUserId()
        val now = System.currentTimeMillis()
        val safeCustomer = customerName.trim().take(120)
        if (safeCustomer.isBlank()) return Result.failure(IllegalArgumentException("Customer name is required."))
        val ref = db.collection("customer_visits").document()
        return safeWrite(OperationType.CREATE, ref.path) {
            val payload = mapOf<String, Any?>(
                "orgId" to orgId,
                "userId" to uid,
                "employeeId" to employeeId,
                "employeeName" to employeeName.take(80),
                "dateKey" to GeoAndTimeUtils.todayDateKey(now),
                "customerName" to safeCustomer,
                "customerAddress" to customerAddress.trim().ifBlank { GeoAndTimeUtils.formatCoord(latitude, longitude) }.take(200),
                "notes" to notes.trim().take(500),
                "latitude" to latitude.coerceIn(-90.0, 90.0),
                "longitude" to longitude.coerceIn(-180.0, 180.0),
                "checkInMillis" to now,
                "checkOutMillis" to 0L,
                "durationMinutes" to 0L,
                "status" to VisitStatus.CHECKED_IN.name,
                "verifiedByGps" to verifiedByGps,
                "photoProofBase64" to photoProofBase64?.take(179000),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            ).filterValues { it != null }
            ref.set(payload).await()

            emitNotificationInternal(
                orgId = orgId,
                userId = uid,
                employeeId = employeeId,
                employeeName = employeeName,
                eventType = AlertEventType.VISIT_CHECKIN,
                title = "Customer Visit Check-In",
                message = "$employeeName checked in at $safeCustomer",
                severity = AlertSeverity.INFO,
                eventMillis = now
            )
            ref.id
        }
    }

    suspend fun checkOutCustomerVisit(
        visitId: String,
        orgId: String,
        employeeId: String,
        employeeName: String,
        customerName: String,
        checkInMillis: Long,
        notes: String,
        photoProofBase64: String?
    ): Result<Unit> {
        val uid = requireUserId()
        val now = System.currentTimeMillis()
        val mins = ((now - checkInMillis) / 60000L).coerceIn(1L, 1440L)
        return safeWrite(OperationType.UPDATE, "customer_visits/$visitId") {
            val updates = mutableMapOf<String, Any>(
                "checkOutMillis" to now,
                "durationMinutes" to mins,
                "status" to VisitStatus.COMPLETED.name,
                "notes" to notes.trim().take(500),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            if (!photoProofBase64.isNullOrBlank()) {
                updates["photoProofBase64"] = photoProofBase64.take(179000)
            }
            db.collection("customer_visits").document(visitId).update(updates).await()

            emitNotificationInternal(
                orgId = orgId,
                userId = uid,
                employeeId = employeeId,
                employeeName = employeeName,
                eventType = AlertEventType.VISIT_CHECKOUT,
                title = "Customer Visit Completed",
                message = "$employeeName completed visit at $customerName (${mins}m)",
                severity = AlertSeverity.INFO,
                eventMillis = now
            )
        }
    }

    suspend fun attachPhotoProofToVisit(visitId: String, photoBase64: String): Result<Unit> {
        requireUserId()
        return safeWrite(OperationType.UPDATE, "customer_visits/$visitId") {
            db.collection("customer_visits").document(visitId).update(
                mapOf(
                    "photoProofBase64" to photoBase64.take(179000),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    suspend fun sendNotification(
        orgId: String,
        employeeId: String,
        employeeName: String,
        eventType: AlertEventType,
        title: String,
        message: String,
        severity: AlertSeverity
    ): Result<Unit> {
        val uid = requireUserId()
        val now = System.currentTimeMillis()
        return safeWrite(OperationType.CREATE, "notifications") {
            emitNotificationInternal(
                orgId = orgId,
                userId = uid,
                employeeId = employeeId,
                employeeName = employeeName,
                eventType = eventType,
                title = title,
                message = message,
                severity = severity,
                eventMillis = now
            )
        }
    }

    private suspend fun emitNotificationInternal(
        orgId: String,
        userId: String,
        employeeId: String,
        employeeName: String,
        eventType: AlertEventType,
        title: String,
        message: String,
        severity: AlertSeverity,
        eventMillis: Long
    ) {
        val ref = db.collection("notifications").document()
        ref.set(
            mapOf(
                "orgId" to orgId,
                "userId" to userId,
                "employeeId" to employeeId,
                "employeeName" to employeeName.take(80),
                "eventType" to eventType.name,
                "title" to title.take(120),
                "message" to message.take(300),
                "severity" to severity.name,
                "read" to false,
                "eventMillis" to eventMillis,
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
        ).await()
    }

    suspend fun markNotificationRead(notificationId: String): Result<Unit> {
        requireUserId()
        return safeWrite(OperationType.UPDATE, "notifications/$notificationId") {
            db.collection("notifications").document(notificationId).update(
                mapOf(
                    "read" to true,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            ).await()
        }
    }

    // --- MAIN ADMIN EXCLUSIVE CO-ADMIN MANAGEMENT ---

    suspend fun createOrReactivateCoAdmin(
        orgId: String,
        orgName: String,
        fullName: String,
        emailRaw: String,
        rawPassword: String
    ): Result<Unit> {
        val currentUser = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        if (!CoAdminCrypto.isMainAdminEmail(currentUser.email)) {
            return Result.failure(IllegalAccessException("Only Main Admin (${CoAdminCrypto.MAIN_ADMIN_EMAIL}) can manage Co-Admins."))
        }
        val normalizedEmail = CoAdminCrypto.normalizeEmail(emailRaw)
        if (!normalizedEmail.contains("@") || normalizedEmail.length < 5) {
            return Result.failure(IllegalArgumentException("Enter a valid Google email address."))
        }
        if (CoAdminCrypto.isMainAdminEmail(normalizedEmail)) {
            return Result.failure(IllegalArgumentException("Main Admin already has full super-admin privileges."))
        }
        val cleanPassword = rawPassword.trim()
        if (cleanPassword.length < 6) {
            return Result.failure(IllegalArgumentException("Co-Admin password must be at least 6 characters."))
        }

        val docId = CoAdminCrypto.emailToDocId(normalizedEmail)
        val salt = CoAdminCrypto.generateSaltBase64()
        val hash = CoAdminCrypto.hashPasswordPbkdf2(cleanPassword, salt)

        return safeWrite(OperationType.WRITE, "co_admins/$docId") {
            val existingSnap = db.collection("co_admins").document(docId).get().await()
            val batch = db.batch()
            val coAdminRef = db.collection("co_admins").document(docId)
            val secretRef = db.collection("co_admin_secrets").document(docId)

            if (existingSnap.exists()) {
                val prevVersion = (existingSnap.getLong("passwordVersion") ?: 1L).toInt()
                val nextVersion = prevVersion + 1
                val prevLinkedUid = existingSnap.getString("linkedUid") ?: ""
                batch.update(
                    coAdminRef,
                    mapOf(
                        "fullName" to fullName.trim().ifBlank { normalizedEmail.substringBefore("@") }.take(80),
                        "orgName" to orgName.trim().ifBlank { "FieldPulse Enterprise" }.take(80),
                        "passwordSalt" to salt,
                        "passwordVersion" to nextVersion,
                        "active" to true,
                        "revokedAtMillis" to 0L,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.set(
                    secretRef,
                    mapOf(
                        "orgId" to orgId,
                        "passwordHash" to hash,
                        "passwordVersion" to nextVersion,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                if (prevLinkedUid.isNotBlank()) {
                    batch.delete(db.collection("co_admin_sessions").document(prevLinkedUid))
                }
            } else {
                batch.set(
                    coAdminRef,
                    mapOf(
                        "orgId" to orgId,
                        "orgName" to orgName.trim().ifBlank { "FieldPulse Enterprise" }.take(80),
                        "email" to normalizedEmail,
                        "fullName" to fullName.trim().ifBlank { normalizedEmail.substringBefore("@") }.take(80),
                        "passwordSalt" to salt,
                        "passwordVersion" to 1,
                        "active" to true,
                        "linkedUid" to "",
                        "lastLoginMillis" to 0L,
                        "revokedAtMillis" to 0L,
                        "createdByEmail" to CoAdminCrypto.MAIN_ADMIN_EMAIL,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                batch.set(
                    secretRef,
                    mapOf(
                        "orgId" to orgId,
                        "passwordHash" to hash,
                        "passwordVersion" to 1,
                        "createdAt" to FieldValue.serverTimestamp(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
            }
            batch.commit().await()
        }
    }

    suspend fun resetCoAdminPassword(coAdmin: CoAdminAccount, newPasswordRaw: String): Result<Unit> {
        val currentUser = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        if (!CoAdminCrypto.isMainAdminEmail(currentUser.email)) {
            return Result.failure(IllegalAccessException("Only Main Admin can reset Co-Admin passwords."))
        }
        val cleanPassword = newPasswordRaw.trim()
        if (cleanPassword.length < 6) {
            return Result.failure(IllegalArgumentException("New password must be at least 6 characters."))
        }
        val salt = CoAdminCrypto.generateSaltBase64()
        val hash = CoAdminCrypto.hashPasswordPbkdf2(cleanPassword, salt)
        val nextVersion = coAdmin.passwordVersion + 1

        return safeWrite(OperationType.UPDATE, "co_admins/${coAdmin.id}") {
            val batch = db.batch()
            batch.update(
                db.collection("co_admins").document(coAdmin.id),
                mapOf(
                    "passwordSalt" to salt,
                    "passwordVersion" to nextVersion,
                    "active" to true,
                    "revokedAtMillis" to 0L,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.set(
                db.collection("co_admin_secrets").document(coAdmin.id),
                mapOf(
                    "orgId" to coAdmin.orgId,
                    "passwordHash" to hash,
                    "passwordVersion" to nextVersion,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            // Force immediate re-login on any active device
            if (coAdmin.linkedUid.isNotBlank()) {
                batch.delete(db.collection("co_admin_sessions").document(coAdmin.linkedUid))
            }
            batch.commit().await()
        }
    }

    suspend fun revokeCoAdmin(coAdmin: CoAdminAccount): Result<Unit> {
        val currentUser = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        if (!CoAdminCrypto.isMainAdminEmail(currentUser.email)) {
            return Result.failure(IllegalAccessException("Only Main Admin can revoke Co-Admins."))
        }
        val now = System.currentTimeMillis()
        return safeWrite(OperationType.UPDATE, "co_admins/${coAdmin.id}") {
            val batch = db.batch()
            batch.update(
                db.collection("co_admins").document(coAdmin.id),
                mapOf(
                    "active" to false,
                    "revokedAtMillis" to now,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.delete(db.collection("co_admin_secrets").document(coAdmin.id))
            if (coAdmin.linkedUid.isNotBlank()) {
                batch.delete(db.collection("co_admin_sessions").document(coAdmin.linkedUid))
            }
            batch.commit().await()
        }
    }

    suspend fun deleteCoAdminPermanently(coAdmin: CoAdminAccount): Result<Unit> {
        val currentUser = auth.currentUser ?: return Result.failure(IllegalStateException("Not signed in"))
        if (!CoAdminCrypto.isMainAdminEmail(currentUser.email)) {
            return Result.failure(IllegalAccessException("Only Main Admin can remove Co-Admins."))
        }
        return safeWrite(OperationType.DELETE, "co_admins/${coAdmin.id}") {
            val batch = db.batch()
            batch.delete(db.collection("co_admins").document(coAdmin.id))
            batch.delete(db.collection("co_admin_secrets").document(coAdmin.id))
            if (coAdmin.linkedUid.isNotBlank()) {
                batch.delete(db.collection("co_admin_sessions").document(coAdmin.linkedUid))
            }
            batch.commit().await()
        }
    }

    suspend fun authenticateAsCoAdmin(rawPassword: String): Result<Unit> {
        val currentUser = auth.currentUser ?: return Result.failure(IllegalStateException("Sign in with Google first."))
        val uid = currentUser.uid
        val email = CoAdminCrypto.normalizeEmail(currentUser.email ?: "")
        if (email.isBlank()) {
            return Result.failure(IllegalStateException("Verified Google email is required."))
        }
        val cleanPassword = rawPassword.trim()
        if (cleanPassword.length < 6) {
            return Result.failure(IllegalArgumentException("Enter the password assigned by Main Admin."))
        }

        val docId = CoAdminCrypto.emailToDocId(email)
        return safeWrite(OperationType.WRITE, "co_admin_sessions/$uid") {
            val coAdminSnap = db.collection("co_admins").document(docId).get().await()
            if (!coAdminSnap.exists()) {
                throw IllegalAccessException("Your email ($email) is not registered as a Co-Admin.")
            }
            val coAdmin = coAdminSnap.toObject(CoAdminAccount::class.java)
                ?: throw IllegalAccessException("Invalid Co-Admin record.")
            if (!coAdmin.active) {
                throw IllegalAccessException("Your Co-Admin access has been revoked by Main Admin.")
            }

            val proofHash = CoAdminCrypto.hashPasswordPbkdf2(cleanPassword, coAdmin.passwordSalt)
            val now = System.currentTimeMillis()
            val batch = db.batch()
            batch.set(
                db.collection("co_admin_sessions").document(uid),
                mapOf(
                    "userId" to uid,
                    "orgId" to coAdmin.orgId,
                    "orgName" to coAdmin.orgName.ifBlank { "FieldPulse Enterprise" }.take(80),
                    "coAdminDocId" to docId,
                    "email" to email,
                    "passwordVersion" to coAdmin.passwordVersion,
                    "passwordProof" to proofHash,
                    "active" to true,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("co_admins").document(docId),
                mapOf(
                    "linkedUid" to uid,
                    "lastLoginMillis" to now,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.update(
                db.collection("users").document(uid),
                mapOf(
                    "orgId" to coAdmin.orgId,
                    "orgName" to coAdmin.orgName.ifBlank { "FieldPulse Enterprise" }.take(80),
                    "workspaceMode" to WorkspaceMode.ADMIN.name,
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            try {
                batch.commit().await()
            } catch (e: Exception) {
                if (e.message?.contains("PERMISSION_DENIED", ignoreCase = true) == true) {
                    throw IllegalAccessException("Incorrect Co-Admin password or access was revoked by Main Admin.")
                }
                throw e
            }
        }
    }

    suspend fun clearOwnCoAdminSession(): Result<Unit> {
        val uid = auth.currentUser?.uid ?: return Result.success(Unit)
        return safeWrite(OperationType.DELETE, "co_admin_sessions/$uid") {
            db.collection("co_admin_sessions").document(uid).delete().await()
        }
    }
}
