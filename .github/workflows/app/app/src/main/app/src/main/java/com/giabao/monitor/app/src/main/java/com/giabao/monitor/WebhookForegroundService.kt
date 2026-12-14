package com.giabao.monitor

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

class WebhookForegroundService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var loopJob: Job? = null
    private val httpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        createChannel()
        startForeground(1001, buildNotification("Gia Bảo đang chạy gửi định kỳ..."))

        val prefs = getSharedPreferences("giabao_prefs", Context.MODE_PRIVATE)
        val runOnce = intent?.getBooleanExtra("EXTRA_RUN_ONCE", false) == true

        loopJob?.cancel()
        loopJob = serviceScope.launch {
            val intervalSec = prefs.getInt("interval_sec", 60).coerceAtLeast(5)
            do {
                sendSnapshotOnce(prefs)
                if (runOnce) break
                delay(intervalSec * 1000L)
            } while (isActive)

            if (runOnce) {
                stopSelf()
            }
        }
        return START_STICKY
    }

    private fun sendSnapshotOnce(prefs: android.content.SharedPreferences) {
        val profileName = prefs.getString("profile_name", "Kaitou")?.trim().orEmpty().ifEmpty { "Kaitou" }
        val useWh1 = prefs.getBoolean("use_wh1", true)
        val useWh2 = prefs.getBoolean("use_wh2", true)
        val wh1 = prefs.getString("wh1_url", MainActivity.DEFAULT_WH1).orEmpty().trim()
        val wh2 = prefs.getString("wh2_url", MainActivity.DEFAULT_WH2).orEmpty().trim()
        val imageUri = prefs.getString("image_uri", "").orEmpty()

        val targets = buildList {
            if (useWh1 && wh1.startsWith("http")) add(wh1)
            if (useWh2 && wh2.startsWith("http")) add(wh2)
        }
        if (targets.isEmpty()) return

        val stats = SystemStatsCollector.collect(this)
        val imageBytes = SystemStatsCollector.getLatestImageBytes(this, imageUri)

        val payloadJson = buildDiscordPayload(
            brandName = "Gia Bảo",
            profileName = profileName,
            stats = stats,
            hasImage = imageBytes != null && imageBytes.isNotEmpty()
        )

        targets.forEach { url ->
            try {
                val multipartBuilder = MultipartBody.Builder()
                    .setType(MultipartBody.FORM)
                    .addFormDataPart("payload_json", payloadJson)

                if (imageBytes != null && imageBytes.isNotEmpty()) {
                    multipartBuilder.addFormDataPart(
                        "files[0]",
                        "snapshot.jpg",
                        imageBytes.toRequestBody("image/jpeg".toMediaType())
                    )
                }

                val request = Request.Builder()
                    .url(url)
                    .post(multipartBuilder.build())
                    .build()

                httpClient.newCall(request).execute().use { resp ->
                    prefs.edit()
                        .putString("last_status", "HTTP ${resp.code} • Gia Bảo — $profileName")
                        .apply()
                }
            } catch (e: Exception) {
                prefs.edit()
                    .putString("last_status", "Lỗi gửi: ${e.message ?: "Network"}")
                    .apply()
            }
        }
    }

    private fun buildDiscordPayload(
        brandName: String,
        profileName: String,
        stats: DeviceStats,
        hasImage: Boolean
    ): String {
        val title = "$brandName — $profileName"
        val fields = JSONArray().apply {
            put(fieldObj("💻 CPU", stats.cpuText))
            put(fieldObj("🧠 RAM", stats.ramText))
            put(fieldObj("💾 Disk", stats.diskText))
            put(fieldObj("🔋 Pin", stats.batteryText))
            put(fieldObj("⏱️ Uptime", stats.uptimeText))
        }

        val embed = JSONObject().apply {
            put("title", title)
            put("color", 3447003)
            put("fields", fields)
            if (hasImage) {
                put("image", JSONObject().put("url", "attachment://snapshot.jpg"))
            }
            put("footer", JSONObject().put("text", "$brandName • $profileName"))
        }

        return JSONObject().apply {
            put("username", brandName)
            put("embeds", JSONArray().put(embed))
        }.toString()
    }

    private fun fieldObj(name: String, value: String): JSONObject {
        return JSONObject().apply {
            put("name", name)
            put("value", "```\n$value\n```")
            put("inline", false)
        }
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                "giabao_channel",
                "Gia Bảo Webhook Service",
                NotificationManager.IMPORTANCE_LOW
            )
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(text: String): Notification {
        return NotificationCompat.Builder(this, "giabao_channel")
            .setContentTitle("Gia Bảo Monitor")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_menu_upload)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        loopJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }
}
