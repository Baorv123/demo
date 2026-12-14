package com.giabao.monitor

import android.Manifest
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Send
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {

    companion object {
        const val DEFAULT_WH1 =
            "https://discord.com/api/webhooks/1474281754347962489/2FYadqEM3fcR8nLjs0IRzdPjk2VkCrvFamjASsqVd5dVFxzjsMrZLHSWdKAzXe3k6Gkh"
        const val DEFAULT_WH2 =
            "https://discord.com/api/webhooks/1474232008564670585/DtHyoivaF34AjPG7vSnT5qABYNxMJVqPgir_72ZzmVfpmQZz9645nTLVlBzI7n5c3bit"
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val permissionLauncher = registerForActivityResult(
                ActivityResultContracts.RequestMultiplePermissions()
            ) {}
            permissionLauncher.launch(
                arrayOf(
                    Manifest.permission.POST_NOTIFICATIONS,
                    Manifest.permission.READ_MEDIA_IMAGES
                )
            )
        }

        setContent {
            val darkScheme = darkColorScheme(
                primary = Color(0xFF5865F2),
                surface = Color(0xFF12141A),
                background = Color(0xFF0B0D12),
                onSurface = Color(0xFFF3F4F6)
            )
            MaterialTheme(colorScheme = darkScheme) {
                GiaBaoScreen()
            }
        }
    }
}

@Composable
fun GiaBaoScreen() {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("giabao_prefs", Context.MODE_PRIVATE) }

    var wh1Url by remember { mutableStateOf(prefs.getString("wh1_url", MainActivity.DEFAULT_WH1) ?: MainActivity.DEFAULT_WH1) }
    var wh2Url by remember { mutableStateOf(prefs.getString("wh2_url", MainActivity.DEFAULT_WH2) ?: MainActivity.DEFAULT_WH2) }
    var useWh1 by remember { mutableStateOf(prefs.getBoolean("use_wh1", true)) }
    var useWh2 by remember { mutableStateOf(prefs.getBoolean("use_wh2", true)) }
    var secondsInput by remember { mutableStateOf(prefs.getInt("interval_sec", 60).toString()) }
    var profileName by remember { mutableStateOf(prefs.getString("profile_name", "Kaitou") ?: "Kaitou") }
    var imageUri by remember { mutableStateOf(prefs.getString("image_uri", "") ?: "") }
    var isRunning by remember { mutableStateOf(false) }
    var statusText by remember { mutableStateOf(prefs.getString("last_status", "Sẵn sàng") ?: "Sẵn sàng") }

    val imagePicker = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        if (uri != null) {
            imageUri = uri.toString()
            prefs.edit().putString("image_uri", imageUri).apply()
        }
    }

    fun saveSettings() {
        val sec = secondsInput.toIntOrNull()?.coerceAtLeast(5) ?: 60
        secondsInput = sec.toString()
        prefs.edit()
            .putString("wh1_url", wh1Url.trim())
            .putString("wh2_url", wh2Url.trim())
            .putBoolean("use_wh1", useWh1)
            .putBoolean("use_wh2", useWh2)
            .putInt("interval_sec", sec)
            .putString("profile_name", profileName.trim().ifEmpty { "Kaitou" })
            .putString("image_uri", imageUri)
            .apply()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Text(
            text = "Gia Bảo — ${profileName.ifBlank { "Kaitou" }}",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold,
            color = Color.White
        )
        Text(
            text = "Gửi ảnh & thông số hệ thống định kỳ lên Discord Webhook",
            style = MaterialTheme.typography.bodyMedium,
            color = Color(0xFF9CA3AF)
        )

        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = useWh1, onCheckedChange = { useWh1 = it })
                    OutlinedTextField(
                        value = wh1Url,
                        onValueChange = { wh1Url = it },
                        label = { Text("Webhook 1 URL") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(checked = useWh2, onCheckedChange = { useWh2 = it })
                    OutlinedTextField(
                        value = wh2Url,
                        onValueChange = { wh2Url = it },
                        label = { Text("Webhook 2 URL") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
        }

        Card(
            shape = RoundedCornerShape(14.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = profileName,
                    onValueChange = { profileName = it },
                    label = { Text("Tên hiển thị (vd: Kaitou)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = secondsInput,
                    onValueChange = { secondsInput = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Chu kỳ gửi (giây)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedButton(
                    onClick = { imagePicker.launch("image/*") },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Default.Image, contentDescription = null)
                    Spacer(Modifier.width(8.dp))
                    Text(if (imageUri.isBlank()) "Chọn ảnh mẫu (mặc định lấy ảnh mới nhất)" else "Đã chọn ảnh riêng (Đổi ảnh)")
                }
            }
        }

        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
            Button(
                onClick = {
                    saveSettings()
                    val intent = Intent(context, WebhookForegroundService::class.java)
                    ContextCompat.startForegroundService(context, intent)
                    isRunning = true
                    statusText = "Đang chạy mỗi ${secondsInput}s..."
                },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Bắt đầu")
            }

            OutlinedButton(
                onClick = {
                    context.stopService(Intent(context, WebhookForegroundService::class.java))
                    isRunning = false
                    statusText = "Đã dừng"
                },
                modifier = Modifier.weight(1f)
            ) {
                Icon(Icons.Default.Stop, contentDescription = null)
                Spacer(Modifier.width(6.dp))
                Text("Dừng")
            }
        }

        OutlinedButton(
            onClick = {
                saveSettings()
                val intent = Intent(context, WebhookForegroundService::class.java).apply {
                    putExtra("EXTRA_RUN_ONCE", true)
                }
                ContextCompat.startForegroundService(context, intent)
                statusText = "Đang gửi test 1 lần..."
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Icon(Icons.Default.Send, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Gửi test ngay")
        }

        Text(
            text = "Trạng thái: $statusText",
            style = MaterialTheme.typography.bodySmall,
            color = if (isRunning) Color(0xFF34D399) else Color(0xFFD1D5DB)
        )
    }
}
