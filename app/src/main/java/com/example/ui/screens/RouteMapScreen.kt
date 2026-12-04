package com.example.ui.screens

import android.content.Context
import android.graphics.BitmapFactory
import android.util.LruCache
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.Remove
import androidx.compose.material.icons.filled.Route
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.model.DailyRouteState
import com.example.model.RoutePoint
import com.example.ui.theme.CyberCyan
import com.example.ui.theme.NeonGreen
import com.example.ui.theme.ObsidianCard
import com.example.ui.theme.ObsidianCardElevated
import com.example.ui.theme.ObsidianVoid
import com.example.ui.theme.SignalAmber
import com.example.ui.theme.TerminalDivider
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sinh
import kotlin.math.tan
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun RouteMapScreen(
  routeState: DailyRouteState,
  locationGranted: Boolean,
  onToggleTracking: (Boolean) -> Unit,
  onRequestLocationPermission: () -> Unit,
  onResetRoute: () -> Unit,
  onNavigateBack: () -> Unit,
  modifier: Modifier = Modifier,
) {
  BackHandler(onBack = onNavigateBack)

  val context = LocalContext.current
  val defaultLat = 22.5726
  val defaultLng = 88.3639

  var zoom by remember { mutableIntStateOf(14) }
  var centerLat by remember { mutableDoubleStateOf(routeState.points.lastOrNull()?.latitude ?: defaultLat) }
  var centerLng by remember { mutableDoubleStateOf(routeState.points.lastOrNull()?.longitude ?: defaultLng) }
  var autoFollow by remember { mutableStateOf(true) }

  LaunchedEffect(routeState.points.size) {
    if (autoFollow && routeState.points.isNotEmpty()) {
      val latest = routeState.points.last()
      centerLat = latest.latitude
      centerLng = latest.longitude
    }
  }

  val fitRouteToBounds: () -> Unit = {
    val pts = routeState.points
    if (pts.isNotEmpty()) {
      val minLat = pts.minOf { it.latitude }
      val maxLat = pts.maxOf { it.latitude }
      val minLng = pts.minOf { it.longitude }
      val maxLng = pts.maxOf { it.longitude }
      centerLat = (minLat + maxLat) / 2.0
      centerLng = (minLng + maxLng) / 2.0
      val span = max(maxLat - minLat, maxLng - minLng)
      zoom =
        when {
          span < 0.004 -> 16
          span < 0.012 -> 15
          span < 0.035 -> 14
          span < 0.08 -> 13
          span < 0.2 -> 12
          span < 0.5 -> 11
          else -> 10
        }
      autoFollow = true
    } else {
      centerLat = defaultLat
      centerLng = defaultLng
      zoom = 13
    }
  }

  LazyColumn(
    modifier = modifier.fillMaxSize().testTag("route_map_screen"),
    contentPadding = PaddingValues(16.dp),
    verticalArrangement = Arrangement.spacedBy(14.dp),
  ) {
    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        Column {
          Text(
            text = "TODAY'S ROUTE MAP",
            style =
              MaterialTheme.typography.headlineSmall.copy(
                brush = Brush.horizontalGradient(listOf(NeonGreen, CyberCyan)),
                shadow = Shadow(color = NeonGreen.copy(alpha = 0.35f), blurRadius = 12f),
              ),
          )
          Text(
            text = "DAILY DISTANCE & LIVE ROUTE",
            style = MaterialTheme.typography.labelSmall,
            color = TextMuted,
          )
        }

        Surface(
          shape = RoundedCornerShape(8.dp),
          color = if (routeState.trackingEnabled) NeonGreen.copy(alpha = 0.16f) else ObsidianCardElevated,
          border =
            BorderStroke(
              1.dp,
              if (routeState.trackingEnabled) NeonGreen.copy(alpha = 0.5f) else TerminalDivider,
            ),
        ) {
          Text(
            text = if (routeState.trackingEnabled) "LIVE GPS" else "OFF",
            style = MaterialTheme.typography.labelSmall,
            color = if (routeState.trackingEnabled) NeonGreen else TextMuted,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
          )
        }
      }
    }

    item {
      Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = ObsidianCard),
        border =
          BorderStroke(
            1.dp,
            if (routeState.trackingEnabled) NeonGreen.copy(alpha = 0.55f) else TerminalDivider,
          ),
      ) {
        Row(
          modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 12.dp),
          verticalAlignment = Alignment.CenterVertically,
        ) {
          Box(contentAlignment = Alignment.Center, modifier = Modifier.size(38.dp)) {
            Box(
              modifier =
                Modifier.size(34.dp)
                  .blur(8.dp)
                  .background(
                    (if (routeState.trackingEnabled) NeonGreen else CyberCyan).copy(alpha = 0.35f),
                    shape = CircleShape,
                  ),
            )
            Icon(
              imageVector = Icons.Filled.MyLocation,
              contentDescription = null,
              tint = if (routeState.trackingEnabled) NeonGreen else CyberCyan,
              modifier = Modifier.size(22.dp),
            )
          }
          Spacer(modifier = Modifier.width(10.dp))
          Column(modifier = Modifier.weight(1f)) {
            Text(
              text = "All-Day GPS Distance Tracking",
              style = MaterialTheme.typography.titleMedium,
              color = TextPrimary,
            )
            Text(
              text =
                when {
                  !locationGranted -> "Grant Location permission to start recording km"
                  routeState.trackingEnabled -> "Recording route • Toggle OFF anytime to save battery"
                  else -> "Currently OFF • Tap switch when ready to track"
                },
              style = MaterialTheme.typography.bodyMedium,
              color = TextMuted,
            )
          }
          Switch(
            checked = routeState.trackingEnabled,
            onCheckedChange = onToggleTracking,
            modifier = Modifier.testTag("toggle_route_tracking"),
            colors =
              SwitchDefaults.colors(
                checkedThumbColor = ObsidianVoid,
                checkedTrackColor = NeonGreen,
                uncheckedThumbColor = TextMuted,
                uncheckedTrackColor = ObsidianVoid,
                uncheckedBorderColor = TerminalDivider,
              ),
          )
        }
      }
    }

    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
      ) {
        RouteStatBox(
          label = "TODAY KM",
          value = String.format(Locale.US, "%.2f km", routeState.totalDistanceKm),
          accent = NeonGreen,
          tag = "route_total_km_text",
          modifier = Modifier.weight(1f),
        )
        RouteStatBox(
          label = "ROUTE PTS",
          value = routeState.points.size.toString(),
          accent = CyberCyan,
          tag = "route_points_count",
          modifier = Modifier.weight(1f),
        )
        RouteStatBox(
          label = "SPEED",
          value = "${routeState.currentSpeedKmh.roundToInt()} km/h",
          accent = SignalAmber,
          tag = "route_speed_text",
          modifier = Modifier.weight(1f),
        )
      }
    }

    item {
      DarkRouteMapCanvasCard(
        context = context,
        points = routeState.points,
        centerLat = centerLat,
        centerLng = centerLng,
        zoom = zoom,
        locationGranted = locationGranted,
        trackingEnabled = routeState.trackingEnabled,
        onPanByPixels = { dx, dy ->
          autoFollow = false
          val worldPx = 256.0 * 2.0.pow(zoom)
          val cx = lonToWorldX(centerLng, worldPx) - dx
          val cy = latToWorldY(centerLat, worldPx) - dy
          centerLng = worldXToLon(cx, worldPx).coerceIn(-179.9, 179.9)
          centerLat = worldYToLat(cy, worldPx).coerceIn(-85.0, 85.0)
        },
        onZoomChange = { delta ->
          zoom = (zoom + delta).coerceIn(4, 18)
        },
        onFitRoute = fitRouteToBounds,
        onEnableTracking = {
          if (!locationGranted) onRequestLocationPermission() else onToggleTracking(true)
        },
      )
    }

    item {
      Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
      ) {
        val lastUpdateText =
          routeState.lastUpdatedMs?.let { ts ->
            "Updated: ${SimpleDateFormat("HH:mm:ss", Locale.US).format(Date(ts))}"
          } ?: "Resets automatically each new day"
        Text(
          text = lastUpdateText,
          style = MaterialTheme.typography.labelSmall,
          color = TextMuted,
        )

        OutlinedButton(
          onClick = onResetRoute,
          enabled = routeState.totalDistanceKm > 0.0 || routeState.points.isNotEmpty(),
          shape = RoundedCornerShape(10.dp),
          border = BorderStroke(1.dp, TerminalDivider),
          modifier = Modifier.height(48.dp).testTag("btn_reset_route"),
        ) {
          Icon(
            imageVector = Icons.Filled.DeleteOutline,
            contentDescription = null,
            tint = CyberCyan,
            modifier = Modifier.size(18.dp),
          )
          Spacer(modifier = Modifier.width(6.dp))
          Text(
            text = "RESET TODAY KM",
            style = MaterialTheme.typography.labelMedium,
            color = CyberCyan,
          )
        }
      }
    }

    item { Spacer(modifier = Modifier.height(12.dp)) }
  }
}

