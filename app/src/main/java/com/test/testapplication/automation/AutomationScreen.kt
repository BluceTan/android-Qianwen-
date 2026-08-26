package com.test.testapplication.automation

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.Button
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.delay

/** 设置持久化（SharedPreferences） */
object BotPrefs {
    private const val NAME = "qianwen_bot"

    fun load(context: Context) {
        val sp = context.getSharedPreferences(NAME, Context.MODE_PRIVATE)
        MyAccessibilityService.presetPrompt.value =
            sp.getString("preset", MyAccessibilityService.DEFAULT_PRESET)
                ?: MyAccessibilityService.DEFAULT_PRESET
        MyAccessibilityService.targetKeywords.value =
            sp.getString("keywords", "tongyi,qianwen,alibaba") ?: "tongyi,qianwen,alibaba"

        val fileKeys = readSparkKeys(context)
        MyAccessibilityService.sparkAppId.value =
            sp.getString("spark_app_id", null) ?: fileKeys?.first ?: ""
        MyAccessibilityService.sparkApiKey.value =
            sp.getString("spark_api_key", null) ?: fileKeys?.second ?: ""
        MyAccessibilityService.sparkApiSecret.value =
            sp.getString("spark_api_secret", null) ?: fileKeys?.third ?: ""
    }

    /** 从 assets/spark_keys.properties 读取讯飞密钥；文件已 .gitignore，不会入库 */
    private fun readSparkKeys(context: Context): Triple<String, String, String>? {
        return try {
            val props = java.util.Properties()
            context.assets.open("spark_keys.properties").use { props.load(it) }
            val appId = props.getProperty("spark.appId", "").trim()
            val apiKey = props.getProperty("spark.apiKey", "").trim()
            val apiSecret = props.getProperty("spark.apiSecret", "").trim()
            if (appId.isBlank() || apiKey.isBlank() || apiSecret.isBlank()) null
            else Triple(appId, apiKey, apiSecret)
        } catch (e: Exception) {
            null
        }
    }

    fun save(context: Context) {
        context.getSharedPreferences(NAME, Context.MODE_PRIVATE).edit()
            .putString("preset", MyAccessibilityService.presetPrompt.value)
            .putString("keywords", MyAccessibilityService.targetKeywords.value)
            .putString("spark_app_id", MyAccessibilityService.sparkAppId.value)
            .putString("spark_api_key", MyAccessibilityService.sparkApiKey.value)
            .putString("spark_api_secret", MyAccessibilityService.sparkApiSecret.value)
            .apply()
    }
}

