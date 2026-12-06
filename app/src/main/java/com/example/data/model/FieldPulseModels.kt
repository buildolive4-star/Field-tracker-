package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class WorkspaceMode { ADMIN, EMPLOYEE }
enum class DutyStatus { OFF_DUTY, ON_DUTY, ON_BREAK }
enum class AttendanceStatus { ON_DUTY, ON_BREAK, COMPLETED, LATE }
enum class RouteStatus { ACTIVE, COMPLETED }
enum class StopType { CUSTOMER_VISIT, WAITING, LONG_STOP, UNPLANNED }
enum class VisitStatus { CHECKED_IN, COMPLETED }
enum class GeofenceType { OFFICE, CUSTOMER, SITE }
enum class AlertSeverity { INFO, WARNING, CRITICAL }
enum class AlertEventType {
    DUTY_STARTED, DUTY_ENDED, GEOFENCE_ENTER, GEOFENCE_EXIT,
    LONG_STOP, GPS_LOST, ROUTE_DEVIATION, VISIT_CHECKIN, VISIT_CHECKOUT
}

inline fun <reified T : Enum<T>> safeEnum(raw: String?, fallback: T): T =
    enumValues<T>().firstOrNull { it.name == raw } ?: fallback

@Keep
@IgnoreExtraProperties
data class UserAccount(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String = "",
    val phone: String? = null,
    val orgId: String = "",
    val orgName: String = "FieldPulse Enterprise",
    val workspaceMode: String = WorkspaceMode.ADMIN.name,
    val employeeCode: String? = null,
    val linkedEmployeeId: String? = null,
    val locationConsentGiven: Boolean = false,
    val gpsIntervalSeconds: Int = 15,
    val stopRadiusMeters: Int = 50,
    val stopMinMinutes: Int = 5,
    val retentionDays: Int = 90,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class OrgInvite(
    @DocumentId val id: String = "",
    val orgId: String = "",
    val orgName: String = "",
    val createdByName: String = "",
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Employee(
    @DocumentId val id: String = "",
    val orgId: String = "",
    val userId: String = "",
    val inviteCode: String? = null,
    val employeeCode: String = "",
    val fullName: String = "",
    val phone: String = "",
    val department: String = "Field Operations",
    val teamId: String = "",
    val teamName: String = "Core Field Team",
    val supervisorName: String = "Operations Lead",
    val roleTitle: String = "Field Executive",
    val shiftStart: String = "09:00",
    val shiftEnd: String = "18:00",
    val dutyStatus: String = DutyStatus.OFF_DUTY.name,
    val online: Boolean = false,
    val active: Boolean = true,
    val lastLat: Double = 0.0,
    val lastLng: Double = 0.0,
    val lastAccuracyMeters: Double = 0.0,
    val lastLocationName: String = "Awaiting GPS fix",
    val lastUpdatedMillis: Long = 0L,
    val todayDistanceKm: Double = 0.0,
    val todayWorkingMinutes: Long = 0L,
    val todayTravelMinutes: Long = 0L,
    val todayWaitingMinutes: Long = 0L,
    val todayStopsCount: Long = 0L,
    val todayVisitsCount: Long = 0L,
    val performanceScore: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class Team(
    @DocumentId val id: String = "",
    val orgId: String = "",
    val name: String = "",
    val supervisorName: String = "",
    val region: String = "",
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AttendanceRecord(
    @DocumentId val id: String = "",
    val orgId: String = "",
    val userId: String = "",
    val employeeId: String = "",
    val employeeName: String = "",
    val dateKey: String = "",
    val loginTimeMillis: Long = 0L,
    val dutyStartMillis: Long = 0L,
    val dutyEndMillis: Long = 0L,
    val workingMinutes: Long = 0L,
    val breakMinutes: Long = 0L,
    val lateMinutes: Long = 0L,
    val earlyDepartureMinutes: Long = 0L,
    val status: String = AttendanceStatus.ON_DUTY.name,
    val startAddress: String = "",
    val endAddress: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LocationPoint(
    @DocumentId val id: String = "",
    val orgId: String = "",
    val userId: String = "",
    val employeeId: String = "",
    val dateKey: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val accuracyMeters: Double = 0.0,
    val speedMps: Double = 0.0,
    val source: String = "FUSED",
    val batteryPercent: Long = 100L,
    val recordedAtMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class RouteHistory(
    @DocumentId val id: String = "",
    val orgId: String = "",
    val userId: String = "",
    val employeeId: String = "",
    val employeeName: String = "",
    val dateKey: String = "",
    val startLocationName: String = "",
    val endLocationName: String = "",
    val startLat: Double = 0.0,
    val startLng: Double = 0.0,
    val endLat: Double = 0.0,
    val endLng: Double = 0.0,
    val distanceKm: Double = 0.0,
    val travelMinutes: Long = 0L,
    val estimatedMinutes: Long = 0L,
    val deviationKm: Double = 0.0,
    val stopsCount: Long = 0L,
    val startedAtMillis: Long = 0L,
    val endedAtMillis: Long = 0L,
    val status: String = RouteStatus.ACTIVE.name,
    val waypoints: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class EmployeeStop(
    @DocumentId val id: String = "",
    val orgId: String = "",
    val userId: String = "",
    val employeeId: String = "",
    val employeeName: String = "",
    val dateKey: String = "",
    val locationName: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val arrivalMillis: Long = 0L,
    val departureMillis: Long = 0L,
    val durationMinutes: Long = 0L,
    val stopType: String = StopType.WAITING.name,
    val planned: Boolean = false,
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class BreakRecord(
    @DocumentId val id: String = "",
    val orgId: String = "",
    val userId: String = "",
    val employeeId: String = "",
    val attendanceId: String = "",
    val dateKey: String = "",
    val reason: String = "Lunch Break",
    val startMillis: Long = 0L,
    val endMillis: Long = 0L,
    val durationMinutes: Long = 0L,
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CustomerVisit(
    @DocumentId val id: String = "",
    val orgId: String = "",
    val userId: String = "",
    val employeeId: String = "",
    val employeeName: String = "",
    val dateKey: String = "",
    val customerName: String = "",
    val customerAddress: String = "",
    val notes: String = "",
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val checkInMillis: Long = 0L,
    val checkOutMillis: Long = 0L,
    val durationMinutes: Long = 0L,
    val status: String = VisitStatus.CHECKED_IN.name,
    val verifiedByGps: Boolean = true,
    val photoProofBase64: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class GeofenceZone(
    @DocumentId val id: String = "",
    val orgId: String = "",
    val name: String = "",
    val fenceType: String = GeofenceType.OFFICE.name,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val radiusMeters: Long = 150L,
    val active: Boolean = true,
    val memberUids: List<String> = emptyList(),
    val entryCount: Long = 0L,
    val totalMinutesInside: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AlertNotification(
    @DocumentId val id: String = "",
    val orgId: String = "",
    val userId: String = "",
    val employeeId: String = "",
    val employeeName: String = "",
    val eventType: String = AlertEventType.DUTY_STARTED.name,
    val title: String = "",
    val message: String = "",
    val severity: String = AlertSeverity.INFO.name,
    val read: Boolean = false,
    val eventMillis: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class DailyReport(
    @DocumentId val id: String = "",
    val orgId: String = "",
    val userId: String = "",
    val employeeId: String = "",
    val employeeName: String = "",
    val dateKey: String = "",
    val workingHours: Double = 0.0,
    val travelHours: Double = 0.0,
    val waitingHours: Double = 0.0,
    val distanceKm: Double = 0.0,
    val customerVisits: Long = 0L,
    val stopsCount: Long = 0L,
    val avgVisitMinutes: Long = 0L,
    val productivePercent: Long = 0L,
    val performanceScore: Long = 0L,
    val travelExpenseAmount: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CoAdminAccount(
    @DocumentId val id: String = "",
    val orgId: String = "",
    val orgName: String = "",
    val email: String = "",
    val fullName: String = "",
    val passwordSalt: String = "",
    val passwordVersion: Int = 1,
    val active: Boolean = true,
    val linkedUid: String = "",
    val lastLoginMillis: Long = 0L,
    val revokedAtMillis: Long = 0L,
    val createdByEmail: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class CoAdminSession(
    @DocumentId val id: String = "",
    val userId: String = "",
    val orgId: String = "",
    val orgName: String = "",
    val coAdminDocId: String = "",
    val email: String = "",
    val passwordVersion: Int = 1,
    val passwordProof: String = "",
    val active: Boolean = true,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

