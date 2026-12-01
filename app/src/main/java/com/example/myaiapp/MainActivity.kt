package com.example.myaiapp

import android.app.TimePickerDialog
import android.graphics.Bitmap
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val storage = SecurLogStorage(applicationContext)
        setContent {
            SecurLogApp(storage = storage)
        }
    }
}

private enum class NavTab(val label: String, val headerTitle: String, val icon: ImageVector) {
    NEW("NEW", "ENTRY // 01", Icons.Rounded.AddBox),
    LOGS("LOGS", "RECORDS // LOG", Icons.Rounded.ListAlt),
    CONFIG("CONFIG", "CONFIG // USER", Icons.Rounded.Settings)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SecurLogApp(storage: SecurLogStorage) {
    val context = LocalContext.current

    var activeTab by remember { mutableStateOf(NavTab.NEW) }
    var logs by remember { mutableStateOf(storage.loadLogs()) }
    var profile by remember { mutableStateOf(storage.loadProfile()) }
    var theme by remember { mutableStateOf(storage.loadTheme()) }
    var spacing by remember { mutableStateOf(storage.loadSpacing()) }
    var wallpaper by remember { mutableStateOf<Bitmap?>(storage.loadWallpaper()) }

    var searchQuery by remember { mutableStateOf("") }
    var clockText by remember { mutableStateOf(currentTime24()) }

    // Modal states
    var checkInTarget by remember { mutableStateOf<TripLog?>(null) }
    var editTarget by remember { mutableStateOf<TripLog?>(null) }
    var deleteTarget by remember { mutableStateOf<TripLog?>(null) }
    var showProfileDialog by remember { mutableStateOf(false) }
    var showPurgeDialog by remember { mutableStateOf(false) }
    var vehicleMatches by remember { mutableStateOf<List<Pair<String, String>>>(emptyList()) }
    var onVehicleMatchSelected by remember { mutableStateOf<((String, String) -> Unit)?>(null) }

    // Live 24h clock
    LaunchedEffect(Unit) {
        while (true) {
            clockText = currentTime24()
            delay(10_000)
        }
    }

    // Export / Import / Wallpaper launchers
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    out.write(storage.exportBackupJson(profile, logs).toByteArray())
                }
                Toast.makeText(context, "Backup exported as JSON", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, "Export failed", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            runCatching {
                val text = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                    ?: error("Empty file")
                val (importedLogs, importedProf) = storage.importBackupJson(text)
                logs = importedLogs
                storage.saveLogs(importedLogs)
                if (importedProf != null) {
                    profile = importedProf
                    storage.saveProfile(importedProf)
                }
                Toast.makeText(context, "Imported ${importedLogs.size} record(s)", Toast.LENGTH_SHORT).show()
            }.onFailure {
                Toast.makeText(context, "Invalid JSON backup file", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val wallpaperLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.GetContent()
    ) { uri ->
        if (uri != null) {
            val bmp = storage.saveWallpaperFromUri(uri)
            if (bmp != null) {
                wallpaper = bmp
                Toast.makeText(context, "Wallpaper updated", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(context, "Could not load image", Toast.LENGTH_SHORT).show()
            }
        }
    }

    val palette = paletteFor(theme)
    val activeTripsCount = logs.count { it.timeIn.isBlank() }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(palette.bg)
    ) {
        // Ambient radial light orbs
        Canvas(modifier = Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(palette.orb1, Color.Transparent),
                    center = Offset(size.width * 0.15f, size.height * 0.10f),
                    radius = size.width * 0.7f
                ),
                center = Offset(size.width * 0.15f, size.height * 0.10f),
                radius = size.width * 0.7f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(palette.orb2, Color.Transparent),
                    center = Offset(size.width * 0.88f, size.height * 0.85f),
                    radius = size.width * 0.75f
                ),
                center = Offset(size.width * 0.88f, size.height * 0.85f),
                radius = size.width * 0.75f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(palette.orb3, Color.Transparent),
                    center = Offset(size.width * 0.65f, size.height * 0.45f),
                    radius = size.width * 0.55f
                ),
                center = Offset(size.width * 0.65f, size.height * 0.45f),
                radius = size.width * 0.55f
            )
        }

        // Optional custom wallpaper
        wallpaper?.let { bmp ->
            Image(
                bitmap = bmp.asImageBitmap(),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier
                    .fillMaxSize()
                    .alpha(0.32f)
            )
        }

        // Main Column: Header + Content
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
        ) {
            HeaderBar(
                title = activeTab.headerTitle,
                clockText = clockText,
                activeTripsCount = activeTripsCount,
                palette = palette,
                onStatusClick = {
                    Toast.makeText(
                        context,
                        "OFFLINE STORAGE • $activeTripsCount active trip(s)",
                        Toast.LENGTH_SHORT
                    ).show()
                }
            )

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                when (activeTab) {
                    NavTab.NEW -> NewEntryScreen(
                        palette = palette,
                        spacing = spacing,
                        escortName = profile.name,
                        allLogs = logs,
                        onVehicleLookup = { matches, applyCallback ->
                            vehicleMatches = matches
                            onVehicleMatchSelected = applyCallback
                        },
                        onSaveEntry = { newLog ->
                            val updated = listOf(newLog) + logs
                            logs = updated
                            storage.saveLogs(updated)
                            activeTab = NavTab.LOGS
                            Toast.makeText(context, "Trip entry saved", Toast.LENGTH_SHORT).show()
                        }
                    )

                    NavTab.LOGS -> LogsScreen(
                        palette = palette,
                        spacing = spacing,
                        logs = logs,
                        searchQuery = searchQuery,
                        onSearchChange = { searchQuery = it },
                        onCheckIn = { checkInTarget = it },
                        onEdit = { editTarget = it },
                        onDelete = { deleteTarget = it }
                    )

                    NavTab.CONFIG -> ConfigScreen(
                        palette = palette,
                        spacing = spacing,
                        profile = profile,
                        theme = theme,
                        onEditProfile = { showProfileDialog = true },
                        onThemeChange = {
                            theme = it
                            storage.saveTheme(it)
                        },
                        onSpacingChange = {
                            spacing = it
                            storage.saveSpacing(it)
                        },
                        onPickWallpaper = { wallpaperLauncher.launch("image/*") },
                        onClearWallpaper = {
                            storage.clearWallpaper()
                            wallpaper = null
                            Toast.makeText(context, "Wallpaper removed", Toast.LENGTH_SHORT).show()
                        },
                        onExportJson = {
                            exportLauncher.launch("securlog-backup-${LocalDate.now()}.json")
                        },
                        onImportJson = {
                            importLauncher.launch(arrayOf("application/json", "*/*"))
                        },
                        onPurgeAll = { showPurgeDialog = true }
                    )
                }
            }
        }

        // Floating Spatial Bottom Dock
        FloatingBottomDock(
            activeTab = activeTab,
            logsCount = logs.size,
            palette = palette,
            onSelect = { activeTab = it },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 14.dp, vertical = 12.dp)
        )

        // ==================== MODALS ====================

        // 1. Check-In Modal
        checkInTarget?.let { log ->
            CheckInSheet(
                palette = palette,
                initialTime = currentTime24(),
                onDismiss = { checkInTarget = null },
                onConfirm = { newTimeIn ->
                    val updated = logs.map { if (it.id == log.id) it.copy(timeIn = newTimeIn) else it }
                    logs = updated
                    storage.saveLogs(updated)
                    checkInTarget = null
                    Toast.makeText(context, "Checked in at $newTimeIn", Toast.LENGTH_SHORT).show()
                }
            )
        }

        // 2. Edit Trip Modal
        editTarget?.let { log ->
            EditTripSheet(
                log = log,
                palette = palette,
                spacing = spacing,
                onDismiss = { editTarget = null },
                onSave = { edited ->
                    val updated = logs.map { if (it.id == edited.id) edited else it }
                    logs = updated
                    storage.saveLogs(updated)
                    editTarget = null
                    Toast.makeText(context, "Trip record updated", Toast.LENGTH_SHORT).show()
                }
            )
        }

        // 3. Profile Edit Modal
        if (showProfileDialog) {
            ProfileSheet(
                profile = profile,
                palette = palette,
                onDismiss = { showProfileDialog = false },
                onSave = { updated ->
                    profile = updated
                    storage.saveProfile(updated)
                    showProfileDialog = false
                    Toast.makeText(context, "Escort profile saved", Toast.LENGTH_SHORT).show()
                }
            )
        }

        // 4. Vehicle Quick Lookup Modal
        if (vehicleMatches.isNotEmpty()) {
            ModalBottomSheet(
                onDismissRequest = { vehicleMatches = emptyList() },
                containerColor = palette.modal,
                contentColor = palette.textMain
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .padding(bottom = 28.dp)
                ) {
                    Text(
                        text = "VEHICLE MATCHES",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 14.sp,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = TextAlign.Center
                    )
                    Text(
                        text = "Tap a previous record to auto-fill",
                        fontSize = 12.sp,
                        color = palette.textMuted,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 4.dp, bottom = 14.dp),
                        textAlign = TextAlign.Center
                    )
                    vehicleMatches.forEach { (veh, drv) ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(bottom = 8.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(palette.recessed)
                                .border(1.dp, palette.border, RoundedCornerShape(14.dp))
                                .clickable {
                                    onVehicleMatchSelected?.invoke(veh, drv)
                                    vehicleMatches = emptyList()
                                }
                                .padding(horizontal = 14.dp, vertical = 14.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "$veh // ${drv.ifBlank { "Unknown Driver" }}",
                                fontFamily = FontFamily.Monospace,
                                fontSize = 12.sp,
                                color = palette.textMain
                            )
                            Icon(
                                Icons.Rounded.ChevronRight,
                                contentDescription = null,
                                tint = palette.textMuted,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            }
        }

        // 5. Delete Confirmation
        deleteTarget?.let { log ->
            ConfirmDangerDialog(
                title = "DELETE TRIP ENTRY",
                message = "Permanently remove this record from local logs?",
                palette = palette,
                onDismiss = { deleteTarget = null },
                onConfirm = {
                    val updated = logs.filterNot { it.id == log.id }
                    logs = updated
                    storage.saveLogs(updated)
                    deleteTarget = null
                    Toast.makeText(context, "Trip deleted", Toast.LENGTH_SHORT).show()
                }
            )
        }

        // 6. Purge Confirmation
        if (showPurgeDialog) {
            ConfirmDangerDialog(
                title = "PURGE LOCAL RECORDS",
                message = "Delete every saved trip log from this device?",
                palette = palette,
                onDismiss = { showPurgeDialog = false },
                onConfirm = {
                    logs = emptyList()
                    storage.saveLogs(emptyList())
                    showPurgeDialog = false
                    Toast.makeText(context, "All local records purged", Toast.LENGTH_SHORT).show()
                }
            )
        }
    }
}

