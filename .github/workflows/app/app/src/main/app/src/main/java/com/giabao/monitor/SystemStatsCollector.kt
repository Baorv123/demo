package com.giabao.monitor

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.net.Uri
import android.os.BatteryManager
import android.os.Environment
import android.os.StatFs
import android.os.SystemClock
import android.provider.MediaStore
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.util.Locale

data class DeviceStats(
    val cpuText: String,
    val ramText: String,
    val diskText: String,
    val batteryText: String,
    val uptimeText: String
)

object SystemStatsCollector {

    fun collect(context: Context): DeviceStats {
        return DeviceStats(
            cpuText = readCpuUsage(),
            ramText = readRamUsage(context),
            diskText = readDiskUsage(),
            batteryText = readBatteryStatus(context),
            uptimeText = readUptime()
        )
    }

    private fun readCpuUsage(): String {
        return try {
            val s1 = readProcStat() ?: return "N/A"
            SystemClock.sleep(250)
            val s2 = readProcStat() ?: return "N/A"
            val totalDelta = (s2.total - s1.total).coerceAtLeast(1L)
            val idleDelta = (s2.idle - s1.idle).coerceAtLeast(0L)
            val usedPct = ((totalDelta - idleDelta).toDouble() / totalDelta.toDouble() * 100.0)
                .coerceIn(0.0, 100.0)
            String.format(Locale.US, "%.1f%%", usedPct)
        } catch (_: Exception) {
            "N/A"
        }
    }

    private data class CpuTicks(val idle: Long, val total: Long)

    private fun readProcStat(): CpuTicks? {
        val file = File("/proc/stat")
        if (!file.exists() || !file.canRead()) return null
        RandomAccessFile(file, "r").use { raf ->
            val line = raf.readLine() ?: return null
            val parts = line.trim().split(Regex("\\s+"))
            if (parts.size < 5 || parts[0] != "cpu") return null
            val vals = parts.drop(1).mapNotNull { it.toLongOrNull() }
            if (vals.size < 4) return null
            val idle = vals[3] + (vals.getOrNull(4) ?: 0L)
            val total = vals.sum()
            return CpuTicks(idle, total)
        }
    }

    private fun readRamUsage(context: Context): String {
        val am = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val info = ActivityManager.MemoryInfo()
        am.getMemoryInfo(info)
        val totalGb = info.totalMem / (1024.0 * 1024.0 * 1024.0)
        val usedGb = (info.totalMem - info.availMem) / (1024.0 * 1024.0 * 1024.0)
        val pct = if (info.totalMem > 0) {
            (info.totalMem - info.availMem).toDouble() / info.totalMem.toDouble() * 100.0
        } else 0.0
        return String.format(Locale.US, "%.2f/%.2fGB (%.1f%%)", usedGb, totalGb, pct)
    }

    private fun readDiskUsage(): String {
        val stat = StatFs(Environment.getDataDirectory().path)
        val total = stat.totalBytes
        val free = stat.availableBytes
        val used = (total - free).coerceAtLeast(0L)
        val pct = if (total > 0) used.toDouble() / total.toDouble() * 100.0 else 0.0
        return String.format(Locale.US, "%.1f%%", pct)
    }

    private fun readBatteryStatus(context: Context): String {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?: return "Cloud / AC"
        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100)
        val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0)
        val pct = if (level >= 0 && scale > 0) (level * 100) / scale else -1
        return if (plugged != 0) {
            if (pct >= 0) "Cloud / AC ($pct%)" else "Cloud / AC"
        } else {
            if (pct >= 0) "$pct%" else "N/A"
        }
    }

    private fun readUptime(): String {
        val sec = SystemClock.elapsedRealtime() / 1000L
        val hours = sec / 3600L
        val mins = (sec % 3600L) / 60L
        return if (hours > 0) "${hours}h ${mins}m" else "${mins}m"
    }

    fun getLatestImageBytes(context: Context, customUriString: String): ByteArray? {
        if (customUriString.isNotBlank()) {
            val uri = Uri.parse(customUriString)
            context.contentResolver.openInputStream(uri)?.use { input ->
                val out = ByteArrayOutputStream()
                input.copyTo(out)
                return out.toByteArray()
            }
        }
        val projection = arrayOf(MediaStore.Images.Media._ID)
        val sortOrder = "${MediaStore.Images.Media.DATE_ADDED} DESC"
        context.contentResolver.query(
            MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
            projection,
            null,
            null,
            sortOrder
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val id = cursor.getLong(0)
                val uri = Uri.withAppendedPath(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, id.toString())
                context.contentResolver.openInputStream(uri)?.use { input ->
                    val out = ByteArrayOutputStream()
                    input.copyTo(out)
                    return out.toByteArray()
                }
            }
        }
        return null
    }
}
