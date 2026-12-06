package com.example.util

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.Base64
import java.io.ByteArrayOutputStream
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

object GeoAndTimeUtils {

    private const val EARTH_RADIUS_METERS = 6371000.0

    fun distanceMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        if (lat1 == 0.0 && lng1 == 0.0) return 0.0
        if (lat2 == 0.0 && lng2 == 0.0) return 0.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLng / 2).pow(2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return EARTH_RADIUS_METERS * c
    }

    fun distanceKm(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double =
        distanceMeters(lat1, lng1, lat2, lng2) / 1000.0

    fun todayDateKey(millis: Long = System.currentTimeMillis()): String {
        val sdf = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        return sdf.format(Date(millis))
    }

    fun formatTime(millis: Long): String {
        if (millis <= 0L) return "--:--"
        val sdf = SimpleDateFormat("hh:mm a", Locale.US)
        return sdf.format(Date(millis))
    }

    fun formatDateTime(millis: Long): String {
        if (millis <= 0L) return "Never"
        val sdf = SimpleDateFormat("dd MMM, hh:mm a", Locale.US)
        return sdf.format(Date(millis))
    }

    fun formatRelativeAge(millis: Long): String {
        if (millis <= 0L) return "No GPS fix yet"
        val diffSec = ((System.currentTimeMillis() - millis) / 1000L).coerceAtLeast(0L)
        return when {
            diffSec < 15 -> "Just now"
            diffSec < 60 -> "${diffSec}s ago"
            diffSec < 3600 -> "${diffSec / 60}m ago"
            else -> "${diffSec / 3600}h ago"
        }
    }

    fun formatDurationMinutes(minutes: Long): String {
        val safe = minutes.coerceAtLeast(0L)
        val hrs = safe / 60
        val mins = safe % 60
        return when {
            hrs > 0 && mins > 0 -> "${hrs}h ${mins}m"
            hrs > 0 -> "${hrs}h 0m"
            else -> "${mins}m"
        }
    }

    fun formatElapsedSeconds(totalSeconds: Long): String {
        val safe = totalSeconds.coerceAtLeast(0L)
        val hrs = safe / 3600
        val mins = (safe % 3600) / 60
        val secs = safe % 60
        return String.format(Locale.US, "%02d:%02d:%02d", hrs, mins, secs)
    }

    fun formatCoord(lat: Double, lng: Double): String {
        if (lat == 0.0 && lng == 0.0) return "No GPS Fix"
        return String.format(Locale.US, "%.5f, %.5f", lat, lng)
    }

    fun calculateLateMinutes(dutyStartMillis: Long, shiftStartHHmm: String): Long {
        val parts = shiftStartHHmm.split(":")
        val hour = parts.getOrNull(0)?.toIntOrNull() ?: 9
        val minute = parts.getOrNull(1)?.toIntOrNull() ?: 0
        val cal = Calendar.getInstance().apply {
            timeInMillis = dutyStartMillis
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val diffMins = (dutyStartMillis - cal.timeInMillis) / 60000L
        return diffMins.coerceAtLeast(0L).coerceAtMost(720L)
    }

    fun calculateEarlyDepartureMinutes(dutyEndMillis: Long, shiftEndHHmm: String): Long {
        val parts = shiftEndHHmm.split(":")
        val hour = parts.getOrNull(0)?.toIntOrNull() ?: 18
        val minute = parts.getOrNull(1)?.toIntOrNull() ?: 0
        val cal = Calendar.getInstance().apply {
            timeInMillis = dutyEndMillis
            set(Calendar.HOUR_OF_DAY, hour)
            set(Calendar.MINUTE, minute)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }
        val diffMins = (cal.timeInMillis - dutyEndMillis) / 60000L
        return diffMins.coerceAtLeast(0L).coerceAtMost(720L)
    }

    fun calculatePerformanceScore(
        workingMinutes: Long,
        waitingMinutes: Long,
        visitsCount: Long,
        lateMinutes: Long,
        distanceKm: Double
    ): Long {
        val workPts = ((workingMinutes.toDouble() / 480.0) * 40.0).coerceAtMost(40.0)
        val visitPts = (visitsCount * 10.0).coerceAtMost(35.0)
        val distancePts = (distanceKm * 0.8).coerceAtMost(15.0)
        val punctualityPts = (10.0 - (lateMinutes * 0.25)).coerceAtLeast(0.0)
        val waitPenalty = ((waitingMinutes - 45L).coerceAtLeast(0L) * 0.2).coerceAtMost(15.0)
        return (workPts + visitPts + distancePts + punctualityPts - waitPenalty)
            .roundToInt()
            .coerceIn(0, 100)
            .toLong()
    }

    fun calculateProductivePercent(workingMinutes: Long, waitingMinutes: Long): Long {
        if (workingMinutes <= 0L) return 100L
        val productive = (workingMinutes - waitingMinutes).coerceAtLeast(0L)
        return ((productive * 100L) / workingMinutes).coerceIn(0L, 100L)
    }

    fun encodeBitmapToThumbnailBase64(bitmap: Bitmap, maxDim: Int = 380): String {
        val ratio = minOf(maxDim.toFloat() / bitmap.width, maxDim.toFloat() / bitmap.height, 1f)
        val targetW = (bitmap.width * ratio).roundToInt().coerceAtLeast(1)
        val targetH = (bitmap.height * ratio).roundToInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(bitmap, targetW, targetH, true)
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, 58, out)
        return Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP)
    }

    fun encodeUriToThumbnailBase64(context: Context, uri: Uri): String? {
        return try {
            context.contentResolver.openInputStream(uri)?.use { stream ->
                val bmp = BitmapFactory.decodeStream(stream) ?: return null
                encodeBitmapToThumbnailBase64(bmp)
            }
        } catch (_: Exception) {
            null
        }
    }

    fun decodeBase64ToBitmap(base64: String?): Bitmap? {
        if (base64.isNullOrBlank()) return null
        return try {
            val bytes = Base64.decode(base64, Base64.DEFAULT)
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
        } catch (_: Exception) {
            null
        }
    }

    fun parseWaypoints(waypoints: List<String>): List<Pair<Double, Double>> {
        return waypoints.mapNotNull { entry ->
            val parts = entry.split(",")
            val lat = parts.getOrNull(0)?.toDoubleOrNull()
            val lng = parts.getOrNull(1)?.toDoubleOrNull()
            if (lat != null && lng != null) Pair(lat, lng) else null
        }
    }
}
