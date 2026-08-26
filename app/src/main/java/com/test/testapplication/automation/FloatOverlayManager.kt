package com.test.testapplication.automation

import android.content.Context
import android.graphics.PixelFormat
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/**
 * 悬浮窗管理：在屏幕右侧创建一个 Compose 按钮。
 * 对应 AutoX.js 脚本里的 floaty.window。
 */
object OverlayManager {
    private var windowManager: WindowManager? = null
    private var overlayView: ComposeView? = null
    private var created = false

    private val mainHandler = Handler(Looper.getMainLooper())

    /** 悬浮窗权限（SYSTEM_ALERT_WINDOW）是否已授予 */
    fun canDraw(context: Context): Boolean = Settings.canDrawOverlays(context)

    /** 创建悬浮按钮（权限未授予时不创建） */
    fun ensureCreated(context: Context) {
        if (created) return
        if (!canDraw(context)) return
        created = true

        windowManager = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val composeView = ComposeView(context).apply {
            setContent {
                MaterialTheme {
                    FloatingSendButton()
                }
            }
        }

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            @Suppress("DEPRECATION")
            WindowManager.LayoutParams.TYPE_PHONE
        }
        val params = WindowManager.LayoutParams(
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.WRAP_CONTENT,
            type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,
            PixelFormat.TRANSLUCENT
        ).apply {
            gravity = Gravity.RIGHT or Gravity.CENTER_VERTICAL
            x = 12
            y = 0
        }

        windowManager?.addView(composeView, params)
        composeView.visibility = View.GONE // 初始隐藏，进入目标 App 才显示
        overlayView = composeView
    }

    /** 显示 / 隐藏悬浮按钮（必须在主线程调用，内部已切） */
    fun setVisible(visible: Boolean) {
        val view = overlayView ?: return
        mainHandler.post {
            view.visibility = if (visible) View.VISIBLE else View.GONE
        }
    }

    /** 服务销毁时移除悬浮窗 */
    fun destroy() {
        mainHandler.post {
            overlayView?.let { view ->
                try {
                    windowManager?.removeView(view)
                } catch (_: Exception) {
                }
            }
            overlayView = null
            windowManager = null
            created = false
        }
    }
}

/** 悬浮按钮本体：千问智发（拼接发送） + 语音输入（讯飞听写） */
@Composable
private fun FloatingSendButton() {
    val inTarget by MyAccessibilityService.isInTargetApp.collectAsState()
    Column(
        modifier = Modifier.padding(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Button(
            onClick = { MyAccessibilityService.instance?.handleSend() },
            colors = ButtonDefaults.buttonColors(
                containerColor = if (inTarget) Color(0xFF6C5CE7) else Color(0xFF95A5A6)
            ),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Text("千问智发", fontSize = 13.sp)
        }
        Spacer(Modifier.height(6.dp))
        OutlinedButton(
            onClick = { startVoiceInput() },
            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color(0xFF2ECC71)),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Text("🎤 语音", fontSize = 12.sp)
        }
    }
}

/** 语音输入：初始化讯飞 → 开始听写 → 结果写进输入框并发送 */
private fun startVoiceInput() {
    val service = MyAccessibilityService.instance
    if (service == null) {
        MyAccessibilityService.log("❌ 无障碍服务未连接")
        return
    }
    val appId = MyAccessibilityService.sparkAppId.value
    val apiKey = MyAccessibilityService.sparkApiKey.value
    val apiSecret = MyAccessibilityService.sparkApiSecret.value
    if (appId.isBlank() || apiKey.isBlank() || apiSecret.isBlank()) {
        MyAccessibilityService.log("⚠️ 请先在控制页填好讯飞三个密钥（AppID / APIKey / APISecret）")
        return
    }
    IatRecognizer.onStatus = { msg -> MyAccessibilityService.log(msg) }
    IatRecognizer.onError = { msg -> MyAccessibilityService.log(msg) }
    IatRecognizer.onResult = { text ->
        MyAccessibilityService.log("🎤 识别结果：$text")
        MyAccessibilityService.instance?.handleVoiceSend(text)
    }
    IatRecognizer.ensureInit(service.applicationContext, appId, apiKey, apiSecret)
    IatRecognizer.start()
}
