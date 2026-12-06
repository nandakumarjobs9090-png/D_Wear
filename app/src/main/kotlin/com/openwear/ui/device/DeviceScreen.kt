package com.openwear.ui.device

import android.bluetooth.le.ScanResult
import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.google.accompanist.permissions.ExperimentalPermissionsApi
import com.google.accompanist.permissions.rememberMultiplePermissionsState
import com.openwear.ble.BleConnectionState
import com.openwear.ui.components.*
import com.openwear.ui.theme.*
import com.openwear.viewmodel.DeviceViewModel

@OptIn(ExperimentalPermissionsApi::class)
@Composable
fun DeviceScreen(
    viewModel: DeviceViewModel = hiltViewModel(),
    onNavigateToDebug: () -> Unit,
    onNavigateToWatchFaces: () -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsState()

    val context = androidx.compose.ui.platform.LocalContext.current
    val bluetoothManager = context.getSystemService(android.content.Context.BLUETOOTH_SERVICE) as? android.bluetooth.BluetoothManager
    val bluetoothAdapter = bluetoothManager?.adapter

    val enableBluetoothLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) {
            viewModel.startScan()
        }
    }

    val blePermissions = rememberMultiplePermissionsState(
        permissions = if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.S) {
            listOf(
                android.Manifest.permission.BLUETOOTH_SCAN,
                android.Manifest.permission.BLUETOOTH_CONNECT,
                android.Manifest.permission.ACCESS_FINE_LOCATION
            )
        } else {
            listOf(android.Manifest.permission.ACCESS_FINE_LOCATION)
        }
    )

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .background(MaterialTheme.colorScheme.background),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        contentPadding = PaddingValues(bottom = 100.dp, top = 8.dp)
    ) {
        item {
            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                Text(
                    "Device",
                    style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold),
                    color = MaterialTheme.colorScheme.onBackground
                )
            }
        }

        // Merged Watch Connection & Scan Card
        item {
            WatchConnectionCard(
                state = uiState.connectionState,
                deviceName = uiState.connectedDeviceName,
                battery = uiState.batteryLevel,
                isScanning = uiState.isScanning,
                hasPermission = blePermissions.allPermissionsGranted,
                lastDeviceMac = uiState.lastDeviceMac,
                autoReconnect = uiState.autoReconnect,
                onAutoReconnectChange = viewModel::setAutoReconnect,
                onReconnectLast = viewModel::reconnectLastDevice,
                onScanStart = {
                    if (blePermissions.allPermissionsGranted) {
                        if (bluetoothAdapter?.isEnabled == true) {
                            viewModel.startScan()
                        } else {
                            enableBluetoothLauncher.launch(
                                android.content.Intent(android.bluetooth.BluetoothAdapter.ACTION_REQUEST_ENABLE)
                            )
                        }
                    } else {
                        blePermissions.launchMultiplePermissionRequest()
                    }
                },
                onScanStop = { viewModel.stopScan() },
                onDisconnect = { viewModel.disconnect() }
            )
        }

        // Found devices
        if (uiState.scannedDevices.isNotEmpty()) {
            item {
                Column(modifier = Modifier.padding(horizontal = 20.dp)) {
                    Text(
                        "Found Devices (${uiState.scannedDevices.size})",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            items(uiState.scannedDevices) { result ->
                DeviceListItem(
                    result = result,
                    isConnected = result.device.address == uiState.connectedDeviceAddress,
                    onClick = { viewModel.connect(result.device) }
                )
            }
        }

        // Quick Actions (when connected)
        if (uiState.connectionState is BleConnectionState.Connected) {
            item {
                WatchQuickActionsCard(
                    onFindWatch = { viewModel.findWatch() },
                    onSyncNow = { viewModel.syncNow() },
                    onTestAlert = { viewModel.sendTestNotification() }
                )
            }
            item {
                WatchQuickTogglesCard(
                    dndEnabled = uiState.dndEnabled,
                    alarmEnabled = uiState.alarmEnabled,
                    alarmTime = "%02d:%02d".format(uiState.alarmHour, uiState.alarmMinute),
                    sedentaryEnabled = uiState.sedentaryEnabled,
                    drinkWaterEnabled = uiState.drinkWaterEnabled,
                    onToggleDnd = viewModel::toggleDnd,
                    onToggleAlarm = viewModel::toggleAlarm,
                    onToggleSedentary = viewModel::toggleSedentary,
                    onToggleDrinkWater = viewModel::toggleDrinkWater
                )
            }
        }

        // Watch Faces Studio
        item {
            WatchFacesCard(onOpenWatchFaces = onNavigateToWatchFaces)
        }

        // Per-App Notification Filter
        item {
            NotificationFilterCard(
                filterEnabled = uiState.notifyFilterEnabled,
                selectedCount = uiState.allowedNotifyPackages.size,
                installedApps = uiState.installedNotifyApps,
                selectedPackages = uiState.allowedNotifyPackages,
                onFilterToggle = viewModel::setNotifyFilterEnabled,
                onTogglePackage = viewModel::toggleAllowedNotifyPackage
            )
        }

        // Redmi Watch 3 Active / Xiaomi Auth Key
        item {
            XiaomiAuthKeyCard(
                authKey = uiState.xiaomiAuthKey,
                authStatus = uiState.xiaomiAuthStatus,
                isConnected = uiState.connectionState is BleConnectionState.Connected,
                bondedDevices = uiState.bondedXiaomiDevices,
                onAuthKeyChange = viewModel::setXiaomiAuthKey,
                onConnectSpp = viewModel::connectXiaomiSpp,
                onAuthenticate = viewModel::authenticateXiaomi
            )
        }

        // Connection Help (hidden once watch is connected)
        if (uiState.connectionState !is BleConnectionState.Connected) {
            item { BleHelpCard() }
        }

        // Device Info & Developer Tools pushed to bottom
        if (uiState.connectionState is BleConnectionState.Connected) {
            item {
                DeviceInfoCard(
                    name = uiState.connectedDeviceName ?: "DIZO Watch R",
                    address = uiState.connectedDeviceAddress ?: "--",
                    battery = uiState.batteryLevel
                )
            }
        }
        item {
            DeveloperToolsCard(onOpenDebug = onNavigateToDebug)
        }
    }
}

@Composable
private fun WatchConnectionCard(
    state: BleConnectionState,
    deviceName: String?,
    battery: Int?,
    isScanning: Boolean,
    hasPermission: Boolean,
    lastDeviceMac: String?,
    autoReconnect: Boolean,
    onAutoReconnectChange: (Boolean) -> Unit,
    onReconnectLast: () -> Unit,
    onScanStart: () -> Unit,
    onScanStop: () -> Unit,
    onDisconnect: () -> Unit
) {
    val isConnected = state is BleConnectionState.Connected
    val infiniteTransition = rememberInfiniteTransition(label = "scan")
    val rotation by infiniteTransition.animateFloat(
        initialValue = 0f, targetValue = 360f,
        animationSpec = infiniteRepeatable(animation = tween(1500, easing = LinearEasing)),
        label = "scan_rotation"
    )

    StatCard(modifier = Modifier
        .fillMaxWidth()
        .padding(horizontal = 20.dp)) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(52.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    isConnected -> TealPrimary.copy(alpha = 0.15f)
                                    isScanning -> TealPrimary.copy(alpha = 0.12f)
                                    else -> MaterialTheme.colorScheme.surfaceVariant
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = when {
                                isConnected -> Icons.Default.Watch
                                isScanning -> Icons.AutoMirrored.Filled.BluetoothSearching
                                else -> Icons.Default.Watch
                            },
                            contentDescription = null,
                            tint = if (isConnected || isScanning) TealPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .size(28.dp)
                                .then(if (!isConnected && isScanning) Modifier.rotate(rotation) else Modifier)
                        )
                    }
                    Column {
                        Text(
                            text = when (state) {
                                is BleConnectionState.Connected -> deviceName ?: "Connected Watch"
                                is BleConnectionState.Connecting -> "Connecting..."
                                is BleConnectionState.Scanning -> "Scanning for watches..."
                                else -> "No device connected"
                            },
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        ConnectionBadge(isConnected = isConnected)
                    }
                }
                if (isConnected) {
                    Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        battery?.let {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                Icon(
                                    imageVector = when {
                                        it >= 75 -> Icons.Default.BatteryFull
                                        it >= 50 -> Icons.Default.Battery5Bar
                                        it >= 25 -> Icons.Default.Battery3Bar
                                        else -> Icons.Default.Battery1Bar
                                    },
                                    contentDescription = null,
                                    tint = when { it >= 50 -> GreenPrimary; it >= 25 -> OrangePrimary; else -> CoralPrimary },
                                    modifier = Modifier.size(18.dp)
                                )
                                Text("$it%", style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        TextButton(
                            onClick = onDisconnect,
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp)
                        ) {
                            Text("Disconnect", style = MaterialTheme.typography.labelMedium, color = CoralPrimary)
                        }
                    }
                }
            }

            if (!isConnected) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { if (isScanning) onScanStop() else onScanStart() },
                        modifier = Modifier.weight(1f),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = if (isScanning) CoralPrimary else TealPrimary
                        ),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(
                            if (isScanning) Icons.Default.Stop else Icons.Default.Search,
                            null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            when {
                                isScanning -> "Stop Scan"
                                !hasPermission -> "Grant & Scan"
                                else -> "Start Scan"
                            }
                        )
                    }
                    if (!isScanning && !lastDeviceMac.isNullOrBlank()) {
                        OutlinedButton(
                            onClick = onReconnectLast,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Default.Refresh, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Reconnect")
                        }
                    }
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Auto-Reconnect in Background",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Switch(
                    checked = autoReconnect,
                    onCheckedChange = onAutoReconnectChange
                )
            }
        }
    }
}

