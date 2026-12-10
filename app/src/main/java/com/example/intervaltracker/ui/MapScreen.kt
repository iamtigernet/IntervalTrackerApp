package com.example.intervaltracker.ui

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.intervaltracker.data.LocationPointEntity
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val CartoVoyagerTileSource = object : OnlineTileSourceBase(
    "CartoVoyager",
    0,
    19,
    256,
    ".png",
    arrayOf(
        "https://a.basemaps.cartocdn.com/rastertiles/voyager/",
        "https://b.basemaps.cartocdn.com/rastertiles/voyager/",
        "https://c.basemaps.cartocdn.com/rastertiles/voyager/"
    )
) {
    override fun getTileURLString(pMapTileIndex: Long): String {
        return baseUrl +
            MapTileIndex.getZoom(pMapTileIndex) + "/" +
            MapTileIndex.getX(pMapTileIndex) + "/" +
            MapTileIndex.getY(pMapTileIndex) + mImageFilenameEnding
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MapScreen(
    viewModel: MainViewModel,
    hasLocationPermission: Boolean,
    onRequestPermission: () -> Unit
) {
    val todayPoints by viewModel.todayPoints.collectAsStateWithLifecycle()
    val intervalMinutes by viewModel.intervalMinutes.collectAsStateWithLifecycle()
    val isTracking by viewModel.isTracking.collectAsStateWithLifecycle()
    val currentCenter by viewModel.currentCenter.collectAsStateWithLifecycle()

    var showSettingsSheet by remember { mutableStateOf(false) }
    var showPointsSheet by remember { mutableStateOf(false) }
    var mapViewRef by remember { mutableStateOf<MapView?>(null) }

    LaunchedEffect(hasLocationPermission) {
        if (hasLocationPermission) {
            viewModel.refreshCurrentLocation()
        }
    }

    Scaffold { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            // 全屏地图主界面
            TodayTrajectoryMap(
                points = todayPoints,
                fallbackCenter = currentCenter,
                onMapReady = { mapViewRef = it }
            )

            // 顶部精简状态栏（不遮挡主体地图）
            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .align(Alignment.TopCenter),
                shape = RoundedCornerShape(20.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f),
                shadowElevation = 4.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isTracking) Color(0xFF16A34A)
                                    else MaterialTheme.colorScheme.outline
                                )
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Column {
                            Text(
                                text = "今日轨迹 · ${todayPoints.size} 个点",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                text = if (isTracking) "定时运行中 · 每 ${intervalMinutes} 分钟"
                                else "未开启定时 · 间隔 ${intervalMinutes} 分钟",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.secondary
                            )
                        }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { showPointsSheet = true }) {
                            Icon(Icons.Default.List, contentDescription = "今日时间点")
                        }
                        IconButton(onClick = { showSettingsSheet = true }) {
                            Icon(Icons.Default.Settings, contentDescription = "定时设置")
                        }
                    }
                }
            }

            // 右下角整齐排布的悬浮工具栏（绝不重叠遮挡）
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(end = 16.dp, bottom = 24.dp),
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                SmallFloatingActionButton(
                    onClick = {
                        val target = todayPoints.lastOrNull()?.let {
                            GeoPoint(it.latitude, it.longitude)
                        } ?: currentCenter?.let { GeoPoint(it.first, it.second) }
                        if (target != null) {
                            mapViewRef?.controller?.animateTo(target)
                            mapViewRef?.controller?.setZoom(16.0)
                        } else if (hasLocationPermission) {
                            viewModel.refreshCurrentLocation()
                        }
                    },
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.primary
                ) {
                    Icon(Icons.Default.MyLocation, contentDescription = "定位")
                }

                if (hasLocationPermission) {
                    SmallFloatingActionButton(
                        onClick = { viewModel.recordNow() },
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.primary
                    ) {
                        Icon(Icons.Default.AddLocationAlt, contentDescription = "立即记录")
                    }

                    ExtendedFloatingActionButton(
                        onClick = {
                            if (isTracking) viewModel.stopTracking()
                            else viewModel.startTracking()
                        },
                        icon = {
                            Icon(
                                imageVector = if (isTracking) Icons.Default.Stop else Icons.Default.PlayArrow,
                                contentDescription = null
                            )
                        },
                        text = {
                            Text(
                                text = if (isTracking) "停止定时" else "开始定时",
                                maxLines = 1
                            )
                        },
                        containerColor = if (isTracking) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        },
                        contentColor = Color.White
                    )
                } else {
                    ExtendedFloatingActionButton(
                        onClick = onRequestPermission,
                        icon = { Icon(Icons.Default.MyLocation, contentDescription = null) },
                        text = { Text("授予位置权限", maxLines = 1) }
                    )
                }
            }
        }
    }

    // 设置弹窗：按需打开，设置完成立即收起，不遮挡主界面
    if (showSettingsSheet) {
        SettingsBottomSheet(
            currentMinutes = intervalMinutes,
            hasPoints = todayPoints.isNotEmpty(),
            onSelectAndClose = { newMinutes ->
                viewModel.updateInterval(newMinutes)
                showSettingsSheet = false
            },
            onClearToday = {
                viewModel.clearTodayPoints()
                showSettingsSheet = false
            },
            onDismiss = { showSettingsSheet = false }
        )
    }

    if (showPointsSheet) {
        ModalBottomSheet(onDismissRequest = { showPointsSheet = false }) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            ) {
                Text(
                    text = "今日记录时间点 (${todayPoints.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
                Spacer(modifier = Modifier.height(8.dp))
                if (todayPoints.isEmpty()) {
                    Text(
                        text = "今天还没有记录到位置点，点击右下角“开始定时”或打卡图标即可添加。",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.padding(vertical = 24.dp)
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(320.dp)
                    ) {
                        itemsIndexed(todayPoints) { index, point ->
                            val timeStr = formatTime(point.timestamp)
                            val tag = if (point.isManual) "手动记录" else "定时提醒"
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp),
                                onClick = {
                                    mapViewRef?.controller?.animateTo(
                                        GeoPoint(point.latitude, point.longitude)
                                    )
                                    mapViewRef?.controller?.setZoom(17.0)
                                    showPointsSheet = false
                                }
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        text = "#${index + 1} · $timeStr ($tag)",
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        text = String.format(
                                            Locale.US,
                                            "纬度 %.5f, 经度 %.5f · 精度 %.0fm",
                                            point.latitude,
                                            point.longitude,
                                            point.accuracy
                                        ),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.secondary
                                    )
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun SettingsBottomSheet(
    currentMinutes: Int,
    hasPoints: Boolean,
    onSelectAndClose: (Int) -> Unit,
    onClearToday: () -> Unit,
    onDismiss: () -> Unit
) {
    var customText by remember { mutableStateOf(currentMinutes.toString()) }
    val presets = listOf(5, 15, 30, 60)

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Text(
                text = "提醒间隔设置",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(12.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                presets.forEach { min ->
                    FilterChip(
                        selected = currentMinutes == min,
                        onClick = { onSelectAndClose(min) },
                        label = { Text("${min} 分钟") }
                    )
                }
            }

            Spacer(modifier = Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = customText,
                    onValueChange = { input -> customText = input.filter { it.isDigit() } },
                    label = { Text("自定义分钟 (1-1440)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.weight(1f)
                )
                Button(
                    onClick = {
                        val value = customText.toIntOrNull()?.coerceIn(1, 1440) ?: currentMinutes
                        onSelectAndClose(value)
                    }
                ) {
                    Text("确定")
                }
            }

            if (hasPoints) {
                Spacer(modifier = Modifier.height(16.dp))
                OutlinedButton(
                    onClick = onClearToday,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("清空今日轨迹记录")
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun TodayTrajectoryMap(
    points: List<LocationPointEntity>,
    fallbackCenter: Pair<Double, Double>?,
    onMapReady: (MapView) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    val mapView = remember {
        MapView(context).apply {
            setTileSource(CartoVoyagerTileSource)
            setMultiTouchControls(true)
            controller.setZoom(14.0)
            controller.setCenter(GeoPoint(39.9042, 116.4074))
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onMapReady(mapView)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onDetach()
        }
    }

    AndroidView(
        factory = { mapView },
        modifier = Modifier.fillMaxSize(),
        update = { map ->
            map.overlays.clear()

            if (points.isNotEmpty()) {
                val geoPoints = points.map { GeoPoint(it.latitude, it.longitude) }

                if (geoPoints.size >= 2) {
                    val polyline = Polyline().apply {
                        setPoints(geoPoints)
                        outlinePaint.color = AndroidColor.parseColor("#00677F")
                        outlinePaint.strokeWidth = 10f
                    }
                    map.overlays.add(polyline)
                }

                points.forEachIndexed { index, point ->
                    val marker = Marker(map).apply {
                        position = GeoPoint(point.latitude, point.longitude)
                        setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
                        title = "#${index + 1} · ${formatTime(point.timestamp)}"
                        snippet = String.format(
                            Locale.US,
                            "%.5f, %.5f (精度 %.0fm)",
                            point.latitude,
                            point.longitude,
                            point.accuracy
                        )
                    }
                    map.overlays.add(marker)
                }

                val latest = geoPoints.last()
                map.controller.setCenter(latest)
                if (map.zoomLevelDouble < 14.0) {
                    map.controller.setZoom(15.0)
                }
            } else if (fallbackCenter != null) {
                map.controller.setCenter(GeoPoint(fallbackCenter.first, fallbackCenter.second))
            }
            map.invalidate()
        }
    )
}

private fun formatTime(timestamp: Long): String {
    return SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(timestamp))
}
