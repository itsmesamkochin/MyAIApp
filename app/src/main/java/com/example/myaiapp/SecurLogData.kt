package com.example.myaiapp

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

data class Passenger(
    val name: String = "",
    val id: String = "",
    val dest: String = "",
    val type: String = "Pick"
)

data class TripLog(
    val id: Long,
    val escortName: String = "Security Escort",
    val passengers: List<Passenger>,
    val vehNum: String = "",
    val driverName: String = "",
    val timeOut: String = "",
    val timeIn: String = "",
    val date: String = todayString(),
    val timestamp: Long = System.currentTimeMillis()
)

data class EscortProfile(
    val name: String = "Security Escort",
    val id: String = ""
)

enum class AppTheme(val label: String) {
    DARK("DARK"), PAPER("PAPER"), MATRIX("MATRIX")
}

enum class AppSpacing(val label: String, val cardPad: Dp, val fieldGap: Dp) {
    COMPACT("COMPACT", 12.dp, 8.dp),
    NORMAL("NORMAL", 15.dp, 12.dp),
    SPACIOUS("SPACIOUS", 18.dp, 16.dp)
}

data class SecurPalette(
    val bg: Color,
    val orb1: Color,
    val orb2: Color,
    val orb3: Color,
    val card: Color,
    val cardElevated: Color,
    val recessed: Color,
    val dock: Color,
    val modal: Color,
    val border: Color,
    val rimTop: Color,
    val textMain: Color,
    val textMuted: Color,
    val textInverse: Color,
    val ctaBg: Color,
    val segActiveBg: Color,
    val segActiveText: Color,
    val success: Color,
    val successSoft: Color,
    val danger: Color,
    val dangerSoft: Color
)

fun paletteFor(theme: AppTheme): SecurPalette = when (theme) {
    AppTheme.DARK -> SecurPalette(
        bg = Color(0xFF050505),
        orb1 = Color(0x3338BDF8),
        orb2 = Color(0x29818CF8),
        orb3 = Color(0x2222C55E),
        card = Color(0x14FFFFFF),
        cardElevated = Color(0x1FFFFFFF),
        recessed = Color(0x9E040508),
        dock = Color(0xE612141A),
        modal = Color(0xF2101218),
        border = Color(0x24FFFFFF),
        rimTop = Color(0x40FFFFFF),
        textMain = Color(0xFFF5F7FA),
        textMuted = Color(0xFF949BA8),
        textInverse = Color(0xFF07080A),
        ctaBg = Color(0xFFF0F4FA),
        segActiveBg = Color(0xF0FFFFFF),
        segActiveText = Color(0xFF07080A),
        success = Color(0xFF22C55E),
        successSoft = Color(0x2622C55E),
        danger = Color(0xFFF87171),
        dangerSoft = Color(0x22EF4444)
    )
    AppTheme.PAPER -> SecurPalette(
        bg = Color(0xFFE7EBF2),
        orb1 = Color(0x4038BDF8),
        orb2 = Color(0x38A78BFA),
        orb3 = Color(0x3334D399),
        card = Color(0xB8FFFFFF),
        cardElevated = Color(0xE0FFFFFF),
        recessed = Color(0x140F172A),
        dock = Color(0xE6FFFFFF),
        modal = Color(0xF5F8FAFC),
        border = Color(0x220F172A),
        rimTop = Color(0xFFFFFFFF),
        textMain = Color(0xFF0F172A),
        textMuted = Color(0xFF526075),
        textInverse = Color(0xFFFFFFFF),
        ctaBg = Color(0xFF111827),
        segActiveBg = Color(0xFF0F172A),
        segActiveText = Color(0xFFFFFFFF),
        success = Color(0xFF15803D),
        successSoft = Color(0x2015803D),
        danger = Color(0xFFDC2626),
        dangerSoft = Color(0x1ADC2626)
    )
    AppTheme.MATRIX -> SecurPalette(
        bg = Color(0xFF020904),
        orb1 = Color(0x3D22C55E),
        orb2 = Color(0x2E10B981),
        orb3 = Color(0x244ADE80),
        card = Color(0x1722C55E),
        cardElevated = Color(0x2622C55E),
        recessed = Color(0xB8020A04),
        dock = Color(0xE604160A),
        modal = Color(0xF2041409),
        border = Color(0x4022C55E),
        rimTop = Color(0x5C4ADE80),
        textMain = Color(0xFF4ADE80),
        textMuted = Color(0xFF1E9E50),
        textInverse = Color(0xFF020B04),
        ctaBg = Color(0xFF4ADE80),
        segActiveBg = Color(0xFF22C55E),
        segActiveText = Color(0xFF020B04),
        success = Color(0xFF4ADE80),
        successSoft = Color(0x244ADE80),
        danger = Color(0xFFF87171),
        dangerSoft = Color(0x26EF4444)
    )
}

fun currentTime24(): String =
    LocalTime.now().format(DateTimeFormatter.ofPattern("HH:mm", Locale.US))

fun todayString(): String =
    LocalDate.now().format(DateTimeFormatter.ofPattern("dd/MM/yyyy", Locale.US))

class SecurLogStorage(private val context: Context) {
    private val prefs = context.getSharedPreferences("securlog_native_prefs", Context.MODE_PRIVATE)

    fun loadLogs(): List<TripLog> {
        val raw = prefs.getString("logs_json", null) ?: return emptyList()
        return parseLogsArray(JSONArray(raw)).sortedByDescending { it.timestamp }
    }

