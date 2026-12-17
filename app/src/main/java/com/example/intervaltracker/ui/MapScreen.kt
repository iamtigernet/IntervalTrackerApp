package com.example.intervaltracker.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import android.graphics.Color as AndroidColor
import android.net.Uri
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AddLocationAlt
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.MyLocation
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.TextButton
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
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
import com.example.intervaltracker.data.MapSource
import com.example.intervaltracker.util.CoordTransform
import com.example.intervaltracker.util.KeepAliveHelper
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.util.GeoPoint
import org.osmdroid.util.MapTileIndex
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import org.osmdroid.views.overlay.Polyline
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val AmapStreetTileSource = object : OnlineTileSourceBase(
    "AmapStreet",
    3,
    18,
    256,
    ".png",
    arrayOf(
        "https://webrd01.is.autonavi.com/appmaptile?lang=zh_cn&size=1&scale=1&style=8",
        "https://webrd02.is.autonavi.com/appmaptile?lang=zh_cn&size=1&scale=1&style=8",
        "https://webrd03.is.autonavi.com/appmaptile?lang=zh_cn&size=1&scale=1&style=8",
        "https://webrd04.is.autonavi.com/appmaptile?lang=zh_cn&size=1&scale=1&style=8"
    )
) {
    override fun getTileURLString(pMapTileIndex: Long): String {
        return "$baseUrl&x=${MapTileIndex.getX(pMapTileIndex)}&y=${MapTileIndex.getY(pMapTileIndex)}&z=${MapTileIndex.getZoom(pMapTileIndex)}"
    }
}

private val AmapSatTileSource = object : OnlineTileSourceBase(
    "AmapSat",
    3,
    18,
    256,
    ".png",
    arrayOf(
        "https://webst01.is.autonavi.com/appmaptile?style=6",
        "https://webst02.is.autonavi.com/appmaptile?style=6",
        "https://webst03.is.autonavi.com/appmaptile?style=6",
        "https://webst04.is.autonavi.com/appmaptile?style=6"
    )
) {
    override fun getTileURLString(pMapTileIndex: Long): String {
        return "$baseUrl&x=${MapTileIndex.getX(pMapTileIndex)}&y=${MapTileIndex.getY(pMapTileIndex)}&z=${MapTileIndex.getZoom(pMapTileIndex)}"
    }
}

private val EsriWorldStreetTileSource = object : OnlineTileSourceBase(
    "EsriWorldStreet",
    0,
    18,
    256,
    "",
    arrayOf("https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/")
) {
    override fun getTileURLString(pMapTileIndex: Long): String {
        return baseUrl +
            MapTileIndex.getZoom(pMapTileIndex) + "/" +
            MapTileIndex.getY(pMapTileIndex) + "/" +
            MapTileIndex.getX(pMapTileIndex)
    }
}

private fun MapSource.toTileSource(): OnlineTileSourceBase = when (this) {
    MapSource.AMAP -> AmapStreetTileSource
    MapSource.AMAP_SAT -> AmapSatTileSource
    MapSource.ESRI -> EsriWorldStreetTileSource
}