@Composable
private fun WatchQuickTogglesCard(
    dndEnabled: Boolean,
    alarmEnabled: Boolean,
    alarmTime: String,
    sedentaryEnabled: Boolean,
    drinkWaterEnabled: Boolean,
    onToggleDnd: (Boolean) -> Unit,
    onToggleAlarm: (Boolean) -> Unit,
    onToggleSedentary: (Boolean) -> Unit,
    onToggleDrinkWater: (Boolean) -> Unit
) {
    StatCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        SectionHeader(title = "Watch Reminders & DND")
        Spacer(Modifier.height(8.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Do Not Disturb (DND)", style = MaterialTheme.typography.bodyMedium)
            Switch(checked = dndEnabled, onCheckedChange = onToggleDnd)
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Wake Alarm ($alarmTime)", style = MaterialTheme.typography.bodyMedium)
            Switch(checked = alarmEnabled, onCheckedChange = onToggleAlarm)
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Drink Water Reminder", style = MaterialTheme.typography.bodyMedium)
            Switch(checked = drinkWaterEnabled, onCheckedChange = onToggleDrinkWater)
        }
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text("Sedentary Alert", style = MaterialTheme.typography.bodyMedium)
            Switch(checked = sedentaryEnabled, onCheckedChange = onToggleSedentary)
        }
    }
}