@Composable
private fun HeaderBar(
    title: String,
    clockText: String,
    activeTripsCount: Int,
    palette: SecurPalette,
    onStatusClick: () -> Unit
) {
    val pulse = rememberInfiniteTransition(label = "pulse")
    val dotAlpha by pulse.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(tween(900), RepeatMode.Reverse),
        label = "dotAlpha"
    )

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 13.sp,
            letterSpacing = 0.7.sp,
            color = palette.textMain
        )

        Row(
            modifier = Modifier
                .clip(CircleShape)
                .background(palette.card)
                .border(1.dp, palette.border, CircleShape)
                .clickable(onClick = onStatusClick)
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .alpha(dotAlpha)
                    .clip(CircleShape)
                    .background(palette.success)
            )
            Text(
                text = clockText,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                color = palette.textMain
            )
            Text(
                text = "|",
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                color = palette.textMuted
            )
            Text(
                text = if (activeTripsCount > 0) "$activeTripsCount ACTIVE" else "ONLINE",
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                color = palette.textMain
            )
        }
    }
    HorizontalDivider(color = palette.border.copy(alpha = 0.5f))
}

@Composable
private fun FloatingBottomDock(
    activeTab: NavTab,
    logsCount: Int,
    palette: SecurPalette,
    onSelect: (NavTab) -> Unit,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(palette.dock)
            .border(1.dp, palette.rimTop.copy(alpha = 0.45f), CircleShape)
            .padding(6.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        NavTab.entries.forEach { tab ->
            val selected = tab == activeTab
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(50.dp)
                    .clip(CircleShape)
                    .background(if (selected) palette.segActiveBg else Color.Transparent)
                    .clickable { onSelect(tab) },
                contentAlignment = Alignment.Center
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.label,
                        tint = if (selected) palette.segActiveText else palette.textMuted,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = tab.label,
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = if (selected) palette.segActiveText else palette.textMuted
                    )
                }

                if (tab == NavTab.LOGS && logsCount > 0) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(top = 4.dp, end = 14.dp)
                            .clip(CircleShape)
                            .background(palette.success)
                            .padding(horizontal = 5.dp, vertical = 1.dp)
                    ) {
                        Text(
                            text = if (logsCount > 99) "99+" else logsCount.toString(),
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 9.sp,
                            color = Color(0xFF041007)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun NewEntryScreen(
    palette: SecurPalette,
    spacing: AppSpacing,
    escortName: String,
    allLogs: List<TripLog>,
    onVehicleLookup: (List<Pair<String, String>>, (String, String) -> Unit) -> Unit,
    onSaveEntry: (TripLog) -> Unit
) {
    var primaryName by remember { mutableStateOf("") }
    var direction by remember { mutableStateOf("Pick") }
    var primaryId by remember { mutableStateOf("") }
    var primaryDest by remember { mutableStateOf("") }
    val extraPassengers = remember { mutableStateListOf<Passenger>() }
    var vehNum by remember { mutableStateOf("") }
    var driverName by remember { mutableStateOf("") }
    var timeOut by remember { mutableStateOf("") }
    var timeIn by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp)
            .padding(top = 14.dp, bottom = 110.dp)
    ) {
        GlassCard(palette = palette, pad = spacing.cardPad) {
            SectionTitle("PRIMARY PASSENGER", palette)
            GlassField("FULL NAME", primaryName, { primaryName = it }, palette)
            Spacer(Modifier.height(spacing.fieldGap))
            FieldLabel("TRIP DIRECTION", palette)
            SegmentedToggle(
                options = listOf("PICK" to "Pick", "DROP" to "Drop"),
                selectedValue = direction,
                palette = palette,
                onSelect = { direction = it }
            )
            Spacer(Modifier.height(spacing.fieldGap))
            GlassField("ID NUMBER", primaryId, { primaryId = it }, palette, mono = true)
            Spacer(Modifier.height(spacing.fieldGap))
            GlassField("DESTINATION", primaryDest, { primaryDest = it }, palette)
        }

        GlassCard(palette = palette, pad = spacing.cardPad) {
            SectionTitle("ADDITIONAL PASSENGERS", palette)
            extraPassengers.forEachIndexed { idx, pax ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 10.dp)
                        .clip(RoundedCornerShape(16.dp))
                        .background(palette.recessed)
                        .border(1.dp, palette.border, RoundedCornerShape(16.dp))
                        .padding(12.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "PASSENGER ${idx + 2}",
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            color = palette.textMuted
                        )
                        Row(
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(palette.dangerSoft)
                                .border(1.dp, palette.danger.copy(alpha = 0.4f), CircleShape)
                                .clickable { extraPassengers.removeAt(idx) }
                                .padding(horizontal = 10.dp, vertical = 5.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(Icons.Rounded.Close, null, tint = palette.danger, modifier = Modifier.size(12.dp))
                            Text(
                                text = "REMOVE",
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 10.sp,
                                color = palette.danger
                            )
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    GlassField("FULL NAME", pax.name, { extraPassengers[idx] = pax.copy(name = it) }, palette)
                    Spacer(Modifier.height(8.dp))
                    GlassField("ID NUMBER", pax.id, { extraPassengers[idx] = pax.copy(id = it) }, palette, mono = true)
                    Spacer(Modifier.height(8.dp))
                    GlassField("DESTINATION", pax.dest, { extraPassengers[idx] = pax.copy(dest = it) }, palette)
                }
            }
            SecondaryGlassButton(
                text = "ADD PASSENGER",
                icon = Icons.Rounded.Add,
                palette = palette,
                onClick = { extraPassengers.add(Passenger()) }
            )
        }

        GlassCard(palette = palette, pad = spacing.cardPad) {
            SectionTitle("VEHICLE & DRIVER", palette)
            GlassField(
                label = "VEHICLE NUMBER",
                value = vehNum,
                onValueChange = { input ->
                    vehNum = input
                    val digits = input.filter { it.isDigit() }
                    if (digits.length == 4) {
                        val matches = allLogs
                            .filter { it.vehNum.endsWith(digits) }
                            .map { it.vehNum to it.driverName }
                            .distinct()
                        if (matches.isNotEmpty()) {
                            onVehicleLookup(matches) { matchedVeh, matchedDrv ->
                                vehNum = matchedVeh
                                driverName = matchedDrv
                            }
                        }
                    }
                },
                palette = palette,
                mono = true
            )
            Spacer(Modifier.height(spacing.fieldGap))
            GlassField("DRIVER NAME", driverName, { driverName = it }, palette)
        }

        GlassCard(palette = palette, pad = spacing.cardPad) {
            SectionTitle("TIME SCHEDULE", palette)
            TimePickerField("TIME OUT", timeOut, { timeOut = it }, palette)
            Spacer(Modifier.height(spacing.fieldGap))
            TimePickerField("TIME IN", timeIn, { timeIn = it }, palette)
        }

        PrimaryGlassButton(
            text = "SAVE ENTRY",
            icon = Icons.Rounded.Save,
            palette = palette,
            onClick = {
                val paxList = buildList {
                    add(
                        Passenger(
                            name = primaryName.trim().ifBlank { "Primary Passenger" },
                            id = primaryId.trim(),
                            dest = primaryDest.trim(),
                            type = direction
                        )
                    )
                    extraPassengers.forEach { p ->
                        if (p.name.isNotBlank() || p.id.isNotBlank() || p.dest.isNotBlank()) {
                            add(
                                Passenger(
                                    name = p.name.trim().ifBlank { "Additional Passenger" },
                                    id = p.id.trim(),
                                    dest = p.dest.trim(),
                                    type = direction
                                )
                            )
                        }
                    }
                }
                val entry = TripLog(
                    id = System.currentTimeMillis(),
                    escortName = escortName.ifBlank { "Security Escort" },
                    passengers = paxList,
                    vehNum = vehNum.trim(),
                    driverName = driverName.trim(),
                    timeOut = timeOut,
                    timeIn = timeIn,
                    date = todayString(),
                    timestamp = System.currentTimeMillis()
                )
                primaryName = ""
                primaryId = ""
                primaryDest = ""
                direction = "Pick"
                extraPassengers.clear()
                vehNum = ""
                driverName = ""
                timeOut = ""
                timeIn = ""
                onSaveEntry(entry)
            }
        )
    }
}

