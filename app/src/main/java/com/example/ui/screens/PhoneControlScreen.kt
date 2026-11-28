package com.example.ui.screens

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.FlashlightOn
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.InsertDriveFile
import androidx.compose.material.icons.rounded.Map
import androidx.compose.material.icons.rounded.PhotoCamera
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.example.model.PhoneActionRequest
import com.example.model.PhoneActionType
import com.example.ui.DeviceInventoryState
import com.example.ui.theme.CoralBlush
import com.example.ui.theme.MintCare
import com.example.ui.theme.RoseGoldPrimary
import com.example.ui.theme.SoftLavender
import com.example.ui.theme.TwilightDeep
import com.example.ui.theme.TwilightVoid
import com.example.ui.theme.VelvetOutline
import com.example.ui.theme.VelvetSurface
import com.example.ui.theme.VelvetSurfaceHigh
import com.example.ui.theme.WarmAmber
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PhoneControlScreen(
    isWakeRunning: Boolean,
    isWakeListening: Boolean,
    lastTranscript: String,
    safFolderUri: String?,
    inventory: DeviceInventoryState,
    onToggleWakeService: (Boolean) -> Unit,
    onSafFolderPicked: (String) -> Unit,
    onRunAction: (PhoneActionRequest) -> Unit,
    onOpenFile: (String, String) -> Unit,
    onRefreshInventory: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var appSearch by remember { mutableStateOf("") }
    var flashlightOn by remember { mutableStateOf(false) }

    val permissionsNeeded = remember {
        buildList {
            add(Manifest.permission.RECORD_AUDIO)
            add(Manifest.permission.CAMERA)
            add(Manifest.permission.READ_CONTACTS)
            add(Manifest.permission.WRITE_CONTACTS)
            add(Manifest.permission.READ_CALENDAR)
            add(Manifest.permission.WRITE_CALENDAR)
            add(Manifest.permission.CALL_PHONE)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
    }

    val multiPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        onRefreshInventory()
    }

    val wakePermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { result ->
        if (result[Manifest.permission.RECORD_AUDIO] == true) {
            onToggleWakeService(true)
        }
    }

    val folderPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            onSafFolderPicked(uri.toString())
        }
    }

    val filteredApps = remember(inventory.installedApps, appSearch) {
        if (appSearch.isBlank()) inventory.installedApps.take(18)
        else inventory.installedApps.filter {
            it.label.contains(appSearch, ignoreCase = true)
        }.take(24)
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(TwilightVoid, TwilightDeep, TwilightVoid)))
    ) {
        item {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    Text(
                        text = "Phone Control Hub",
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "Voice wake, Contacts, Calendar, Apps & Files",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(onClick = onRefreshInventory) {
                    Icon(
                        imageVector = Icons.Rounded.Refresh,
                        contentDescription = "Refresh device data",
                        tint = RoseGoldPrimary
                    )
                }
            }
        }

        // Background "Say Myra" Wake-Word Card
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = VelvetSurface),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .border(
                        1.dp,
                        if (isWakeRunning) MintCare.copy(alpha = 0.45f) else VelvetOutline,
                        RoundedCornerShape(22.dp)
                    )
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Surface(
                            color = (if (isWakeRunning) MintCare else RoseGoldPrimary).copy(alpha = 0.16f),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.size(46.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.GraphicEq,
                                    contentDescription = null,
                                    tint = if (isWakeRunning) MintCare else RoseGoldPrimary
                                )
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Say \"Myra\" Wake Activation",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = if (isWakeRunning) {
                                    if (isWakeListening) "Listening in background & lock screen" else "Standby cycle active"
                                } else {
                                    "Tap to keep Myra listening hands-free"
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isWakeRunning) MintCare else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Switch(
                            checked = isWakeRunning,
                            onCheckedChange = { enable ->
                                if (enable) {
                                    val hasMic = ContextCompat.checkSelfPermission(
                                        context,
                                        Manifest.permission.RECORD_AUDIO
                                    ) == PackageManager.PERMISSION_GRANTED
                                    if (hasMic) {
                                        onToggleWakeService(true)
                                    } else {
                                        val req = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                            arrayOf(Manifest.permission.RECORD_AUDIO, Manifest.permission.POST_NOTIFICATIONS)
                                        } else {
                                            arrayOf(Manifest.permission.RECORD_AUDIO)
                                        }
                                        wakePermissionLauncher.launch(req)
                                    }
                                } else {
                                    onToggleWakeService(false)
                                }
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = TwilightVoid,
                                checkedTrackColor = MintCare
                            ),
                            modifier = Modifier.testTag("wake_service_switch")
                        )
                    }

                    if (lastTranscript.isNotBlank()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = "Last heard: \"$lastTranscript\"",
                            style = MaterialTheme.typography.labelMedium,
                            color = SoftLavender
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = { multiPermissionLauncher.launch(permissionsNeeded) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("grant_phone_permissions_button")
                    ) {
                        Text("Grant Mic, Camera, Contacts, Calendar & Call Access")
                    }
                }
            }
        }

        // Quick App & Device Actions Grid
        item {
            Text(
                text = "Instant Phone & App Controls",
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground
            )
            Spacer(modifier = Modifier.height(10.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                QuickActionTile(
                    icon = Icons.Rounded.Share,
                    label = "WhatsApp",
                    accent = MintCare,
                    onClick = {
                        onRunAction(PhoneActionRequest(PhoneActionType.WHATSAPP_MESSAGE, body = "Hey!"))
                    }
                )
                QuickActionTile(
                    icon = Icons.Rounded.PhotoCamera,
                    label = "Instagram",
                    accent = CoralBlush,
                    onClick = { onRunAction(PhoneActionRequest(PhoneActionType.OPEN_INSTAGRAM)) }
                )
                QuickActionTile(
                    icon = Icons.Rounded.Search,
                    label = "Google",
                    accent = SoftLavender,
                    onClick = { onRunAction(PhoneActionRequest(PhoneActionType.WEB_SEARCH, target = "today weather")) }
                )
                QuickActionTile(
                    icon = Icons.Rounded.Map,
                    label = "Maps",
                    accent = WarmAmber,
                    onClick = { onRunAction(PhoneActionRequest(PhoneActionType.OPEN_MAPS, target = "restaurants near me")) }
                )
                QuickActionTile(
                    icon = Icons.Rounded.PlayCircle,
                    label = "YouTube",
                    accent = CoralBlush,
                    onClick = { onRunAction(PhoneActionRequest(PhoneActionType.OPEN_YOUTUBE, target = "Bengali lofi")) }
                )
                QuickActionTile(
                    icon = Icons.Rounded.CameraAlt,
                    label = "Camera",
                    accent = RoseGoldPrimary,
                    onClick = { onRunAction(PhoneActionRequest(PhoneActionType.OPEN_CAMERA)) }
                )
                QuickActionTile(
                    icon = Icons.Rounded.FlashlightOn,
                    label = if (flashlightOn) "Torch ON" else "Flashlight",
                    accent = WarmAmber,
                    onClick = {
                        flashlightOn = !flashlightOn
                        onRunAction(
                            PhoneActionRequest(
                                PhoneActionType.TOGGLE_FLASHLIGHT,
                                target = if (flashlightOn) "on" else "off"
                            )
                        )
                    }
                )
                QuickActionTile(
                    icon = Icons.Rounded.Alarm,
                    label = "Set Alarm",
                    accent = SoftLavender,
                    onClick = {
                        onRunAction(
                            PhoneActionRequest(
                                PhoneActionType.SET_ALARM,
                                title = "Myra Morning Call",
                                dateTimeHint = "07:30"
                            )
                        )
                    }
                )
            }
        }

        // Connected Files & Folders (SAF)
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = VelvetSurface),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Rounded.FolderOpen,
                                contentDescription = null,
                                tint = WarmAmber
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Files & Folders",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Button(
                            onClick = { folderPickerLauncher.launch(null) },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = RoseGoldPrimary,
                                contentColor = Color(0xFF3E1019)
                            ),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.testTag("connect_folder_button")
                        ) {
                            Text(if (safFolderUri == null) "Connect Folder" else "Change")
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))
                    if (safFolderUri == null) {
                        Text(
                            text = "Connect any folder (Downloads, Documents, etc.) so Myra can search and open your files by voice.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else if (inventory.safFiles.isEmpty()) {
                        Text(
                            text = "Folder connected, no files found at top level.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            inventory.safFiles.take(6).forEach { file ->
                                Surface(
                                    color = VelvetSurfaceHigh,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(12.dp))
                                        .clickable { onOpenFile(file.uriString, file.mimeType) }
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.padding(12.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.InsertDriveFile,
                                            contentDescription = null,
                                            tint = SoftLavender,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Text(
                                            text = file.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // Contacts & Calendar Live Snapshot
        item {
            Card(
                colors = CardDefaults.cardColors(containerColor = VelvetSurface),
                shape = RoundedCornerShape(22.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.Contacts, contentDescription = null, tint = CoralBlush)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Contacts (${inventory.contacts.size})",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    if (inventory.contacts.isEmpty()) {
                        Text(
                            text = "Grant Contacts access so Myra can call or WhatsApp friends by name.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        inventory.contacts.take(4).forEach { contact ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(contact.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                                    Text(contact.phoneNumber, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                IconButton(
                                    onClick = {
                                        onRunAction(PhoneActionRequest(PhoneActionType.CALL_CONTACT, target = contact.phoneNumber))
                                    }
                                ) {
                                    Icon(Icons.Rounded.Call, contentDescription = "Call ${contact.name}", tint = MintCare)
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(4.dp))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Rounded.CalendarMonth, contentDescription = null, tint = SoftLavender)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Upcoming Calendar (${inventory.calendarEvents.size})",
                            style = MaterialTheme.typography.titleMedium
                        )
                    }
                    if (inventory.calendarEvents.isEmpty()) {
                        Text(
                            text = "No upcoming events found or Calendar permission not granted yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        val fmt = remember { SimpleDateFormat("EEE, MMM d • h:mm a", Locale.getDefault()) }
                        inventory.calendarEvents.take(4).forEach { event ->
                            Surface(
                                color = VelvetSurfaceHigh,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(event.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                    Text(
                                        text = fmt.format(Date(event.startMillis)),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = RoseGoldPrimary
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Installed Apps Launcher
        item {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Rounded.Apps, contentDescription = null, tint = RoseGoldPrimary)
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "Installed Apps (${inventory.installedApps.size})",
                    style = MaterialTheme.typography.titleLarge
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = appSearch,
                onValueChange = { appSearch = it },
                placeholder = { Text("Search installed apps...") },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                singleLine = true,
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = RoseGoldPrimary,
                    unfocusedBorderColor = VelvetOutline
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            )
        }

        items(filteredApps, key = { it.packageName }) { app ->
            Surface(
                color = VelvetSurface,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .clickable {
                        onRunAction(PhoneActionRequest(PhoneActionType.OPEN_APP, target = app.label))
                    }
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp)
                ) {
                    Text(
                        text = app.label,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = "Open",
                        style = MaterialTheme.typography.labelLarge,
                        color = RoseGoldPrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun QuickActionTile(
    icon: ImageVector,
    label: String,
    accent: Color,
    onClick: () -> Unit
) {
    Surface(
        color = VelvetSurface,
        shape = RoundedCornerShape(18.dp),
        modifier = Modifier
            .width(106.dp)
            .clip(RoundedCornerShape(18.dp))
            .border(1.dp, accent.copy(alpha = 0.28f), RoundedCornerShape(18.dp))
            .clickable { onClick() }
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(vertical = 14.dp, horizontal = 8.dp)
        ) {
            Surface(
                color = accent.copy(alpha = 0.16f),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.size(40.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(icon, contentDescription = label, tint = accent, modifier = Modifier.size(20.dp))
                }
            }
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}