@Composable
private fun NotificationFilterCard(
    filterEnabled: Boolean,
    selectedCount: Int,
    installedApps: List<com.openwear.viewmodel.NotifyAppInfo>,
    selectedPackages: Set<String>,
    onFilterToggle: (Boolean) -> Unit,
    onTogglePackage: (String) -> Unit
) {
    var showAppPicker by remember { mutableStateOf(false) }
    var search by remember { mutableStateOf("") }

    StatCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("App Notification Filter", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    if (filterEnabled) "$selectedCount app(s) allowed" else "Forwarding all apps",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Switch(checked = filterEnabled, onCheckedChange = onFilterToggle)
        }
        if (filterEnabled) {
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { showAppPicker = true },
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text("Choose Apps ($selectedCount selected)")
            }
        }
    }

    if (showAppPicker) {
        val filtered = installedApps.filter {
            search.isBlank() || it.label.contains(search, ignoreCase = true)
        }
        AlertDialog(
            onDismissRequest = { showAppPicker = false },
            title = { Text("Select Notification Apps") },
            text = {
                Column(modifier = Modifier.heightIn(max = 360.dp)) {
                    OutlinedTextField(
                        value = search,
                        onValueChange = { search = it },
                        placeholder = { Text("Search apps...") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(Modifier.height(8.dp))
                    LazyColumn(modifier = Modifier.weight(1f, fill = false)) {
                        items(filtered.size) { idx ->
                            val app = filtered[idx]
                            val checked = selectedPackages.contains(app.packageName)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable { onTogglePackage(app.packageName) }
                                    .padding(vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Checkbox(checked = checked, onCheckedChange = { onTogglePackage(app.packageName) })
                                Text(app.label, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showAppPicker = false }) { Text("Done") }
            }
        )
    }
}

@Composable
private fun XiaomiAuthKeyCard(
    authKey: String,
    authStatus: String?,
    isConnected: Boolean,
    bondedDevices: List<android.bluetooth.BluetoothDevice>,
    onAuthKeyChange: (String) -> Unit,
    onConnectSpp: (android.bluetooth.BluetoothDevice) -> Unit,
    onAuthenticate: () -> Unit
) {
    var expanded by remember { mutableStateOf(authStatus != null || bondedDevices.isNotEmpty()) }
    StatCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = !expanded },
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text("Redmi Watch 3 Active (SPP / Xiaomi)", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    authStatus ?: if (authKey.length == 32) "32-char Auth Key saved" else "Optional: Paste 32-char Mi Fitness Token",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (authKey.length == 32) TealPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(if (expanded) "Hide" else "Setup", color = TealPrimary, style = MaterialTheme.typography.labelMedium)
        }
        if (expanded) {
            Spacer(Modifier.height(10.dp))
            OutlinedTextField(
                value = authKey,
                onValueChange = onAuthKeyChange,
                label = { Text("32-Char Hex Auth Key (${authKey.length}/32)") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (bondedDevices.isNotEmpty() && !isConnected) {
                Spacer(Modifier.height(8.dp))
                bondedDevices.forEach { dev ->
                    Button(
                        onClick = { onConnectSpp(dev) },
                        enabled = authKey.length == 32,
                        modifier = Modifier.fillMaxWidth(),
                        colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
                        shape = RoundedCornerShape(10.dp)
                    ) {
                        Text("Connect ${dev.name ?: "Redmi Watch"} (SPP)")
                    }
                }
            } else if (isConnected) {
                Spacer(Modifier.height(8.dp))
                Button(
                    onClick = onAuthenticate,
                    enabled = authKey.length == 32,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(containerColor = TealPrimary),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("Authenticate & Sync Watch")
                }
            }
        }
    }
}

@Composable
private fun DeviceListItem(
    result: ScanResult,
    isConnected: Boolean,
    onClick: () -> Unit
) {
    val name = result.device.name ?: "Unknown Device"
    val address = result.device.address
    val rssi = result.rssi
    val signalStrength = when {
        rssi >= -60 -> "Excellent"
        rssi >= -70 -> "Good"
        rssi >= -80 -> "Fair"
        else -> "Weak"
    }
    val signalColor = when {
        rssi >= -60 -> GreenPrimary
        rssi >= -70 -> TealPrimary
        rssi >= -80 -> OrangePrimary
        else -> CoralPrimary
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .clickable(enabled = !isConnected, onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isConnected) TealPrimary.copy(alpha = 0.08f) else MaterialTheme.colorScheme.surface
        ),
        elevation = CardDefaults.cardElevation(if (isConnected) 0.dp else 2.dp)
    ) {
        Row(
            modifier = Modifier.padding(16.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    modifier = Modifier.size(44.dp).clip(CircleShape)
                        .background(if (isConnected) TealPrimary else MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(Icons.Default.Watch, null,
                        tint = if (isConnected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp))
                }
                Column {
                    Text(name, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                    Text(address, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(signalStrength, style = MaterialTheme.typography.labelSmall, color = signalColor)
                Text("$rssi dBm", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (isConnected) {
                    Text("Connected", style = MaterialTheme.typography.labelSmall, color = TealPrimary, fontWeight = FontWeight.Bold)
                }
            }
        }
    }
}

@Composable
private fun DeviceInfoCard(name: String, address: String, battery: Int?) {
    StatCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        SectionHeader(title = "Device Info")
        Spacer(Modifier.height(12.dp))
        DeviceInfoRow("Device Name", name)
        DeviceInfoRow("MAC Address", address)
        DeviceInfoRow("Driver", "DIZO Watch R")
        battery?.let { DeviceInfoRow("Battery", "$it%") }
        DeviceInfoRow("Status", "Open Source Driver")
    }
}

@Composable
private fun DeviceInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
    }
}

@Composable
private fun BleHelpCard() {
    StatCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(Icons.Default.Info, null, tint = BluePrimary, modifier = Modifier.size(20.dp))
            Text("Connection Help", style = MaterialTheme.typography.titleSmall)
        }
        Spacer(Modifier.height(10.dp))
        listOf(
            "Make sure Bluetooth is enabled on your phone",
            "Keep the watch close (within 1 metre) during pairing",
            "If the watch doesn't appear, restart Bluetooth on your phone",
            "Wake the watch display before scanning"
        ).forEach { hint ->
            Row(modifier = Modifier.padding(vertical = 3.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("•", color = BluePrimary, style = MaterialTheme.typography.bodySmall)
                Text(hint, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun WatchQuickActionsCard(
    onFindWatch: () -> Unit,
    onSyncNow: () -> Unit,
    onTestAlert: () -> Unit
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val notifEnabled = remember {
        androidx.core.app.NotificationManagerCompat
            .getEnabledListenerPackages(context)
            .contains(context.packageName)
    }

    StatCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Text(
            "Watch Quick Actions",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(bottom = 12.dp)
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onFindWatch,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = TealPrimary),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
            ) {
                Text("Find Watch", style = MaterialTheme.typography.labelMedium, maxLines = 1)
            }
            Button(
                onClick = onSyncNow,
                modifier = Modifier.weight(1f),
                colors = ButtonDefaults.buttonColors(containerColor = BluePrimary),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
            ) {
                Text("Sync Now", style = MaterialTheme.typography.labelMedium, maxLines = 1)
            }
            OutlinedButton(
                onClick = onTestAlert,
                modifier = Modifier.weight(1f),
                shape = RoundedCornerShape(10.dp),
                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)
            ) {
                Text("Test Alert", style = MaterialTheme.typography.labelMedium, maxLines = 1)
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                if (notifEnabled) "Notification forwarding: Active" else "Notification access: Disabled",
                style = MaterialTheme.typography.bodySmall,
                color = if (notifEnabled) TealPrimary else OrangePrimary
            )
            TextButton(
                onClick = {
                    context.startActivity(
                        android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
                    )
                }
            ) {
                Text(if (notifEnabled) "Manage" else "Enable")
            }
        }
    }
}

@Composable
private fun WatchFacesCard(onOpenWatchFaces: () -> Unit) {
    StatCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Watch,
                    contentDescription = null,
                    tint = PurplePrimary,
                    modifier = Modifier.size(20.dp)
                )
                Column {
                    Text(
                        text = "Watch Face Studio",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Photo, GIF & animated 360×360 dials",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Button(
                onClick = onOpenWatchFaces,
                colors = ButtonDefaults.buttonColors(containerColor = PurplePrimary),
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text("Open", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}

@Composable
private fun DeveloperToolsCard(onOpenDebug: () -> Unit) {
    StatCard(modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.Settings,
                    contentDescription = null,
                    tint = OrangePrimary,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = "Developer Debug Tools",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }
            Button(
                onClick = onOpenDebug,
                colors = ButtonDefaults.buttonColors(containerColor = OrangePrimary),
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
            ) {
                Text("Open Logs", style = MaterialTheme.typography.labelSmall)
            }
        }
    }
}
