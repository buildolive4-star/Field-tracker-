package com.example.location

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.location.Location
import android.os.BatteryManager
import android.os.Build
import android.os.IBinder
import android.os.Looper
import android.util.Log
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow

data class LiveGpsFix(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Double,
    val speedMps: Double,
    val source: String,
    val batteryPercent: Int,
    val timestampMillis: Long
)

object LocationTelemetryBus {
    private val _latestFix = MutableStateFlow<LiveGpsFix?>(null)
    val latestFix: StateFlow<LiveGpsFix?> = _latestFix.asStateFlow()

    private val _isTrackingActive = MutableStateFlow(false)
    val isTrackingActive: StateFlow<Boolean> = _isTrackingActive.asStateFlow()

    private val _gpsSignalStatus = MutableStateFlow("Idle")
    val gpsSignalStatus: StateFlow<String> = _gpsSignalStatus.asStateFlow()

    private val _fixEvents = MutableSharedFlow<LiveGpsFix>(extraBufferCapacity = 32)
    val fixEvents: SharedFlow<LiveGpsFix> = _fixEvents.asSharedFlow()

    fun emitFix(fix: LiveGpsFix) {
        _latestFix.value = fix
        _gpsSignalStatus.value = when {
            fix.accuracyMeters <= 15.0 -> "Strong GPS (±${fix.accuracyMeters.toInt()}m)"
            fix.accuracyMeters <= 50.0 -> "Good Signal (±${fix.accuracyMeters.toInt()}m)"
            else -> "Weak Signal (±${fix.accuracyMeters.toInt()}m)"
        }
        _fixEvents.tryEmit(fix)
    }

    fun setTrackingState(active: Boolean, statusLabel: String) {
        _isTrackingActive.value = active
        _gpsSignalStatus.value = statusLabel
    }
}

class FieldTrackingService : Service() {

    private lateinit var fusedClient: FusedLocationProviderClient
    private var locationCallback: LocationCallback? = null

    override fun onCreate() {
        super.onCreate()
        fusedClient = LocationServices.getFusedLocationProviderClient(this)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopTracking()
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                val intervalSec = intent?.getIntExtra(EXTRA_INTERVAL_SEC, 15)?.coerceIn(5, 300) ?: 15
                val batterySaver = intent?.getBooleanExtra(EXTRA_BATTERY_SAVER, false) ?: false
                startForegroundSafe()
                startTracking(intervalSec, batterySaver)
                return START_STICKY
            }
        }
    }

    private fun startForegroundSafe() {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            this, 0, openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("FieldPulse — On Duty")
            .setContentText("Transparent GPS duty tracking active. Tap to manage duty.")
            .setOngoing(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(pendingIntent)
            .build()

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun startTracking(intervalSeconds: Int, batterySaver: Boolean) {
        val fineGranted = ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED
        val coarseGranted = ActivityCompat.checkSelfPermission(this, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED
        if (!fineGranted && !coarseGranted) {
            LocationTelemetryBus.setTrackingState(false, "Location permission required")
            stopSelf()
            return
        }

        stopLocationUpdatesOnly()
        LocationTelemetryBus.setTrackingState(true, "Acquiring GPS lock...")

        val priority = if (batterySaver) {
            Priority.PRIORITY_BALANCED_POWER_ACCURACY
        } else {
            Priority.PRIORITY_HIGH_ACCURACY
        }

        val request = LocationRequest.Builder(priority, intervalSeconds * 1000L)
            .setMinUpdateIntervalMillis((intervalSeconds * 500L).coerceAtLeast(3000L))
            .setWaitForAccurateLocation(false)
            .build()

        val callback = object : LocationCallback() {
            override fun onLocationResult(result: LocationResult) {
                val loc = result.lastLocation ?: return
                publishLocation(loc)
            }
        }
        locationCallback = callback

        try {
            fusedClient.lastLocation.addOnSuccessListener { loc ->
                if (loc != null) publishLocation(loc)
            }
            fusedClient.requestLocationUpdates(request, callback, Looper.getMainLooper())
        } catch (e: SecurityException) {
            Log.e(TAG, "Location permission revoked", e)
            LocationTelemetryBus.setTrackingState(false, "GPS unavailable")
            stopSelf()
        }
    }

    private fun publishLocation(location: Location) {
        val bm = getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
        val battery = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY)?.coerceIn(0, 100) ?: 100
        val source = when (location.provider?.lowercase()) {
            "gps" -> "GPS"
            "network" -> "NETWORK"
            else -> "FUSED"
        }
        LocationTelemetryBus.emitFix(
            LiveGpsFix(
                latitude = location.latitude,
                longitude = location.longitude,
                accuracyMeters = location.accuracy.toDouble(),
                speedMps = location.speed.toDouble().coerceAtLeast(0.0),
                source = source,
                batteryPercent = battery,
                timestampMillis = System.currentTimeMillis()
            )
        )
    }

    private fun stopLocationUpdatesOnly() {
        locationCallback?.let { fusedClient.removeLocationUpdates(it) }
        locationCallback = null
    }

    private fun stopTracking() {
        stopLocationUpdatesOnly()
        LocationTelemetryBus.setTrackingState(false, "Off Duty — Tracking Stopped")
    }

    override fun onDestroy() {
        stopTracking()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = getSystemService(NotificationManager::class.java)
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_tracking),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Shows when FieldPulse GPS duty tracking is active."
            }
            manager?.createNotificationChannel(channel)
        }
    }

    companion object {
        private const val TAG = "FieldTrackingService"
        private const val CHANNEL_ID = "fieldpulse_duty_tracking"
        private const val NOTIFICATION_ID = 4101
        private const val ACTION_START = "com.example.action.START_DUTY_TRACKING"
        private const val ACTION_STOP = "com.example.action.STOP_DUTY_TRACKING"
        private const val EXTRA_INTERVAL_SEC = "interval_sec"
        private const val EXTRA_BATTERY_SAVER = "battery_saver"

        fun start(context: Context, intervalSeconds: Int, batterySaver: Boolean) {
            val intent = Intent(context, FieldTrackingService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_INTERVAL_SEC, intervalSeconds)
                putExtra(EXTRA_BATTERY_SAVER, batterySaver)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, FieldTrackingService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