@Composable
private fun LogsScreen(
    palette: SecurPalette,
    spacing: AppSpacing,
    logs: List<TripLog>,
    searchQuery: String,
    onSearchChange: (String) -> Unit,
    onCheckIn: (TripLog) -> Unit,
    onEdit: (TripLog) -> Unit,
    onDelete: (TripLog) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var statusFilter by remember { mutableStateOf("ALL") } // "ALL", "ACTIVE", "DONE"
    val expandedLogIds = remember { mutableStateListOf<Long>() }
    val collapsedDates = remember { mutableStateListOf<String>() }

    val q = searchQuery.trim().lowercase(Locale.getDefault())
    val activeCount = remember(logs) { logs.count { it.timeIn.isBlank() } }
    val doneCount = remember(logs) { logs.count { it.timeIn.isNotBlank() } }

    val filtered = remember(logs, q, statusFilter) {
        logs.filter { log ->
            val isActive = log.timeIn.isBlank()
            val matchesStatus = when (statusFilter) {
                "ACTIVE" -> isActive
                "DONE" -> !isActive
                else -> true
            }
            val matchesQuery = q.isEmpty() ||
                log.vehNum.lowercase(Locale.getDefault()).contains(q) ||
                log.driverName.lowercase(Locale.getDefault()).contains(q) ||
                log.escortName.lowercase(Locale.getDefault()).contains(q) ||
                log.date.lowercase(Locale.getDefault()).contains(q) ||
                log.passengers.any { p ->
                    p.name.lowercase(Locale.getDefault()).contains(q) ||
                        p.id.lowercase(Locale.getDefault()).contains(q) ||
                        p.dest.lowercase(Locale.getDefault()).contains(q)
                }
            matchesStatus && matchesQuery
        }
    }

    val groupedByDate = remember(filtered) {
        val map = LinkedHashMap<String, MutableList<TripLog>>()
        for (item in filtered) {
            val key = item.date.ifBlank { "UNSCHEDULED" }
            map.getOrPut(key) { mutableListOf() }.add(item)
        }
        map.toList()
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 14.dp),
        contentPadding = PaddingValues(top = 14.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Search Bar
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CircleShape)
                    .background(palette.card)
                    .border(1.dp, palette.border, CircleShape)
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(Icons.Rounded.Search, null, tint = palette.textMuted, modifier = Modifier.size(18.dp))
                Box(modifier = Modifier.weight(1f)) {
                    if (searchQuery.isEmpty()) {
                        Text("Search name, ID, vehicle, driver...", color = palette.textMuted, fontSize = 14.sp)
                    }
                    BasicTextField(
                        value = searchQuery,
                        onValueChange = onSearchChange,
                        singleLine = true,
                        textStyle = TextStyle(color = palette.textMain, fontSize = 15.sp),
                        cursorBrush = SolidColor(palette.textMain),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                if (searchQuery.isNotEmpty()) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = null,
                        tint = palette.textMuted,
                        modifier = Modifier
                            .size(18.dp)
                            .clickable { onSearchChange("") }
                    )
                }
            }
        }

        // Filter Pills
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf(
                    "ALL" to "ALL (${logs.size})",
                    "ACTIVE" to "IN TRIP ($activeCount)",
                    "DONE" to "DONE ($doneCount)"
                ).forEach { (key, label) ->
                    val selected = statusFilter == key
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(36.dp)
                            .clip(CircleShape)
                            .background(if (selected) palette.segActiveBg else palette.card)
                            .border(
                                1.dp,
                                if (selected) palette.segActiveBg else palette.border,
                                CircleShape
                            )
                            .clickable { statusFilter = key },
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = label,
                            fontFamily = FontFamily.Monospace,
                            fontWeight = FontWeight.Bold,
                            fontSize = 10.sp,
                            color = if (selected) palette.segActiveText else palette.textMuted
                        )
                    }
                }
            }
        }

        if (groupedByDate.isEmpty()) {
            item {
                Text(
                    text = "NO RECORDS FOUND",
                    fontFamily = FontFamily.Monospace,
                    fontSize = 12.sp,
                    color = palette.textMuted,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 48.dp)
                )
            }
        } else {
            groupedByDate.forEach { (dateLabel, dateLogs) ->
                val isDateCollapsed = collapsedDates.contains(dateLabel)

                item(key = "group_$dateLabel") {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(22.dp))
                            .background(palette.card.copy(alpha = 0.72f))
                            .border(1.dp, palette.border, RoundedCornerShape(22.dp))
                            .padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    if (isDateCollapsed) collapsedDates.remove(dateLabel)
                                    else collapsedDates.add(dateLabel)
                                }
                                .padding(horizontal = 4.dp, vertical = 4.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = dateLabel.uppercase(Locale.getDefault()),
                                fontFamily = FontFamily.Monospace,
                                fontWeight = FontWeight.Bold,
                                fontSize = 13.sp,
                                letterSpacing = 0.6.sp,
                                color = palette.textMain
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .clip(RoundedCornerShape(8.dp))
                                        .background(palette.successSoft)
                                        .border(1.dp, palette.success.copy(alpha = 0.4f), RoundedCornerShape(8.dp))
                                        .padding(horizontal = 8.dp, vertical = 4.dp)
                                ) {
                                    Text(
                                        text = "${dateLogs.size} ${if (dateLogs.size == 1) "RECORD" else "RECORDS"}",
                                        fontFamily = FontFamily.Monospace,
                                        fontWeight = FontWeight.ExtraBold,
                                        fontSize = 10.sp,
                                        color = palette.success
                                    )
                                }
                                Icon(
                                    imageVector = if (isDateCollapsed) Icons.Rounded.KeyboardArrowDown else Icons.Rounded.KeyboardArrowUp,
                                    contentDescription = null,
                                    tint = palette.textMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                        }

                        if (!isDateCollapsed) {
                            dateLogs.forEachIndexed { indexInDay, log ->
                                val isExpanded = expandedLogIds.contains(log.id)
                                val isActive = log.timeIn.isBlank()
                                val primary = log.passengers.firstOrNull() ?: Passenger()
                                val dirUpper = primary.type.uppercase(Locale.getDefault()).ifBlank { "PICK" }
                                val entryCode = "#${(log.id % 100000).toString().padStart(5, '0')}"

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(if (isExpanded) palette.cardElevated else palette.recessed)
                                        .border(
                                            width = if (isActive) 1.5.dp else 1.dp,
                                            color = if (isActive) palette.success.copy(alpha = 0.55f) else palette.border,
                                            shape = RoundedCornerShape(18.dp)
                                        )
                                        .clickable {
                                            if (isExpanded) expandedLogIds.remove(log.id)
                                            else expandedLogIds.add(log.id)
                                        }
                                        .padding(spacing.cardPad)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        val extraCount = (log.passengers.size - 1).coerceAtLeast(0)
                                        val titleText = if (extraCount > 0) {
                                            "${primary.name} +$extraCount"
                                        } else {
                                            primary.name
                                        }
                                        Text(
                                            text = titleText,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 17.sp,
                                            color = palette.textMain,
                                            modifier = Modifier.weight(1f)
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Box(
                                            modifier = Modifier
                                                .clip(RoundedCornerShape(8.dp))
                                                .background(
                                                    if (dirUpper == "DROP") palette.card else palette.successSoft
                                                )
                                                .border(
                                                    1.dp,
                                                    if (dirUpper == "DROP") palette.border else palette.success.copy(alpha = 0.45f),
                                                    RoundedCornerShape(8.dp)
                                                )
                                                .padding(horizontal = 9.dp, vertical = 4.dp)
                                        ) {
                                            Text(
                                                text = dirUpper,
                                                fontFamily = FontFamily.Monospace,
                                                fontWeight = FontWeight.ExtraBold,
                                                fontSize = 10.sp,
                                                color = if (dirUpper == "DROP") palette.textMuted else palette.success
                                            )
                                        }
                                    }

                                    val subLine = buildList {
                                        if (primary.id.isNotBlank()) add("ID: ${primary.id}")
                                        if (primary.dest.isNotBlank()) add(primary.dest)
                                    }.joinToString("  ")
                                    if (subLine.isNotBlank()) {
                                        Text(
                                            text = subLine,
                                            fontSize = 12.sp,
                                            color = palette.textMuted,
                                            modifier = Modifier.padding(top = 4.dp)
                                        )
                                    }

                                    if (!isExpanded) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(top = 8.dp),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "${log.timeOut.ifBlank { "--:--" }} -> ${log.timeIn.ifBlank { "IN TRIP" }}",
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 12.sp,
                                                color = if (isActive) palette.success else palette.textMuted
                                            )
                                            Icon(
                                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                                contentDescription = null,
                                                tint = palette.textMuted,
                                                modifier = Modifier.size(18.dp)
                                            )
                                        }
                                    } else {
                                        HorizontalDivider(
                                            color = palette.border.copy(alpha = 0.55f),
                                            modifier = Modifier.padding(vertical = 12.dp)
                                        )

                                        DetailKeyValueRow("VEHICLE", log.vehNum.ifBlank { "N/A" }, palette, mono = true)
                                        Spacer(Modifier.height(10.dp))
                                        DetailKeyValueRow(
                                            "TIME",
                                            "${log.timeOut.ifBlank { "--:--" }} -> ${log.timeIn.ifBlank { "IN TRIP" }}",
                                            palette,
                                            mono = true
                                        )
                                        Spacer(Modifier.height(10.dp))
                                        DetailKeyValueRow("DRIVER", log.driverName.ifBlank { "N/A" }, palette, mono = false)

                                        if (log.passengers.size > 1) {
                                            Spacer(Modifier.height(10.dp))
                                            val paxListText = log.passengers.drop(1).joinToString(", ") { pax ->
                                                val idTag = if (pax.id.isNotBlank()) " (${pax.id})" else ""
                                                val destTag = if (pax.dest.isNotBlank()) " -> ${pax.dest}" else ""
                                                "${pax.name}$idTag$destTag"
                                            }
                                            DetailKeyValueRow("MORE PAX", paxListText, palette, mono = false)
                                        }

                                        HorizontalDivider(
                                            color = palette.border.copy(alpha = 0.55f),
                                            modifier = Modifier.padding(vertical = 12.dp)
                                        )

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(
                                                text = "ENTRY $entryCode",
                                                fontFamily = FontFamily.Monospace,
                                                fontSize = 11.sp,
                                                letterSpacing = 0.6.sp,
                                                color = palette.textMuted
                                            )
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                horizontalArrangement = Arrangement.spacedBy(4.dp)
                                            ) {
                                                Icon(
                                                    Icons.Rounded.KeyboardArrowUp,
                                                    contentDescription = null,
                                                    tint = palette.textMuted,
                                                    modifier = Modifier.size(16.dp)
                                                )
                                                Text(
                                                    text = "COLLAPSE",
                                                    fontFamily = FontFamily.Monospace,
                                                    fontSize = 11.sp,
                                                    color = palette.textMuted
                                                )
                                            }
                                        }

                                        Spacer(Modifier.height(12.dp))

                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            ExpandedActionTile(
                                                label = "EDIT",
                                                icon = Icons.Rounded.Edit,
                                                bg = palette.recessed,
                                                borderColor = palette.border,
                                                tint = palette.textMuted,
                                                modifier = Modifier.weight(1f),
                                                onClick = { onEdit(log) }
                                            )

                                            if (isActive) {
                                                ExpandedActionTile(
                                                    label = "CHECK IN",
                                                    icon = Icons.Rounded.CheckCircle,
                                                    bg = palette.successSoft,
                                                    borderColor = palette.success.copy(alpha = 0.45f),
                                                    tint = palette.success,
                                                    modifier = Modifier.weight(1f),
                                                    onClick = { onCheckIn(log) }
                                                )
                                            } else {
                                                ExpandedActionTile(
                                                    label = "COPY",
                                                    icon = Icons.Rounded.ContentCopy,
                                                    bg = palette.recessed,
                                                    borderColor = palette.border,
                                                    tint = palette.textMuted,
                                                    modifier = Modifier.weight(1f),
                                                    onClick = {
                                                        val summary = buildString {
                                                            appendLine("${log.date} | $entryCode")
                                                            appendLine("Passenger: ${primary.name} [$dirUpper] ID:${primary.id} -> ${primary.dest}")
                                                            appendLine("Vehicle: ${log.vehNum} | Driver: ${log.driverName}")
                                                            append("Time: ${log.timeOut.ifBlank { "--:--" }} -> ${log.timeIn.ifBlank { "IN TRIP" }}")
                                                        }
                                                        clipboard.setText(AnnotatedString(summary))
                                                        Toast.makeText(context, "Record copied", Toast.LENGTH_SHORT).show()
                                                    }
                                                )
                                            }

                                            ExpandedActionTile(
                                                label = "DELETE",
                                                icon = Icons.Rounded.Delete,
                                                bg = palette.dangerSoft,
                                                borderColor = palette.danger.copy(alpha = 0.45f),
                                                tint = palette.danger,
                                                modifier = Modifier.weight(1f),
                                                onClick = { onDelete(log) }
                                            )
                                        }
                                    }
                                }

                                if (indexInDay < dateLogs.lastIndex) {
                                    Spacer(Modifier.height(2.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailKeyValueRow(
    label: String,
    value: String,
    palette: SecurPalette,
    mono: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            letterSpacing = 0.7.sp,
            color = palette.textMuted
        )
        Text(
            text = value,
            fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default,
            fontWeight = FontWeight.Medium,
            fontSize = 15.sp,
            color = palette.textMain,
            textAlign = TextAlign.End
        )
    }
}

@Composable
private fun ExpandedActionTile(
    label: String,
    icon: ImageVector,
    bg: Color,
    borderColor: Color,
    tint: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Column(
        modifier = modifier
            .height(64.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(bg)
            .border(1.dp, borderColor, RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = tint,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.height(5.dp))
        Text(
            text = label,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 10.sp,
            letterSpacing = 0.5.sp,
            color = tint
        )
    }
}

@Composable
private fun ConfigScreen(
    palette: SecurPalette,
    spacing: AppSpacing,
    profile: EscortProfile,
    theme: AppTheme,
    onEditProfile: () -> Unit,
    onThemeChange: (AppTheme) -> Unit,
    onSpacingChange: (AppSpacing) -> Unit,
    onPickWallpaper: () -> Unit,
    onClearWallpaper: () -> Unit,
    onExportJson: () -> Unit,
    onImportJson: () -> Unit,
    onPurgeAll: () -> Unit
) {
    var openSection by remember { mutableIntStateOf(1) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 14.dp)
            .padding(top = 14.dp, bottom = 110.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        CollapsibleSection("1. ESCORT PROFILE", openSection == 1, palette, { openSection = if (openSection == 1) 0 else 1 }) {
            Text(profile.name, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = palette.textMain)
            Text(
                text = if (profile.id.isNotBlank()) "ID: ${profile.id}" else "ID: Unassigned",
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                color = palette.textMuted,
                modifier = Modifier.padding(top = 3.dp, bottom = 12.dp)
            )
            SecondaryGlassButton("EDIT PROFILE DETAILS", Icons.Rounded.Person, palette, onEditProfile)
        }

        CollapsibleSection("2. FONT & SPACING", openSection == 2, palette, { openSection = if (openSection == 2) 0 else 2 }) {
            FieldLabel("SELECT LAYOUT DENSITY", palette)
            SegmentedToggle(
                options = AppSpacing.entries.map { it.label to it },
                selectedValue = spacing,
                palette = palette,
                onSelect = onSpacingChange
            )
        }

        CollapsibleSection("3. THEME PRESETS", openSection == 3, palette, { openSection = if (openSection == 3) 0 else 3 }) {
            FieldLabel("SELECT COLOR THEME", palette)
            SegmentedToggle(
                options = AppTheme.entries.map { it.label to it },
                selectedValue = theme,
                palette = palette,
                onSelect = onThemeChange
            )
        }

        CollapsibleSection("4. WALLPAPER & BACKGROUND", openSection == 4, palette, { openSection = if (openSection == 4) 0 else 4 }) {
            SecondaryGlassButton("CHOOSE WALLPAPER IMAGE", Icons.Rounded.Image, palette, onPickWallpaper)
            Spacer(Modifier.height(8.dp))
            SecondaryGlassButton("REMOVE WALLPAPER", Icons.Rounded.Delete, palette, onClearWallpaper)
        }

        CollapsibleSection("5. DATABASE MANAGEMENT", openSection == 5, palette, { openSection = if (openSection == 5) 0 else 5 }) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(palette.recessed)
                    .border(1.dp, palette.border, RoundedCornerShape(12.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("STORAGE ENGINE", fontFamily = FontFamily.Monospace, fontSize = 11.sp, color = palette.textMuted)
                Text("NATIVE OFFLINE", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.ExtraBold, fontSize = 11.sp, color = palette.success)
            }
            Spacer(Modifier.height(10.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(modifier = Modifier.weight(1f)) {
                    SecondaryGlassButton("EXPORT JSON", Icons.Rounded.Download, palette, onExportJson)
                }
                Box(modifier = Modifier.weight(1f)) {
                    SecondaryGlassButton("IMPORT JSON", Icons.Rounded.Upload, palette, onImportJson)
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .clip(RoundedCornerShape(16.dp))
                    .background(palette.dangerSoft)
                    .border(1.dp, palette.danger.copy(alpha = 0.45f), RoundedCornerShape(16.dp))
                    .clickable(onClick = onPurgeAll),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Rounded.Warning, null, tint = palette.danger, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(8.dp))
                Text(
                    text = "PURGE LOCAL RECORDS",
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = palette.danger
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CheckInSheet(
    palette: SecurPalette,
    initialTime: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var timeIn by remember { mutableStateOf(initialTime) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.modal,
        contentColor = palette.textMain
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp)
        ) {
            Text(
                text = "CONFIRM RETURN TIME",
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 14.sp,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center
            )
            Text(
                text = "Set check-in time for active trip",
                fontSize = 12.sp,
                color = palette.textMuted,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 4.dp, bottom = 14.dp),
                textAlign = TextAlign.Center
            )
            TimePickerField("TIME IN", timeIn, { timeIn = it }, palette)
            Spacer(Modifier.height(16.dp))
            PrimaryGlassButton("CONFIRM CHECK IN", Icons.Rounded.CheckCircle, palette) {
                if (timeIn.isNotBlank()) onConfirm(timeIn)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProfileSheet(
    profile: EscortProfile,
    palette: SecurPalette,
    onDismiss: () -> Unit,
    onSave: (EscortProfile) -> Unit
) {
    var name by remember { mutableStateOf(if (profile.name == "Security Escort") "" else profile.name) }
    var badgeId by remember { mutableStateOf(profile.id) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.modal,
        contentColor = palette.textMain
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp)
        ) {
            Text(
                text = "ESCORT PROFILE",
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 14.sp,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(14.dp))
            GlassField("ESCORT NAME", name, { name = it }, palette)
            Spacer(Modifier.height(12.dp))
            GlassField("BADGE ID", badgeId, { badgeId = it }, palette, mono = true)
            Spacer(Modifier.height(16.dp))
            PrimaryGlassButton("SAVE PROFILE", Icons.Rounded.CheckCircle, palette) {
                onSave(EscortProfile(name.trim().ifBlank { "Security Escort" }, badgeId.trim()))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EditTripSheet(
    log: TripLog,
    palette: SecurPalette,
    spacing: AppSpacing,
    onDismiss: () -> Unit,
    onSave: (TripLog) -> Unit
) {
    val first = log.passengers.firstOrNull() ?: Passenger()
    var primaryName by remember { mutableStateOf(first.name) }
    var direction by remember { mutableStateOf(first.type) }
    var primaryId by remember { mutableStateOf(first.id) }
    var primaryDest by remember { mutableStateOf(first.dest) }
    val extras = remember { mutableStateListOf<Passenger>().apply { addAll(log.passengers.drop(1)) } }
    var vehNum by remember { mutableStateOf(log.vehNum) }
    var driverName by remember { mutableStateOf(log.driverName) }
    var timeOut by remember { mutableStateOf(log.timeOut) }
    var timeIn by remember { mutableStateOf(log.timeIn) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        containerColor = palette.modal,
        contentColor = palette.textMain
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp)
                .padding(bottom = 28.dp)
        ) {
            Text(
                text = "EDIT TRIP RECORD",
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 14.sp,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center
            )
            Spacer(Modifier.height(14.dp))
            GlassField("FULL NAME", primaryName, { primaryName = it }, palette)
            Spacer(Modifier.height(spacing.fieldGap))
            FieldLabel("TRIP DIRECTION", palette)
            SegmentedToggle(listOf("PICK" to "Pick", "DROP" to "Drop"), direction, palette) { direction = it }
            Spacer(Modifier.height(spacing.fieldGap))
            GlassField("ID NUMBER", primaryId, { primaryId = it }, palette, mono = true)
            Spacer(Modifier.height(spacing.fieldGap))
            GlassField("DESTINATION", primaryDest, { primaryDest = it }, palette)
            Spacer(Modifier.height(spacing.fieldGap))

            extras.forEachIndexed { idx, p ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    FieldLabel("PASSENGER ${idx + 2}", palette)
                    Text(
                        text = "REMOVE",
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        color = palette.danger,
                        modifier = Modifier.clickable { extras.removeAt(idx) }
                    )
                }
                GlassField("FULL NAME", p.name, { extras[idx] = p.copy(name = it) }, palette)
                Spacer(Modifier.height(6.dp))
                GlassField("ID NUMBER", p.id, { extras[idx] = p.copy(id = it) }, palette, mono = true)
                Spacer(Modifier.height(6.dp))
                GlassField("DESTINATION", p.dest, { extras[idx] = p.copy(dest = it) }, palette)
                Spacer(Modifier.height(10.dp))
            }
            SecondaryGlassButton("ADD PASSENGER", Icons.Rounded.Add, palette) { extras.add(Passenger()) }
            Spacer(Modifier.height(spacing.fieldGap))
            GlassField("VEHICLE NUMBER", vehNum, { vehNum = it }, palette, mono = true)
            Spacer(Modifier.height(spacing.fieldGap))
            GlassField("DRIVER NAME", driverName, { driverName = it }, palette)
            Spacer(Modifier.height(spacing.fieldGap))
            TimePickerField("TIME OUT", timeOut, { timeOut = it }, palette)
            Spacer(Modifier.height(spacing.fieldGap))
            TimePickerField("TIME IN", timeIn, { timeIn = it }, palette)
            Spacer(Modifier.height(16.dp))

            PrimaryGlassButton("UPDATE RECORD", Icons.Rounded.Edit, palette) {
                val updatedPax = buildList {
                    add(Passenger(primaryName.trim().ifBlank { "Primary Passenger" }, primaryId.trim(), primaryDest.trim(), direction))
                    extras.forEach { p ->
                        if (p.name.isNotBlank() || p.id.isNotBlank() || p.dest.isNotBlank()) {
                            add(Passenger(p.name.trim().ifBlank { "Additional Passenger" }, p.id.trim(), p.dest.trim(), direction))
                        }
                    }
                }
                onSave(
                    log.copy(
                        passengers = updatedPax,
                        vehNum = vehNum.trim(),
                        driverName = driverName.trim(),
                        timeOut = timeOut,
                        timeIn = timeIn
                    )
                )
            }
        }
    }
}

@Composable
private fun ConfirmDangerDialog(
    title: String,
    message: String,
    palette: SecurPalette,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.modal,
        titleContentColor = palette.textMain,
        textContentColor = palette.textMuted,
        title = { Text(title, fontFamily = FontFamily.Monospace, fontWeight = FontWeight.ExtraBold, fontSize = 14.sp) },
        text = { Text(message, fontSize = 13.sp) },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = palette.danger, contentColor = Color.White)
            ) {
                Text("CONFIRM", fontFamily = FontFamily.Monospace, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("CANCEL", fontFamily = FontFamily.Monospace, color = palette.textMuted)
            }
        }
    )
}

// ==================== REUSABLE GLASS UI COMPONENTS ====================

@Composable
private fun GlassCard(
    palette: SecurPalette,
    pad: androidx.compose.ui.unit.Dp,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 13.dp)
            .clip(RoundedCornerShape(20.dp))
            .background(palette.card)
            .border(1.dp, palette.border, RoundedCornerShape(20.dp))
            .padding(pad),
        content = content
    )
}

@Composable
private fun SectionTitle(text: String, palette: SecurPalette) {
    Text(
        text = text,
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        fontSize = 10.5.sp,
        letterSpacing = 0.9.sp,
        color = palette.textMuted,
        modifier = Modifier.padding(bottom = 10.dp)
    )
}

@Composable
private fun FieldLabel(text: String, palette: SecurPalette) {
    Text(
        text = text,
        fontFamily = FontFamily.Monospace,
        fontWeight = FontWeight.Bold,
        fontSize = 10.sp,
        letterSpacing = 0.6.sp,
        color = palette.textMuted,
        modifier = Modifier.padding(bottom = 6.dp)
    )
}

@Composable
private fun GlassField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    palette: SecurPalette,
    mono: Boolean = false
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        FieldLabel(label, palette)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 46.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(palette.recessed)
                .border(1.dp, palette.border, RoundedCornerShape(14.dp))
                .padding(horizontal = 13.dp, vertical = 12.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                singleLine = true,
                textStyle = TextStyle(
                    color = palette.textMain,
                    fontSize = 15.sp,
                    fontFamily = if (mono) FontFamily.Monospace else FontFamily.Default
                ),
                cursorBrush = SolidColor(palette.textMain),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun <T> SegmentedToggle(
    options: List<Pair<String, T>>,
    selectedValue: T,
    palette: SecurPalette,
    onSelect: (T) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CircleShape)
            .background(palette.recessed)
            .border(1.dp, palette.border, CircleShape)
            .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        options.forEach { (label, value) ->
            val selected = value == selectedValue
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(42.dp)
                    .clip(CircleShape)
                    .background(if (selected) palette.segActiveBg else Color.Transparent)
                    .clickable { onSelect(value) },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = label,
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = if (selected) palette.segActiveText else palette.textMuted
                )
            }
        }
    }
}