    fun saveLogs(logs: List<TripLog>) {
        prefs.edit().putString("logs_json", logsToJsonArray(logs).toString()).apply()
    }

    fun loadProfile(): EscortProfile {
        val name = prefs.getString("prof_name", "Security Escort") ?: "Security Escort"
        val id = prefs.getString("prof_id", "") ?: ""
        return EscortProfile(name.ifBlank { "Security Escort" }, id)
    }

    fun saveProfile(profile: EscortProfile) {
        prefs.edit()
            .putString("prof_name", profile.name.ifBlank { "Security Escort" })
            .putString("prof_id", profile.id.trim())
            .apply()
    }

    fun loadTheme(): AppTheme =
        runCatching { AppTheme.valueOf(prefs.getString("theme", "DARK") ?: "DARK") }
            .getOrDefault(AppTheme.DARK)

    fun saveTheme(theme: AppTheme) {
        prefs.edit().putString("theme", theme.name).apply()
    }

    fun loadSpacing(): AppSpacing =
        runCatching { AppSpacing.valueOf(prefs.getString("spacing", "NORMAL") ?: "NORMAL") }
            .getOrDefault(AppSpacing.NORMAL)

    fun saveSpacing(spacing: AppSpacing) {
        prefs.edit().putString("spacing", spacing.name).apply()
    }

    fun exportBackupJson(profile: EscortProfile, logs: List<TripLog>): String {
        val root = JSONObject().apply {
            put("app", "SecurLog")
            put("exportedAt", Instant.now().toString())
            put("profile", JSONObject().apply {
                put("name", profile.name)
                put("id", profile.id)
            })
            put("logs", logsToJsonArray(logs))
        }
        return root.toString(2)
    }

    fun importBackupJson(rawText: String): Pair<List<TripLog>, EscortProfile?> {
        val trimmed = rawText.trim()
        return if (trimmed.startsWith("[")) {
            parseLogsArray(JSONArray(trimmed)).sortedByDescending { it.timestamp } to null
        } else {
            val obj = JSONObject(trimmed)
            val arr = obj.getJSONArray("logs")
            val parsedLogs = parseLogsArray(arr).sortedByDescending { it.timestamp }
            val profObj = obj.optJSONObject("profile")
            val parsedProfile = profObj?.let {
                EscortProfile(
                    name = it.optString("name", "Security Escort").ifBlank { "Security Escort" },
                    id = it.optString("id", "")
                )
            }
            parsedLogs to parsedProfile
        }
    }

    fun saveWallpaperFromUri(uri: Uri): Bitmap? {
        return runCatching {
            val bytes = context.contentResolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            var sample = 1
            while (bounds.outWidth / sample > 1280 || bounds.outHeight / sample > 1280) {
                sample *= 2
            }
            val opts = BitmapFactory.Options().apply { inSampleSize = sample }
            val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts) ?: return null
            val file = File(context.filesDir, "wallpaper.jpg")
            FileOutputStream(file).use { out ->
                bmp.compress(Bitmap.CompressFormat.JPEG, 78, out)
            }
            bmp
        }.getOrNull()
    }

    fun loadWallpaper(): Bitmap? {
        val file = File(context.filesDir, "wallpaper.jpg")
        return if (file.exists()) BitmapFactory.decodeFile(file.absolutePath) else null
    }

    fun clearWallpaper() {
        File(context.filesDir, "wallpaper.jpg").delete()
    }

    private fun logsToJsonArray(logs: List<TripLog>): JSONArray {
        val arr = JSONArray()
        logs.forEach { log ->
            val paxArr = JSONArray()
            log.passengers.forEach { p ->
                paxArr.put(JSONObject().apply {
                    put("name", p.name)
                    put("id", p.id)
                    put("dest", p.dest)
                    put("type", p.type)
                })
            }
            arr.put(JSONObject().apply {
                put("id", log.id)
                put("escortName", log.escortName)
                put("passengers", paxArr)
                put("vehNum", log.vehNum)
                put("driverName", log.driverName)
                put("timeOut", log.timeOut)
                put("timeIn", log.timeIn)
                put("date", log.date)
                put("timestamp", log.timestamp)
            })
        }
        return arr
    }

    private fun parseLogsArray(arr: JSONArray): List<TripLog> {
        val result = mutableListOf<TripLog>()
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val paxArr = o.optJSONArray("passengers")
            val paxList = mutableListOf<Passenger>()
            if (paxArr != null && paxArr.length() > 0) {
                for (j in 0 until paxArr.length()) {
                    val p = paxArr.optJSONObject(j) ?: continue
                    paxList.add(
                        Passenger(
                            name = p.optString("name", if (j == 0) "Primary Passenger" else "Additional Passenger"),
                            id = p.optString("id", ""),
                            dest = p.optString("dest", ""),
                            type = if (p.optString("type") == "Drop") "Drop" else "Pick"
                        )
                    )
                }
            } else {
                paxList.add(Passenger(name = "Primary Passenger"))
            }
            val ts = o.optLong("timestamp", System.currentTimeMillis() - i)
            val id = o.optLong("id", ts)
            result.add(
                TripLog(
                    id = id,
                    escortName = o.optString("escortName", "Security Escort"),
                    passengers = paxList,
                    vehNum = o.optString("vehNum", ""),
                    driverName = o.optString("driverName", ""),
                    timeOut = o.optString("timeOut", ""),
                    timeIn = o.optString("timeIn", ""),
                    date = o.optString("date", todayString()),
                    timestamp = ts
                )
            )
        }
        return result
    }
}