@Composable
private fun RouteStatBox(
  label: String,
  value: String,
  accent: Color,
  tag: String,
  modifier: Modifier = Modifier,
) {
  Surface(
    modifier = modifier,
    shape = RoundedCornerShape(14.dp),
    color = ObsidianCardElevated,
    border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
  ) {
    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
      Text(text = label, style = MaterialTheme.typography.labelSmall, color = TextMuted)
      Spacer(modifier = Modifier.height(2.dp))
      Text(
        text = value,
        style = MaterialTheme.typography.titleMedium,
        color = accent,
        modifier = Modifier.testTag(tag),
      )
    }
  }
}

@Composable
private fun DarkRouteMapCanvasCard(
  context: Context,
  points: List<RoutePoint>,
  centerLat: Double,
  centerLng: Double,
  zoom: Int,
  locationGranted: Boolean,
  trackingEnabled: Boolean,
  onPanByPixels: (Float, Float) -> Unit,
  onZoomChange: (Int) -> Unit,
  onFitRoute: () -> Unit,
  onEnableTracking: () -> Unit,
) {
  val tileCache = remember { OsmTileCache(context) }
  var tileVersion by remember { mutableIntStateOf(0) }
  var canvasWidthPx by remember { mutableIntStateOf(0) }
  var canvasHeightPx by remember { mutableIntStateOf(0) }

  val tileSizePx = 256
  val worldPx = tileSizePx * 2.0.pow(zoom)
  val maxTiles = 1 shl zoom

  LaunchedEffect(zoom, centerLat, centerLng, canvasWidthPx, canvasHeightPx) {
    if (canvasWidthPx <= 0 || canvasHeightPx <= 0) return@LaunchedEffect
    val centerWorldX = lonToWorldX(centerLng, worldPx)
    val centerWorldY = latToWorldY(centerLat, worldPx)
    val startTileX = floor((centerWorldX - canvasWidthPx / 2.0) / tileSizePx).toInt()
    val endTileX = floor((centerWorldX + canvasWidthPx / 2.0) / tileSizePx).toInt()
    val startTileY = floor((centerWorldY - canvasHeightPx / 2.0) / tileSizePx).toInt()
    val endTileY = floor((centerWorldY + canvasHeightPx / 2.0) / tileSizePx).toInt()

    for (tx in startTileX..endTileX) {
      for (ty in startTileY..endTileY) {
        if (ty < 0 || ty >= maxTiles) continue
        val wrappedX = ((tx % maxTiles) + maxTiles) % maxTiles
        if (tileCache.getCached(zoom, wrappedX, ty) == null) {
          launch {
            val loaded = tileCache.loadTile(zoom, wrappedX, ty)
            if (loaded != null) {
              tileVersion++
            }
          }
        }
      }
    }
  }

  Card(
    modifier = Modifier.fillMaxWidth().height(360.dp).testTag("route_map_canvas"),
    shape = RoundedCornerShape(18.dp),
    colors = CardDefaults.cardColors(containerColor = ObsidianVoid),
    border = BorderStroke(1.2.dp, CyberCyan.copy(alpha = 0.5f)),
  ) {
    Box(modifier = Modifier.fillMaxSize()) {
      Canvas(
        modifier =
          Modifier
            .fillMaxSize()
            .pointerInput(zoom) {
              var zoomAccumulator = 1f
              detectTransformGestures { _, pan, zoomFactor, _ ->
                if (abs(pan.x) > 0.5f || abs(pan.y) > 0.5f) {
                  onPanByPixels(pan.x, pan.y)
                }
                zoomAccumulator *= zoomFactor
                if (zoomAccumulator > 1.35f) {
                  onZoomChange(1)
                  zoomAccumulator = 1f
                } else if (zoomAccumulator < 0.72f) {
                  onZoomChange(-1)
                  zoomAccumulator = 1f
                }
              }
            },
      ) {
        val currentTileVersion = tileVersion // subscribe to tile updates
        if (currentTileVersion >= 0) {
          canvasWidthPx = size.width.roundToInt()
          canvasHeightPx = size.height.roundToInt()
        }

        drawRect(color = Color(0xFF060C09))

        val centerWorldX = lonToWorldX(centerLng, worldPx)
        val centerWorldY = latToWorldY(centerLat, worldPx)
        val originWorldX = centerWorldX - size.width / 2.0
        val originWorldY = centerWorldY - size.height / 2.0

        val startTileX = floor(originWorldX / tileSizePx).toInt()
        val endTileX = floor((originWorldX + size.width) / tileSizePx).toInt()
        val startTileY = floor(originWorldY / tileSizePx).toInt()
        val endTileY = floor((originWorldY + size.height) / tileSizePx).toInt()

        for (tx in startTileX..endTileX) {
          for (ty in startTileY..endTileY) {
            if (ty < 0 || ty >= maxTiles) continue
            val wrappedX = ((tx % maxTiles) + maxTiles) % maxTiles
            val left = (tx * tileSizePx - originWorldX).roundToInt()
            val top = (ty * tileSizePx - originWorldY).roundToInt()
            val bmp = tileCache.getCached(zoom, wrappedX, ty)
            if (bmp != null) {
              drawImage(
                image = bmp,
                dstOffset = IntOffset(left, top),
                dstSize = IntSize(tileSizePx + 1, tileSizePx + 1),
                colorFilter = darkMapTileFilter,
              )
            } else {
              drawLine(
                color = NeonGreen.copy(alpha = 0.06f),
                start = Offset(left.toFloat(), top.toFloat()),
                end = Offset(left.toFloat(), (top + tileSizePx).toFloat()),
                strokeWidth = 1f,
              )
              drawLine(
                color = NeonGreen.copy(alpha = 0.06f),
                start = Offset(left.toFloat(), top.toFloat()),
                end = Offset((left + tileSizePx).toFloat(), top.toFloat()),
                strokeWidth = 1f,
              )
            }
          }
        }

        if (points.isNotEmpty()) {
          val path = Path()
          var startOffset: Offset? = null
          var endOffset: Offset? = null
          points.forEachIndexed { idx, pt ->
            val sx = (lonToWorldX(pt.longitude, worldPx) - originWorldX).toFloat()
            val sy = (latToWorldY(pt.latitude, worldPx) - originWorldY).toFloat()
            val offset = Offset(sx, sy)
            if (idx == 0) {
              path.moveTo(sx, sy)
              startOffset = offset
            } else {
              path.lineTo(sx, sy)
            }
            endOffset = offset
          }

          if (points.size >= 2) {
            drawPath(
              path = path,
              color = CyberCyan.copy(alpha = 0.28f),
              style = Stroke(width = 16f, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
            drawPath(
              path = path,
              brush = Brush.linearGradient(listOf(CyberCyan, NeonGreen)),
              style = Stroke(width = 6.5f, cap = StrokeCap.Round, join = StrokeJoin.Round),
            )
          }

          startOffset?.let { start ->
            drawCircle(color = SignalAmber.copy(alpha = 0.32f), radius = 14f, center = start)
            drawCircle(color = SignalAmber, radius = 7f, center = start)
          }
          endOffset?.let { current ->
            drawCircle(color = NeonGreen.copy(alpha = 0.30f), radius = 20f, center = current)
            drawCircle(color = NeonGreen, radius = 9f, center = current)
            drawCircle(color = ObsidianVoid, radius = 3.5f, center = current)
          }
        }
      }

      if (points.isEmpty()) {
        Surface(
          modifier = Modifier.align(Alignment.Center).padding(20.dp),
          shape = RoundedCornerShape(16.dp),
          color = ObsidianCard.copy(alpha = 0.88f),
          border = BorderStroke(1.dp, CyberCyan.copy(alpha = 0.45f)),
        ) {
          Column(
            modifier = Modifier.padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
          ) {
            Icon(
              imageVector = Icons.Filled.Route,
              contentDescription = null,
              tint = CyberCyan,
              modifier = Modifier.size(28.dp),
            )
            Text(
              text =
                if (trackingEnabled) "Waiting for GPS lock..." else "No route recorded today",
              style = MaterialTheme.typography.titleSmall,
              color = TextPrimary,
            )
            Text(
              text =
                if (!locationGranted) {
                  "Allow Location access to trace your daily travel line and km."
                } else if (trackingEnabled) {
                  "Start moving with GPS ON to draw your live line on the map."
                } else {
                  "Turn ON All-Day GPS Tracking to measure km and draw the map line."
                },
              style = MaterialTheme.typography.bodyMedium,
              color = TextSecondary,
            )
            if (!trackingEnabled || !locationGranted) {
              Button(
                onClick = onEnableTracking,
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(containerColor = NeonGreen, contentColor = ObsidianVoid),
                modifier = Modifier.height(48.dp).testTag("btn_map_start_tracking"),
              ) {
                Text(
                  text = if (!locationGranted) "ALLOW GPS & START" else "START TRACKING",
                  style = MaterialTheme.typography.labelMedium,
                )
              }
            }
          }
        }
      }

      Column(
        modifier = Modifier.align(Alignment.BottomEnd).padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
      ) {
        MapControlButton(
          icon = Icons.Filled.Add,
          contentDescription = "Zoom in",
          tag = "map_zoom_in",
          onClick = { onZoomChange(1) },
        )
        MapControlButton(
          icon = Icons.Filled.Remove,
          contentDescription = "Zoom out",
          tag = "map_zoom_out",
          onClick = { onZoomChange(-1) },
        )
        MapControlButton(
          icon = Icons.Filled.CenterFocusStrong,
          contentDescription = "Fit route",
          tag = "map_fit_route",
          onClick = onFitRoute,
        )
      }

      Surface(
        modifier = Modifier.align(Alignment.TopStart).padding(10.dp),
        shape = RoundedCornerShape(8.dp),
        color = ObsidianVoid.copy(alpha = 0.72f),
        border = BorderStroke(1.dp, TerminalDivider),
      ) {
        Text(
          text = "Zoom ${zoom}x",
          style = MaterialTheme.typography.labelSmall,
          color = TextMuted,
          modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
        )
      }
    }
  }
}

@Composable
private fun MapControlButton(
  icon: androidx.compose.ui.graphics.vector.ImageVector,
  contentDescription: String,
  tag: String,
  onClick: () -> Unit,
) {
  Surface(
    shape = RoundedCornerShape(10.dp),
    color = ObsidianCardElevated.copy(alpha = 0.85f),
    border = BorderStroke(1.dp, CyberCyan.copy(alpha = 0.4f)),
    modifier = Modifier.size(44.dp).clip(RoundedCornerShape(10.dp)).clickable(onClick = onClick).testTag(tag),
  ) {
    IconButton(onClick = onClick, modifier = Modifier.fillMaxSize()) {
      Icon(
        imageVector = icon,
        contentDescription = contentDescription,
        tint = CyberCyan,
        modifier = Modifier.size(20.dp),
      )
    }
  }
}

private val darkMapTileFilter =
  ColorFilter.colorMatrix(
    ColorMatrix(
      floatArrayOf(
        -0.88f, 0f, 0f, 0f, 228f,
        0f, -0.82f, 0f, 0f, 222f,
        0f, 0f, -0.86f, 0f, 226f,
        0f, 0f, 0f, 1f, 0f,
      ),
    ),
  )

private class OsmTileCache(context: Context) {
  private val memoryCache = LruCache<String, ImageBitmap>(72)
  private val diskDir = File(context.cacheDir, "osm_v2_dark_tiles").apply { mkdirs() }

  fun getCached(z: Int, x: Int, y: Int): ImageBitmap? {
    return memoryCache.get("$z/$x/$y")
  }

  suspend fun loadTile(z: Int, x: Int, y: Int): ImageBitmap? = withContext(Dispatchers.IO) {
    val key = "$z/$x/$y"
    memoryCache.get(key)?.let { return@withContext it }

    val diskFile = File(diskDir, "${z}_${x}_${y}.png")
    if (diskFile.exists() && diskFile.length() > 0L) {
      BitmapFactory.decodeFile(diskFile.absolutePath)?.asImageBitmap()?.let { img ->
        memoryCache.put(key, img)
        return@withContext img
      }
    }

    return@withContext try {
      val url = URL("https://tile.openstreetmap.org/$z/$x/$y.png")
      val conn = (url.openConnection() as HttpURLConnection).apply {
        connectTimeout = 5000
        readTimeout = 5000
        setRequestProperty("User-Agent", "RKAutoAccept/2.0 (https://github.com/rk-auto-accept)")
      }
      if (conn.responseCode == 200) {
        val bytes = conn.inputStream.use { it.readBytes() }
        diskFile.writeBytes(bytes)
        val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
        if (bitmap != null) {
          memoryCache.put(key, bitmap)
        }
        bitmap
      } else {
        null
      }
    } catch (_: Throwable) {
      null
    }
  }
}

private fun lonToWorldX(lon: Double, worldPx: Double): Double {
  return ((lon + 180.0) / 360.0) * worldPx
}

private fun latToWorldY(lat: Double, worldPx: Double): Double {
  val clampedLat = lat.coerceIn(-85.0511, 85.0511)
  val rad = Math.toRadians(clampedLat)
  return ((1.0 - ln(tan(rad) + 1.0 / cos(rad)) / PI) / 2.0) * worldPx
}

private fun worldXToLon(worldX: Double, worldPx: Double): Double {
  return (worldX / worldPx) * 360.0 - 180.0
}

private fun worldYToLat(worldY: Double, worldPx: Double): Double {
  val n = PI - (2.0 * PI * worldY) / worldPx
  return Math.toDegrees(atan(sinh(n)))
}