@Composable
private fun PrimaryGlassButton(
    text: String,
    icon: ImageVector,
    palette: SecurPalette,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = palette.ctaBg,
            contentColor = palette.textInverse
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.ExtraBold,
            fontSize = 12.sp,
            letterSpacing = 0.8.sp
        )
    }
}

@Composable
private fun SecondaryGlassButton(
    text: String,
    icon: ImageVector,
    palette: SecurPalette,
    onClick: () -> Unit
) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.dp, palette.border),
        colors = ButtonDefaults.outlinedButtonColors(
            containerColor = palette.cardElevated,
            contentColor = palette.textMain
        ),
        modifier = Modifier
            .fillMaxWidth()
            .height(46.dp)
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(7.dp))
        Text(
            text = text,
            fontFamily = FontFamily.Monospace,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp
        )
    }
}

@Composable
private fun CollapsibleSection(
    title: String,
    expanded: Boolean,
    palette: SecurPalette,
    onToggle: () -> Unit,
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(palette.card)
            .border(1.dp, palette.border, RoundedCornerShape(20.dp))
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .clickable(onClick = onToggle)
                .padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                fontFamily = FontFamily.Monospace,
                fontWeight = FontWeight.Bold,
                fontSize = 11.5.sp,
                color = palette.textMain
            )
            Icon(
                imageVector = if (expanded) Icons.Rounded.KeyboardArrowUp else Icons.Rounded.KeyboardArrowDown,
                contentDescription = null,
                tint = palette.textMuted
            )
        }
        AnimatedVisibility(visible = expanded) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .padding(bottom = 16.dp)
            ) {
                HorizontalDivider(color = palette.border.copy(alpha = 0.5f), modifier = Modifier.padding(bottom = 12.dp))
                content()
            }
        }
    }
}

