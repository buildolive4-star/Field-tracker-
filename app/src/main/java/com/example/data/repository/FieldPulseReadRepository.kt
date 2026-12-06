package com.example.data.repository

import com.example.data.OperationType
import com.example.data.handleFirestoreError
import com.example.data.model.AlertNotification
import com.example.data.model.AttendanceRecord
import com.example.data.model.BreakRecord
import com.example.data.model.CoAdminAccount
import com.example.data.model.CoAdminSession
import com.example.data.model.CustomerVisit
import com.example.data.model.DailyReport
import com.example.data.model.Employee
import com.example.data.model.EmployeeStop
import com.example.data.model.GeofenceZone
import com.example.data.model.LocationPoint
import com.example.data.model.OrgInvite
import com.example.data.model.RouteHistory
import com.example.data.model.Team
import com.example.data.model.UserAccount
import com.example.util.CoAdminCrypto
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot.ServerTimestampBehavior
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.Query
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

class FieldPulseReadRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {

    private fun requireUserId(): String =
        auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before reading Firestore.")

    private fun <T> observeQuery(
        path: String,
        expectedUid: String,
        query: Query,
        clazz: Class<T>
    ): Flow<List<T>> = flow {
        emitAll(
            query.snapshots()
                .map { snap -> snap.toObjects(clazz, ServerTimestampBehavior.ESTIMATE) }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == expectedUid) {
                        handleFirestoreError(toLog, OperationType.LIST, path)
                    }
                    throw error
                }
        )
    }

    fun observeUserAccount(uid: String): Flow<UserAccount?> = flow {
        require(uid.isNotBlank()) { "UID cannot be blank" }
        val path = "users/$uid"
        emitAll(
            db.collection("users").document(uid)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) snap.toObject(UserAccount::class.java, ServerTimestampBehavior.ESTIMATE)
                    else null
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    throw error
                }
        )
    }

    fun observeOrgInvites(orgOwnerUid: String): Flow<List<OrgInvite>> {
        val uid = requireUserId()
        val query = db.collection("org_invites").whereEqualTo("orgId", orgOwnerUid)
        return observeQuery("org_invites", uid, query, OrgInvite::class.java)
    }

    fun observeEmployees(orgId: String, isOrgOwner: Boolean): Flow<List<Employee>> {
        val uid = requireUserId()
        val query = if (isOrgOwner) {
            db.collection("employees").whereEqualTo("orgId", orgId)
        } else {
            db.collection("employees").whereEqualTo("userId", uid)
        }
        return observeQuery("employees", uid, query, Employee::class.java)
            .map { list -> list.sortedByDescending { it.online } }
    }

    fun observeTeams(orgId: String, isOrgOwner: Boolean): Flow<List<Team>> {
        val uid = requireUserId()
        val query = if (isOrgOwner) {
            db.collection("teams").whereEqualTo("orgId", orgId)
        } else {
            db.collection("teams").whereArrayContains("memberUids", uid)
        }
        return observeQuery("teams", uid, query, Team::class.java)
            .map { list -> list.sortedBy { it.name.lowercase() } }
    }

    fun observeAttendance(orgId: String, isOrgOwner: Boolean): Flow<List<AttendanceRecord>> {
        val uid = requireUserId()
        val query = if (isOrgOwner) {
            db.collection("attendance").whereEqualTo("orgId", orgId)
        } else {
            db.collection("attendance").whereEqualTo("userId", uid)
        }
        return observeQuery("attendance", uid, query, AttendanceRecord::class.java)
            .map { list -> list.sortedByDescending { it.dutyStartMillis } }
    }

    fun observeLocationHistory(orgId: String, isOrgOwner: Boolean): Flow<List<LocationPoint>> {
        val uid = requireUserId()
        val query = if (isOrgOwner) {
            db.collection("location_history").whereEqualTo("orgId", orgId)
        } else {
            db.collection("location_history").whereEqualTo("userId", uid)
        }
        return observeQuery("location_history", uid, query, LocationPoint::class.java)
            .map { list -> list.sortedByDescending { it.recordedAtMillis } }
    }

    fun observeRoutes(orgId: String, isOrgOwner: Boolean): Flow<List<RouteHistory>> {
        val uid = requireUserId()
        val query = if (isOrgOwner) {
            db.collection("route_history").whereEqualTo("orgId", orgId)
        } else {
            db.collection("route_history").whereEqualTo("userId", uid)
        }
        return observeQuery("route_history", uid, query, RouteHistory::class.java)
            .map { list -> list.sortedByDescending { it.startedAtMillis } }
    }

    fun observeStops(orgId: String, isOrgOwner: Boolean): Flow<List<EmployeeStop>> {
        val uid = requireUserId()
        val query = if (isOrgOwner) {
            db.collection("employee_stops").whereEqualTo("orgId", orgId)
        } else {
            db.collection("employee_stops").whereEqualTo("userId", uid)
        }
        return observeQuery("employee_stops", uid, query, EmployeeStop::class.java)
            .map { list -> list.sortedByDescending { it.arrivalMillis } }
    }

    fun observeBreaks(orgId: String, isOrgOwner: Boolean): Flow<List<BreakRecord>> {
        val uid = requireUserId()
        val query = if (isOrgOwner) {
            db.collection("break_records").whereEqualTo("orgId", orgId)
        } else {
            db.collection("break_records").whereEqualTo("userId", uid)
        }
        return observeQuery("break_records", uid, query, BreakRecord::class.java)
            .map { list -> list.sortedByDescending { it.startMillis } }
    }

    fun observeCustomerVisits(orgId: String, isOrgOwner: Boolean): Flow<List<CustomerVisit>> {
        val uid = requireUserId()
        val query = if (isOrgOwner) {
            db.collection("customer_visits").whereEqualTo("orgId", orgId)
        } else {
            db.collection("customer_visits").whereEqualTo("userId", uid)
        }
        return observeQuery("customer_visits", uid, query, CustomerVisit::class.java)
            .map { list -> list.sortedByDescending { it.checkInMillis } }
    }

    fun observeGeofences(orgId: String, isOrgOwner: Boolean): Flow<List<GeofenceZone>> {
        val uid = requireUserId()
        val query = if (isOrgOwner) {
            db.collection("geofences").whereEqualTo("orgId", orgId)
        } else {
            db.collection("geofences").whereArrayContains("memberUids", uid)
        }
        return observeQuery("geofences", uid, query, GeofenceZone::class.java)
            .map { list -> list.sortedBy { it.name.lowercase() } }
    }

    fun observeNotifications(orgId: String, isOrgOwner: Boolean): Flow<List<AlertNotification>> {
        val uid = requireUserId()
        val query = if (isOrgOwner) {
            db.collection("notifications").whereEqualTo("orgId", orgId)
        } else {
            db.collection("notifications").whereEqualTo("userId", uid)
        }
        return observeQuery("notifications", uid, query, AlertNotification::class.java)
            .map { list -> list.sortedByDescending { it.eventMillis } }
    }

    fun observeDailyReports(orgId: String, isOrgOwner: Boolean): Flow<List<DailyReport>> {
        val uid = requireUserId()
        val query = if (isOrgOwner) {
            db.collection("daily_reports").whereEqualTo("orgId", orgId)
        } else {
            db.collection("daily_reports").whereEqualTo("userId", uid)
        }
        return observeQuery("daily_reports", uid, query, DailyReport::class.java)
            .map { list -> list.sortedByDescending { it.dateKey } }
    }

    fun observeCoAdminsForMainAdmin(orgId: String): Flow<List<CoAdminAccount>> {
        val uid = requireUserId()
        val query = db.collection("co_admins").whereEqualTo("orgId", orgId)
        return observeQuery("co_admins", uid, query, CoAdminAccount::class.java)
            .map { list -> list.sortedWith(compareByDescending<CoAdminAccount> { it.active }.thenBy { it.fullName.lowercase() }) }
    }

    fun observeMyCoAdminRecord(email: String): Flow<CoAdminAccount?> = flow {
        val normalized = CoAdminCrypto.normalizeEmail(email)
        if (normalized.isBlank()) {
            emit(null)
            return@flow
        }
        val uid = requireUserId()
        val docId = CoAdminCrypto.emailToDocId(normalized)
        val path = "co_admins/$docId"
        emitAll(
            db.collection("co_admins").document(docId)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) snap.toObject(CoAdminAccount::class.java, ServerTimestampBehavior.ESTIMATE)
                    else null
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    emit(null)
                }
        )
    }

    fun observeMyCoAdminSession(uid: String): Flow<CoAdminSession?> = flow {
        require(uid.isNotBlank()) { "UID cannot be blank" }
        val path = "co_admin_sessions/$uid"
        emitAll(
            db.collection("co_admin_sessions").document(uid)
                .snapshots()
                .map { snap ->
                    if (snap.exists()) snap.toObject(CoAdminSession::class.java, ServerTimestampBehavior.ESTIMATE)
                    else null
                }
                .catch { error ->
                    val firestoreError = generateSequence(error) { it.cause }
                        .filterIsInstance<FirebaseFirestoreException>()
                        .firstOrNull()
                    if (firestoreError == null && error is CancellationException) throw error
                    val toLog = firestoreError ?: (error as? Exception)
                    if (toLog != null && auth.currentUser?.uid == uid) {
                        handleFirestoreError(toLog, OperationType.GET, path)
                    }
                    emit(null)
                }
        )
    }
}
