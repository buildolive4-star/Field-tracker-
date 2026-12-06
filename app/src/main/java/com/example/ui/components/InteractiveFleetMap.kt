package com.example.ui.components

import android.content.Intent
import android.net.Uri
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.data.model.DutyStatus
import com.example.data.model.Employee
import com.example.data.model.EmployeeStop
import com.example.data.model.GeofenceType
import com.example.data.model.GeofenceZone
import com.example.data.model.StopType
import com.example.ui.theme.Amber600
import com.example.ui.theme.Cobalt600
import com.example.ui.theme.Coral600
import com.example.ui.theme.Cyan400
import com.example.ui.theme.Emerald600
import com.example.ui.theme.Navy900
import com.example.ui.theme.PureWhite
import com.example.ui.theme.Sky500
import com.example.ui.theme.Slate500
import com.example.util.GeoAndTimeUtils
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.tan

private const val TILE_SIZE_PX = 256.0

private fun latLngToWorld(lat: Double, lng: Double, zoom: Double): Pair<Double, Double> {
    val safeLat = lat.coerceIn(-85.0511, 85.0511)
    val scale = TILE_SIZE_PX * 2.0.pow(zoom)
    val x = (lng + 180.0) / 360.0 * scale
    val latRad = Math.toRadians(safeLat)
    val y = (1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * scale
    return Pair(x, y)
}

@Composable
fun InteractiveFleetMap(
    employees: List<Employee>,
    selectedEmployeeId: String?,
    routeWaypoints: List<Pair<Double, Double>> = emptyList(),
    stops: List<EmployeeStop> = emptyList(),
    geofences: List<GeofenceZone> = emptyList(),
    focusLatLng: Pair<Double, Double>? = null,
    onSelectEmployee: (Employee) -> Unit = {},
    onSelectStop: (EmployeeStop) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val density = LocalDensity.current

    val initialCenter = remember(focusLatLng, employees, routeWaypoints, geofences) {
        when {
            focusLatLng != null && (focusLatLng.first != 0.0 || focusLatLng.second != 0.0) -> focusLatLng
            employees.any { it.lastLat != 0.0 || it.lastLng != 0.0 } -> {
                val active = employees.firstOrNull { it.id == selectedEmployeeId && (it.lastLat != 0.0 || it.lastLng != 0.0) }
                    ?: employees.first { it.lastLat != 0.0 || it.lastLng != 0.0 }
                Pair(active.lastLat, active.lastLng)
            }
            routeWaypoints.isNotEmpty() -> routeWaypoints.last()
            geofences.isNotEmpty() -> Pair(geofences.first().latitude, geofences.first().longitude)
            else -> Pair(28.6139, 77.2090) // Default fallback map viewport until first GPS lock arrives
        }
    }

    var centerLat by remember { mutableDoubleStateOf(initialCenter.first) }
    var centerLng by remember { mutableDoubleStateOf(initialCenter.second) }
    var zoomLevel by remember { mutableFloatStateOf(14f) }

    LaunchedEffect(focusLatLng, selectedEmployeeId) {
        val target = when {
            focusLatLng != null && (focusLatLng.first != 0.0 || focusLatLng.second != 0.0) -> focusLatLng
            else -> employees.firstOrNull { it.id == selectedEmployeeId && (it.lastLat != 0.0 || it.lastLng != 0.0) }
                ?.let { Pair(it.lastLat, it.lastLng) }
        }
        if (target != null) {
            centerLat = target.first
            centerLng = target.second
        }
    }

    val pulseTransition = rememberInfiniteTransition(label = "radarPulse")
    val pulseProgress by pulseTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pulseVal"
    )

    val tileZoom = zoomLevel.roundToInt().coerceIn(3, 18)

    BoxWithConstraints(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Color(0xFFE9F0F8))
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(18.dp))
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val newZoom = (zoomLevel + (zoom - 1f) * 2.2f).coerceIn(4f, 18f)
                    zoomLevel = newZoom
                    val scale = TILE_SIZE_PX * 2.0.pow(zoomLevel.toDouble())
                    val degreesPerPxLng = 360.0 / scale
                    val degreesPerPxLat = degreesPerPxLng * cos(Math.toRadians(centerLat))
                    centerLng = (centerLng - pan.x * degreesPerPxLng).coerceIn(-179.9, 179.9)
                    centerLat = (centerLat + pan.y * degreesPerPxLat).coerceIn(-84.5, 84.5)
                }
            }
            .testTag("interactive_fleet_map")
    ) {
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        val centerWorld = latLngToWorld(centerLat, centerLng, tileZoom.toDouble())

        // 1. Live OpenStreetMap Cartographic Tile Layer (graceful vector grid underneath if offline)
        Canvas(modifier = Modifier.fillMaxSize()) {
            val gridStep = 48.dp.toPx()
            val gridColor = Color(0xFFD5E1EE)
            var gx = 0f
            while (gx < size.width) {
                drawLine(gridColor, Offset(gx, 0f), Offset(gx, size.height), strokeWidth = 1f)
                gx += gridStep
            }
            var gy = 0f
            while (gy < size.height) {
                drawLine(gridColor, Offset(0f, gy), Offset(size.width, gy), strokeWidth = 1f)
                gy += gridStep
            }
        }

        val centerTileX = floor(centerWorld.first / TILE_SIZE_PX).toInt()
        val centerTileY = floor(centerWorld.second / TILE_SIZE_PX).toInt()
        val maxTileIndex = (1 shl tileZoom) - 1
        val tileDp = with(density) { TILE_SIZE_PX.toFloat().toDp() }

        for (dx in -2..2) {
            for (dy in -2..2) {
                val tx = centerTileX + dx
                val ty = centerTileY + dy
                if (tx in 0..maxTileIndex && ty in 0..maxTileIndex) {
                    val leftPx = (tx * TILE_SIZE_PX - centerWorld.first + widthPx / 2.0).roundToInt()
                    val topPx = (ty * TILE_SIZE_PX - centerWorld.second + heightPx / 2.0).roundToInt()
                    val tileUrl = "https://tile.openstreetmap.org/$tileZoom/$tx/$ty.png"
                    AsyncImage(
                        model = ImageRequest.Builder(context)
                            .data(tileUrl)
                            .addHeader("User-Agent", "FieldPulseAndroid/1.0")
                            .crossfade(false)
                            .build(),
                        contentDescription = null,
                        contentScale = ContentScale.FillBounds,
                        modifier = Modifier
                            .offset { IntOffset(leftPx, topPx) }
                            .size(tileDp)
                    )
                }
            }
        }

        fun project(lat: Double, lng: Double): Offset {
            val w = latLngToWorld(lat, lng, tileZoom.toDouble())
            return Offset(
                x = (w.first - centerWorld.first + widthPx / 2.0).toFloat(),
                y = (w.second - centerWorld.second + heightPx / 2.0).toFloat()
            )
        }

        val metersPerPixel = 156543.03392 * cos(Math.toRadians(centerLat)) / 2.0.pow(tileZoom.toDouble())

        // 2. Geofence Circles + Route Polylines + Pulsing Radar Rings Canvas Overlay
        Canvas(modifier = Modifier.fillMaxSize()) {
            // Geofences
            geofences.filter { it.active }.forEach { fence ->
                val center = project(fence.latitude, fence.longitude)
                val radiusPx = (fence.radiusMeters / metersPerPixel).toFloat().coerceIn(18f, 340f)
                val fenceColor = when (fence.fenceType) {
                    GeofenceType.OFFICE.name -> Navy900
                    GeofenceType.CUSTOMER.name -> Emerald600
                    else -> Cobalt600
                }
                drawCircle(
                    color = fenceColor.copy(alpha = 0.14f),
                    radius = radiusPx,
                    center = center
                )
                drawCircle(
                    color = fenceColor.copy(alpha = 0.75f),
                    radius = radiusPx,
                    center = center,
                    style = Stroke(
                        width = 2.5f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f))
                    )
                )
            }

            // Route History Polyline
            if (routeWaypoints.size >= 2) {
                val path = Path()
                routeWaypoints.forEachIndexed { idx, (lat, lng) ->
                    val pt = project(lat, lng)
                    if (idx == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
                }
                drawPath(
                    path = path,
                    color = Navy900.copy(alpha = 0.35f),
                    style = Stroke(width = 11f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                drawPath(
                    path = path,
                    brush = Brush.linearGradient(listOf(Cobalt600, Sky500, Cyan400)),
                    style = Stroke(width = 6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                )
                // Start & End anchors
                val startPt = project(routeWaypoints.first().first, routeWaypoints.first().second)
                val endPt = project(routeWaypoints.last().first, routeWaypoints.last().second)
                drawCircle(Emerald600, radius = 10f, center = startPt)
                drawCircle(PureWhite, radius = 4.5f, center = startPt)
                drawCircle(Coral600, radius = 10f, center = endPt)
                drawCircle(PureWhite, radius = 4.5f, center = endPt)
            }

            // Live pulsing rings for active ON_DUTY employees
            employees.filter { it.online && (it.lastLat != 0.0 || it.lastLng != 0.0) }.forEach { emp ->
                val pt = project(emp.lastLat, emp.lastLng)
                val ringColor = if (emp.dutyStatus == DutyStatus.ON_BREAK.name) Amber600 else Emerald600
                drawCircle(
                    color = ringColor.copy(alpha = (1f - pulseProgress) * 0.45f),
                    radius = 16f + pulseProgress * 34f,
                    center = pt
                )
            }
        }

        // 3. Interactive Stop Markers
        stops.filter { it.latitude != 0.0 || it.longitude != 0.0 }.forEachIndexed { idx, stop ->
            val pt = project(stop.latitude, stop.longitude)
            if (pt.x in -60f..(widthPx + 60f) && pt.y in -60f..(heightPx + 60f)) {
                val badgeColor = when (stop.stopType) {
                    StopType.UNPLANNED.name, StopType.LONG_STOP.name -> Coral600
                    StopType.CUSTOMER_VISIT.name -> Emerald600
                    else -> Amber600
                }
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = badgeColor,
                    shadowElevation = 4.dp,
                    modifier = Modifier
                        .offset { IntOffset((pt.x - 24f).roundToInt(), (pt.y - 26f).roundToInt()) }
                        .clickable { onSelectStop(stop) }
                ) {
                    Text(
                        text = "S${idx + 1} · ${stop.durationMinutes}m",
                        color = PureWhite,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                    )
                }
            }
        }

        // 4. Interactive Employee Markers
        employees.filter { it.lastLat != 0.0 || it.lastLng != 0.0 }.forEach { emp ->
            val pt = project(emp.lastLat, emp.lastLng)
            if (pt.x in -80f..(widthPx + 80f) && pt.y in -80f..(heightPx + 80f)) {
                val isSelected = emp.id == selectedEmployeeId
                val markerColor = when {
                    !emp.online -> Slate500
                    emp.dutyStatus == DutyStatus.ON_BREAK.name -> Amber600
                    else -> Emerald600
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier
                        .offset { IntOffset((pt.x - 42f).roundToInt(), (pt.y - 44f).roundToInt()) }
                        .clickable { onSelectEmployee(emp) }
                ) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = if (isSelected) Navy900 else PureWhite,
                        shadowElevation = if (isSelected) 6.dp else 3.dp,
                        modifier = Modifier.border(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) Cyan400 else markerColor,
                            shape = RoundedCornerShape(10.dp)
                        )
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(markerColor)
                            )
                            Spacer(Modifier.width(5.dp))
                            Text(
                                text = emp.fullName.substringBefore(" "),
                                color = if (isSelected) PureWhite else Navy900,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    Box(
                        modifier = Modifier
                            .size(if (isSelected) 16.dp else 13.dp)
                            .clip(CircleShape)
                            .background(markerColor)
                            .border(2.5.dp, PureWhite, CircleShape)
                    )
                }
            }
        }

        // 5. Top-Left Coordinate & Telemetry Status Chip
        Surface(
            shape = RoundedCornerShape(12.dp),
            color = Navy900.copy(alpha = 0.88f),
            modifier = Modifier
                .align(Alignment.TopStart)
                .padding(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(8.dp)
                        .clip(CircleShape)
                        .background(Emerald600)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "LIVE GPS · ${GeoAndTimeUtils.formatCoord(centerLat, centerLng)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = PureWhite
                )
            }
        }

        // 6. Right-Side Zoom, Recenter, and External Google Maps Controls
        Column(
            verticalArrangement = Arrangement.spacedBy(6.dp),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(10.dp)
        ) {
            Surface(shape = CircleShape, color = PureWhite, shadowElevation = 4.dp) {
                IconButton(
                    onClick = { zoomLevel = (zoomLevel + 1f).coerceAtMost(18f) },
                    modifier = Modifier.size(40.dp).testTag("map_zoom_in")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Zoom in", tint = Navy900, modifier = Modifier.size(20.dp))
                }
            }
            Surface(shape = CircleShape, color = PureWhite, shadowElevation = 4.dp) {
                IconButton(
                    onClick = { zoomLevel = (zoomLevel - 1f).coerceAtLeast(4f) },
                    modifier = Modifier.size(40.dp).testTag("map_zoom_out")
                ) {
                    Icon(Icons.Default.Remove, contentDescription = "Zoom out", tint = Navy900, modifier = Modifier.size(20.dp))
                }
            }
            Surface(shape = CircleShape, color = PureWhite, shadowElevation = 4.dp) {
                IconButton(
                    onClick = {
                        centerLat = initialCenter.first
                        centerLng = initialCenter.second
                        zoomLevel = 14.5f
                    },
                    modifier = Modifier.size(40.dp).testTag("map_recenter")
                ) {
                    Icon(Icons.Default.MyLocation, contentDescription = "Recenter map", tint = Cobalt600, modifier = Modifier.size(20.dp))
                }
            }
            Surface(shape = CircleShape, color = Navy900, shadowElevation = 4.dp) {
                IconButton(
                    onClick = {
                        val uri = Uri.parse("geo:$centerLat,$centerLng?q=$centerLat,$centerLng(FieldPulse+Location)")
                        val intent = Intent(Intent.ACTION_VIEW, uri).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        }
                        runCatching { context.startActivity(intent) }
                    },
                    modifier = Modifier.size(40.dp).testTag("map_open_external")
                ) {
                    Icon(Icons.Default.Navigation, contentDescription = "Open in Google Maps", tint = Cyan400, modifier = Modifier.size(19.dp))
                }
            }
        }

        // 7. Bottom-Left Map Attribution & Legend
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = PureWhite.copy(alpha = 0.88f),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
            ) {
                LegendDot(Emerald600, "On Duty")
                LegendDot(Amber600, "Stop/Break")
                LegendDot(Cobalt600, "Route")
            }
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(Modifier.width(4.dp))
        Text(
            text = label,
            fontSize = 10.sp,
            fontWeight = FontWeight.Medium,
            color = Navy900
        )
    }
}