@Composable
private fun TimePickerField(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    palette: SecurPalette
) {
    val context = LocalContext.current
    val openPicker = {
        val parts = value.split(":")
        val now = LocalTime.now()
        val initH = parts.getOrNull(0)?.toIntOrNull() ?: now.hour
        val initM = parts.getOrNull(1)?.toIntOrNull() ?: now.minute
        TimePickerDialog(
            context,
            { _, h, m -> onValueChange(String.format(Locale.US, "%02d:%02d", h, m)) },
            initH,
            initM,
            true
        ).show()
    }

    Column(modifier = Modifier.fillMaxWidth()) {
        FieldLabel(label, palette)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(palette.recessed)
                .border(1.dp, palette.border, RoundedCornerShape(14.dp))
                .clickable(onClick = openPicker)
                .padding(start = 13.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = value,
                fontFamily = FontFamily.Monospace,
                fontSize = 15.sp,
                color = palette.textMain
            )
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(palette.cardElevated)
                        .border(1.dp, palette.border, CircleShape)
                        .clickable { onValueChange(currentTime24()) }
                        .padding(horizontal = 9.dp, vertical = 5.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "NOW",
                        fontFamily = FontFamily.Monospace,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 10.sp,
                        color = palette.textMain
                    )
                }
                if (value.isNotEmpty()) {
                    Icon(
                        Icons.Rounded.Close,
                        contentDescription = null,
                        tint = palette.textMuted,
                        modifier = Modifier
                            .size(18.dp)
                            .clickable { onValueChange("") }
                    )
                }
                Icon(Icons.Rounded.AccessTime, null, tint = palette.textMuted, modifier = Modifier.size(18.dp))
            }
        }
    }
}