/** 千问智发控制界面：权限状态、预设提示词、目标应用、实时日志 */
@Composable
fun AutomationScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val isRunning by MyAccessibilityService.isRunning.collectAsState()
    val isInTarget by MyAccessibilityService.isInTargetApp.collectAsState()
    val log by MyAccessibilityService.lastLog.collectAsState()
    val preset by MyAccessibilityService.presetPrompt.collectAsState()
    val keywords by MyAccessibilityService.targetKeywords.collectAsState()
    var canOverlay by remember { mutableStateOf(OverlayManager.canDraw(context)) }
    var micGranted by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val micLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        micGranted = granted
    }
    val voiceLogs = remember { mutableStateListOf<String>() }
    var voiceResult by remember { mutableStateOf("") }
    var voiceTesting by remember { mutableStateOf(false) }
    var voiceError by remember { mutableStateOf<String?>(null) }

    fun initSparkChain() {
        val appId = MyAccessibilityService.sparkAppId.value
        val apiKey = MyAccessibilityService.sparkApiKey.value
        val apiSecret = MyAccessibilityService.sparkApiSecret.value
        if (appId.isBlank() || apiKey.isBlank() || apiSecret.isBlank()) return
        IatRecognizer.ensureInit(context.applicationContext, appId, apiKey, apiSecret)
        if (!IatRecognizer.isReady) {
            voiceError = "讯飞 SparkChain 初始化失败，请检查密钥或网络"
        }
    }

    fun toggleVoiceTest() {
        if (voiceTesting) {
            IatRecognizer.stop()
            voiceTesting = false
            voiceLogs.add("⏹ 已停止测试")
            return
        }
        if (!micGranted) {
            voiceError = "请先授权麦克风权限"
            return
        }
        val appId = MyAccessibilityService.sparkAppId.value
        val apiKey = MyAccessibilityService.sparkApiKey.value
        val apiSecret = MyAccessibilityService.sparkApiSecret.value
        if (appId.isBlank() || apiKey.isBlank() || apiSecret.isBlank()) {
            voiceError = "未读取到讯飞密钥，请检查 app/src/main/assets/spark_keys.properties"
            return
        }
        voiceLogs.clear()
        voiceResult = ""
        IatRecognizer.ensureInit(context.applicationContext, appId, apiKey, apiSecret)
        if (!IatRecognizer.isReady) {
            voiceError = "讯飞 SparkChain 初始化失败，请检查密钥或网络"
            return
        }
        IatRecognizer.onStatus = { msg -> voiceLogs.add(msg) }
        IatRecognizer.onResult = { text ->
            voiceResult = text
            voiceTesting = false
            voiceLogs.add("✅ 测试完成：$text")
        }
        IatRecognizer.onError = { msg -> voiceError = msg }
        voiceLogs.add("✅ SparkChain 已就绪")
        voiceTesting = IatRecognizer.start()
        if (!voiceTesting) {
            voiceError = "听写会话启动失败"
        }
    }
    // 它是 Compose 的副作用 API，用来启动一个协程
    LaunchedEffect(Unit) {
        BotPrefs.load(context.applicationContext)
        initSparkChain()
        while (true) {
            canOverlay = OverlayManager.canDraw(context)
            if (canOverlay) {
                OverlayManager.ensureCreated(context.applicationContext)
            }
            micGranted = ContextCompat.checkSelfPermission(
                context, Manifest.permission.RECORD_AUDIO
            ) == PackageManager.PERMISSION_GRANTED
            delay(1500)
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(16.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextButton(onClick = onBack) { Text("← 返回") }
            Text("千问智发 · 悬浮窗自动化", style = MaterialTheme.typography.titleLarge)
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Text("使用步骤", style = MaterialTheme.typography.titleSmall)
                Text(
                    "1) 开启「无障碍服务」；2) 允许「悬浮窗权限」；" +
                        "3) 打开通义千问并在输入框打好字；" +
                        "4) 点右侧紫色悬浮按钮，自动拼接提示词并发送；" +
                        "5) 语音输入：授权麦克风，点悬浮窗 🎤 说话，识别文字自动填入并发送（密钥从本地文件读取，需联网）。",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        PermissionRow(
            title = "无障碍服务",
            ok = isRunning,
            detail = if (isRunning) "已连接，正在监控前台应用" else "未开启：点击去开启，并打开「千问智发助手」",
            actionText = if (isRunning) "已开启" else "去开启",
            onAction = {
                context.startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
            }
        )

        PermissionRow(
            title = "悬浮窗权限",
            ok = canOverlay,
            detail = if (canOverlay) "已授权，可在其他应用上层显示按钮" else "未授权：点击去授权",
            actionText = if (canOverlay) "已授权" else "去授权",
            onAction = {
                context.startActivity(
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:${context.packageName}")
                    )
                )
            }
        )

        PermissionRow(
            title = "麦克风权限（讯飞语音）",
            ok = micGranted,
            detail = if (micGranted) "已授权，可进行语音听写" else "未授权：点击去授权，用于讯飞听写",
            actionText = if (micGranted) "已授权" else "去授权",
            onAction = {
                micLauncher.launch(Manifest.permission.RECORD_AUDIO)
            }
        )

        OutlinedTextField(
            value = preset,
            onValueChange = {
                MyAccessibilityService.presetPrompt.value = it
                BotPrefs.save(context.applicationContext)
            },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("预设提示词（拼在输入框文字前面）") },
            minLines = 2,
            maxLines = 4
        )

        OutlinedTextField(
            value = keywords,
            onValueChange = {
                MyAccessibilityService.targetKeywords.value = it
                BotPrefs.save(context.applicationContext)
            },
            modifier = Modifier.fillMaxWidth(),
            label = { Text("目标应用包名关键词（逗号分隔）") },
            supportingText = { Text("默认匹配通义千问：tongyi, qianwen, alibaba") },
            singleLine = true
        )

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("实时状态", style = MaterialTheme.typography.titleSmall)
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier
                            .size(10.dp)
                            .background(
                                if (isInTarget) Color(0xFF2ECC71) else Color(0xFF95A5A6),
                                CircleShape
                            )
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (isInTarget) "正在目标 App 内，悬浮按钮已显示"
                        else "不在目标 App 内，悬浮按钮已隐藏",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
                HorizontalDivider()
                Text("最新日志", style = MaterialTheme.typography.titleSmall)
                Surface(
                    modifier = Modifier.fillMaxWidth(),
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        text = log.ifEmpty { "（暂无）" },
                        modifier = Modifier.padding(10.dp),
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = FontFamily.Monospace
                    )
                }
            }
        }

        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                Modifier.padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text("语音听写测试", style = MaterialTheme.typography.titleSmall)
                Text(
                    "不依赖悬浮窗和目标 App，直接验证讯飞听写链路",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Button(
                    onClick = { toggleVoiceTest() },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (voiceTesting) "停止测试" else "开始听写测试")
                }
                if (voiceResult.isNotBlank()) {
                    Text(
                        "识别结果：$voiceResult",
                        style = MaterialTheme.typography.bodyMedium,
                        color = Color(0xFF2ECC71)
                    )
                }
                if (voiceLogs.isNotEmpty()) {
                    HorizontalDivider()
                    voiceLogs.takeLast(8).forEach { line ->
                        Text(
                            line,
                            style = MaterialTheme.typography.bodySmall,
                            fontFamily = FontFamily.Monospace
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(8.dp))
    }

    voiceError?.let { message ->
        AlertDialog(
            onDismissRequest = { voiceError = null },
            title = { Text("提示") },
            text = { Text(message) },
            confirmButton = {
                TextButton(onClick = { voiceError = null }) { Text("知道了") }
            }
        )
    }
}

@Composable
private fun PermissionRow(
    title: String,
    ok: Boolean,
    detail: String,
    actionText: String,
    onAction: () -> Unit
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(10.dp)
                    .background(if (ok) Color(0xFF2ECC71) else Color(0xFFE74C3C), CircleShape)
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(
                    detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(onClick = onAction, enabled = !ok) { Text(actionText) }
        }
    }
}