private fun toDisplayGeoPoint(lat: Double, lon: Double, mapSource: MapSource): GeoPoint {
    return if (mapSource.usesGcj02) {
        val (gLat, gLon) = CoordTransform.wgs84ToGcj02(lat, lon)
        GeoPoint(gLat, gLon)
    } else {
        GeoPoint(lat, lon)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MapScreen(
    viewModel: MainViewModel,
    hasLocationPermission: Boolean,
    onRequestPermission: () -> Unit
) {
    val context = LocalContext.current
    val todayPoints by viewModel.todayPoints.collectAsStateWithLifecycle()
    val intervalMinutes by viewModel.intervalMinutes.collectAsStateWithLifecycle()
    val isTracking by viewModel.isTracking.collectAsStateWithLifecycle()
    val nextTriggerMillis by viewModel.nextTriggerMillis.collectAsStateWithLifecycle()
    val mapSource by viewModel.mapSource.collectAsStateWithLifecycle()
    val currentCenter by viewModel.currentCenter.collectAsStateWithLifecycle()
    val isLocating by viewModel.isLocating.collectAsStateWithLifecycle()
    val statusMessage by viewModel.statusMessage.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }

    var showSettingsSheet by remember { mutableStateOf(false) }
    var showPointsSheet by remember { mutableStateOf(false) }
    var mapViewRef by remember { mutableStateOf<MapView?>(null) }

    LaunchedEffect(statusMessage) {
        statusMessage?.let { msg ->
            snackbarHostState.showSnackbar(msg)
            viewModel.clearStatusMessage()
        }
    }

    LaunchedEffect(hasLocationPermission) {
        if (hasLocationPermission) {
            viewModel.refreshCurrentLocation()
        }
    }

    Scaffold(snackbarHost = { SnackbarHost(snackbarHostState) }) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            TodayTrajectoryMap(
                points = todayPoints,
                mapSource = mapSource,
                fallbackCenter = currentCenter,
                onMapReady = { mapViewRef = it }
            )

            val keepAliveStatus = KeepAliveHelper.inspect(context)
            val missingKeepAlive = !keepAliveStatus.allCoreReady || keepAliveStatus.alarmVolume == 0

            // 顶部精简状态栏 + 权限缺失提醒条
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .align(Alignment.TopCenter),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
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
                                text = if (isTracking) {
                                    val nextStr = nextTriggerMillis?.let { formatTime(it) } ?: "--:--"
                                    "守护中 · 下次 $nextStr (每${intervalMinutes}分)"
                                } else {
                                    "未运行 · 间隔 ${intervalMinutes} 分钟"
                                },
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
                            Icon(Icons.Default.Settings, contentDescription = "设置")
                        }
                    }
                }
            }
            if (missingKeepAlive) {
                Surface(
                    onClick = { showSettingsSheet = true },
                    shape = RoundedCornerShape(14.dp),
                    color = Color(0xFFFFF3CD).copy(alpha = 0.95f),
                    shadowElevation = 2.dp
                ) {
                    Text(
                        text = if (keepAliveStatus.alarmVolume == 0) "⚠ 闹钟音量为 0 或保活权限未齐全（点击前往设置）" else "后台保活权限未齐全（点击前往设置开启防冻结）",
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = Color(0xFF664D03),
                        fontWeight = FontWeight.Medium
                    )
                }
            }
            }

            // 右下角悬浮按钮组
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
                            toDisplayGeoPoint(it.latitude, it.longitude, mapSource)
                        } ?: currentCenter?.let {
                            toDisplayGeoPoint(it.first, it.second, mapSource)
                        }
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
                        if (isLocating) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                strokeWidth = 2.dp
                            )
                        } else {
                            Icon(Icons.Default.AddLocationAlt, contentDescription = "立即记录")
                        }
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

    if (showSettingsSheet) {
        SettingsBottomSheet(
            currentMinutes = intervalMinutes,
            currentMapSource = mapSource,
            hasPoints = todayPoints.isNotEmpty(),
            onSelectInterval = { newMinutes ->
                viewModel.updateInterval(newMinutes)
                showSettingsSheet = false
            },
            onSelectMapSource = { newSource ->
                viewModel.updateMapSource(newSource)
                showSettingsSheet = false
            },
            onClearToday = {
                viewModel.clearTodayPoints()
                showSettingsSheet = false
            },
            onTestIn10s = {
                viewModel.scheduleTestIn10Seconds()
                showSettingsSheet = false
            },
            getLogs = { viewModel.getDiagnosticLogs() },
            onClearLogs = { viewModel.clearDiagnosticLogs() },
            onNotifyMessage = { viewModel.showMessage(it) },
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
                                        toDisplayGeoPoint(point.latitude, point.longitude, mapSource)
                                    )
                                    mapViewRef?.controller?.setZoom(17.0)
                                    showPointsSheet = false
                                }
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "#${index + 1} · $timeStr ($tag)",
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            text = String.format(
                                                Locale.US,
                                                "%.5f, %.5f · 精度 %.0fm",
                                                point.latitude,
                                                point.longitude,
                                                point.accuracy
                                            ),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.secondary
                                        )
                                    }
                                    IconButton(
                                        onClick = {
                                            val uri = Uri.parse(
                                                "geo:${point.latitude},${point.longitude}?q=${point.latitude},${point.longitude}(${Uri.encode(timeStr)})"
                                            )
                                            val intent = Intent(Intent.ACTION_VIEW, uri)
                                            runCatching { context.startActivity(intent) }
                                        }
                                    ) {
                                        Icon(
                                            Icons.Default.OpenInNew,
                                            contentDescription = "用本机地图打开"
                                        )
                                    }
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
    currentMapSource: MapSource,
    hasPoints: Boolean,
    onSelectInterval: (Int) -> Unit,
    onSelectMapSource: (MapSource) -> Unit,
    onClearToday: () -> Unit,
    onTestIn10s: () -> Unit,
    getLogs: () -> String,
    onClearLogs: () -> Unit,
    onNotifyMessage: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var customText by remember { mutableStateOf(currentMinutes.toString()) }
    val presets = listOf(5, 15, 30, 60)

    ModalBottomSheet(onDismissRequest = onDismiss) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 8.dp)
        ) {
            Text(
                text = "提醒间隔设置",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(10.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                presets.forEach { min ->
                    FilterChip(
                        selected = currentMinutes == min,
                        onClick = { onSelectInterval(min) },
                        label = { Text("${min} 分钟") }
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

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
                        onSelectInterval(value)
                    }
                ) {
                    Text("确定")
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            Text(
                text = "地图数据源",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MapSource.entries.forEach { source ->
                    FilterChip(
                        selected = currentMapSource == source,
                        onClick = { onSelectMapSource(source) },
                        label = { Text(source.label) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            BackgroundKeepAliveSection(
                onTestIn10s = onTestIn10s,
                getLogs = getLogs,
                onClearLogs = onClearLogs,
                onNotifyMessage = onNotifyMessage
            )

            if (hasPoints) {
                Spacer(modifier = Modifier.height(14.dp))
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

            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "归寂 v2.6 (Build 26)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.outline
            )
            Spacer(modifier = Modifier.height(20.dp))
        }
    }
}

@Composable
private fun TodayTrajectoryMap(
    points: List<LocationPointEntity>,
    mapSource: MapSource,
    fallbackCenter: Pair<Double, Double>?,
    onMapReady: (MapView) -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var appliedSource by remember { mutableStateOf<MapSource?>(null) }

    val mapView = remember {
        MapView(context).apply {
            setTileSource(mapSource.toTileSource())
            setMultiTouchControls(true)
            setBuiltInZoomControls(false)
            controller.setZoom(15.0)
            controller.setCenter(toDisplayGeoPoint(39.9042, 116.4074, mapSource))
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
            if (appliedSource != mapSource) {
                map.setTileSource(mapSource.toTileSource())
                appliedSource = mapSource
            }

            map.overlays.clear()

            if (points.isNotEmpty()) {
                val geoPoints = points.map {
                    toDisplayGeoPoint(it.latitude, it.longitude, mapSource)
                }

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
                        position = geoPoints[index]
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
                map.controller.setCenter(
                    toDisplayGeoPoint(fallbackCenter.first, fallbackCenter.second, mapSource)
                )
            }
            map.invalidate()
        }
    )
}

private fun formatTime(timestamp: Long): String {
    return SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(timestamp))
}


@Composable
private fun BackgroundKeepAliveSection(
    onTestIn10s: () -> Unit,
    getLogs: () -> String,
    onClearLogs: () -> Unit,
    onNotifyMessage: (String) -> Unit
) {
    val context = LocalContext.current
    val status = KeepAliveHelper.inspect(context)
    var showLogDialog by remember { mutableStateOf(false) }

    Column(
        modifier = Modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Text(
            text = "保活权限清单与诊断",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )

        KeepAliveCheckRow(
            ok = status.hasNotification,
            label = "通知权限",
            actionText = "去设置",
            onAction = { KeepAliveHelper.openNotificationSettings(context) }
        )
        KeepAliveCheckRow(
            ok = status.hasExactAlarm,
            label = "精确闹钟 (双路唤醒基石)",
            actionText = "去设置",
            onAction = { KeepAliveHelper.openExactAlarmSettings(context) }
        )
        KeepAliveCheckRow(
            ok = status.ignoringBattery,
            label = "忽略电池优化",
            actionText = "去设置",
            onAction = { KeepAliveHelper.openBatteryOptimization(context) }
        )
        KeepAliveCheckRow(
            ok = status.hasBackgroundLocation,
            label = "后台定位 (始终允许)",
            actionText = "去设置",
            onAction = { KeepAliveHelper.openAppDetails(context) }
        )
        KeepAliveCheckRow(
            ok = status.channelHighImportance,
            label = "提醒通知渠道 (高优先级)",
            actionText = "去设置",
            onAction = { KeepAliveHelper.openReminderChannelSettings(context) }
        )
        if (Build.VERSION.SDK_INT >= 34) {
            KeepAliveCheckRow(
                ok = status.hasFullScreenIntent,
                label = "锁屏全屏提醒权限",
                actionText = "去设置",
                onAction = { KeepAliveHelper.openFullScreenIntentSettings(context) }
            )
        }
        KeepAliveCheckRow(
            ok = status.alarmVolume > 0,
            label = if (status.alarmVolume > 0) "闹钟音量正常 (${status.alarmVolume})" else "闹钟音量为 0（可能听不到提醒）",
            actionText = "调音量",
            onAction = { KeepAliveHelper.showAlarmVolumePanel(context) }
        )

        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

        Text(
            text = "👉 厂商白名单（无法自动检测，建议开启）",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.secondary
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { KeepAliveHelper.openOemAutoStart(context) },
                modifier = Modifier.weight(1f)
            ) {
                Text("自启动/后台", maxLines = 1)
            }
            OutlinedButton(
                onClick = { KeepAliveHelper.openVivoHighPower(context) },
                modifier = Modifier.weight(1f)
            ) {
                Text("允许高耗电", maxLines = 1)
            }
        }
        Text(
            text = "vivo/国产 ROM 建议：允许后台高耗电 + 允许自启动 + 后台弹出界面 + 最近任务锁定卡片。",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.secondary
        )

        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

        Button(
            onClick = onTestIn10s,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("测试提醒（10 秒后触发，点完可锁屏）")
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = { showLogDialog = true },
                modifier = Modifier.weight(1f)
            ) {
                Text("查看诊断日志", maxLines = 1)
            }
            OutlinedButton(
                onClick = {
                    val header = "设备: ${Build.MANUFACTURER} ${Build.MODEL} | Android ${Build.VERSION.RELEASE} (SDK ${Build.VERSION.SDK_INT}) | 归寂 v2.6\n"
                    val logs = getLogs().ifBlank { "暂无日志" }
                    val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    cm.setPrimaryClip(ClipData.newPlainText("GuijiLogs", header + logs))
                    onNotifyMessage("已复制诊断日志到剪贴板")
                },
                modifier = Modifier.weight(1f)
            ) {
                Text("复制日志", maxLines = 1)
            }
        }
    }

    if (showLogDialog) {
        val logText = getLogs().ifBlank { "暂无运行日志，启动守护或点击 10 秒测试后会记录每一步状态。" }
        AlertDialog(
            onDismissRequest = { showLogDialog = false },
            title = { Text("保活诊断日志（最近 120 条）") },
            text = {
                Column(
                    modifier = Modifier
                        .height(300.dp)
                        .verticalScroll(rememberScrollState())
                ) {
                    Text(
                        text = logText,
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            },
            confirmButton = {
                TextButton(onClick = { showLogDialog = false }) {
                    Text("关闭")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    onClearLogs()
                    showLogDialog = false
                }) {
                    Text("清空")
                }
            }
        )
    }
}

@Composable
private fun KeepAliveCheckRow(
    ok: Boolean,
    label: String,
    actionText: String,
    onAction: () -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = (if (ok) "✅ " else "⚠️ ") + label,
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = onAction) {
            Text(actionText)
        }
    }
}
