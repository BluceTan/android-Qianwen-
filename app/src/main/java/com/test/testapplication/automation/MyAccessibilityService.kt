package com.test.testapplication.automation

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Path
import android.graphics.Rect
import android.os.Bundle
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityNodeInfo
import kotlinx.coroutines.flow.MutableStateFlow
import kotlin.concurrent.thread

/**
 * 无障碍服务：监控前台应用。
 * 检测到目标 App（如通义千问）时显示悬浮按钮；
 * 点击后把预设提示词拼到输入框文本前面，再自动点击发送。
 *
 * 对应 AutoX.js 脚本里的 currentPackage() 监测 + inputBox.setText() + sendBtn.click()。
 */
class MyAccessibilityService : AccessibilityService() {

    companion object {
        const val DEFAULT_PRESET = "请使用一句话表达 不要用豆包的油腻语气 多用颜文字和emoji："

        /** 当前服务实例（供悬浮按钮点击时调用） */
        @Volatile
        var instance: MyAccessibilityService? = null
            private set

        /** 服务是否已连接 */
        val isRunning = MutableStateFlow(false)

        /** 当前是否处于目标 App 内 */
        val isInTargetApp = MutableStateFlow(false)

        /** 目标包名关键词，逗号分隔，可在控制页修改 */
        val targetKeywords = MutableStateFlow("tongyi,qianwen,alibaba")

        /** 预设提示词，可在控制页修改 */
        val presetPrompt = MutableStateFlow(DEFAULT_PRESET)

        /** 讯飞 SparkChain 三密钥，可在控制页修改 */
        val sparkAppId = MutableStateFlow("")
        val sparkApiKey = MutableStateFlow("")
        val sparkApiSecret = MutableStateFlow("")

        /** 最新日志，控制页展示 */
        val lastLog = MutableStateFlow("等待启动…")

        fun log(msg: String) {
            lastLog.value = msg
            Log.d("QianWenBot", msg)
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        isRunning.value = true
        log("✅ 无障碍服务已连接，等待进入目标 App…")
        OverlayManager.ensureCreated(applicationContext)
        OverlayManager.setVisible(false)
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event ?: return
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                val pkg = event.packageName?.toString() ?: return
                val hit = targetKeywords.value
                    .split(',')
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .any { pkg.contains(it, ignoreCase = true) }
                if (hit != isInTargetApp.value) {
                    isInTargetApp.value = hit
                    OverlayManager.setVisible(hit)
                    log(if (hit) "✅ 检测到目标应用 $pkg，悬浮按钮已显示" else "💤 已离开目标应用，悬浮按钮已隐藏")
                }
            }
        }
    }

    override fun onInterrupt() {
        log("⚠️ 无障碍服务被中断")
    }

    override fun onDestroy() {
        isRunning.value = false
        isInTargetApp.value = false
        instance = null
        OverlayManager.destroy()
        super.onDestroy()
    }

    /** 悬浮按钮点击入口：读输入框文本 → 拼接预设提示词 → 写回 → 自动发送 */
    fun handleSend() {
        thread(name = "qianwen-send") {
            try {
                log("⚡ 开始处理输入框文本…")
                val root = rootInActiveWindow
                if (root == null) {
                    log("❌ 未获取到当前窗口内容（请确认无障碍服务已开启）")
                    return@thread
                }

                val input = findEditableInput(root)
                if (input == null) {
                    log("❌ 未检测到输入框")
                    return@thread
                }

                val userText = input.text?.toString()?.trim().orEmpty()
                if (userText.isEmpty() || userText == "输入内容" || userText.contains("发送消息")) {
                    log("⚠️ 请先在输入框里打字")
                    return@thread
                }

                val finalText = presetPrompt.value + userText
                setNodeText(input, finalText)
                log("📝 已填入：$finalText")
                Thread.sleep(300)

                sendWith(root, input)
            } catch (e: Exception) {
                log("❌ 异常：${e.message}")
            }
        }
    }

    /** 语音识别结果入口：把识别文字写进输入框并发送 */
    fun handleVoiceSend(voiceText: String) {
        thread(name = "qianwen-voice-send") {
            try {
                val root = rootInActiveWindow
                if (root == null) {
                    log("❌ 未获取到当前窗口内容")
                    return@thread
                }
                val input = findEditableInput(root)
                if (input == null) {
                    log("❌ 未检测到输入框")
                    return@thread
                }
                val finalText = presetPrompt.value + voiceText
                setNodeText(input, finalText)
                log("🎤 已填入语音：$finalText")
                Thread.sleep(300)
                sendWith(root, input)
            } catch (e: Exception) {
                log("❌ 语音发送异常：${e.message}")
            }
        }
    }

    /** 公共发送逻辑：找发送按钮点击，找不到就坐标兜底 */
    private fun sendWith(root: AccessibilityNodeInfo, input: AccessibilityNodeInfo) {
        val sendBtn = findSendButton(root)
        when {
            sendBtn != null && sendBtn.isClickable -> {
                sendBtn.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                log("✅ 已通过控件点击发送")
            }
            sendBtn != null -> {
                clickAncestor(sendBtn)
                log("✅ 发送按钮不可点，已点击其父控件")
            }
            else -> {
                tapRightOf(input)
                log("✅ 未找到发送按钮，已用坐标兜底点击")
            }
        }
    }

    // ---------------- 控件查找与操作 ----------------

    /** 查找可输入的 EditText，优先返回当前聚焦的那个 */
    private fun findEditableInput(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        var first: AccessibilityNodeInfo? = null
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            val cn = node.className?.toString().orEmpty()
            if (cn.contains("EditText") && node.isEditable && node.isEnabled) {
                if (node.isFocused) return node
                if (first == null) first = node
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return first
    }

    /** 查找文本/描述包含"发送"的可点击控件（跳过输入框本身） */
    private fun findSendButton(root: AccessibilityNodeInfo): AccessibilityNodeInfo? {
        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        while (queue.isNotEmpty()) {
            val node = queue.removeFirst()
            if (!node.isEditable) {
                val text = node.text?.toString().orEmpty()
                val desc = node.contentDescription?.toString().orEmpty()
                if (text.contains("发送") || desc.contains("发送")) {
                    return node
                }
            }
            for (i in 0 until node.childCount) {
                node.getChild(i)?.let { queue.add(it) }
            }
        }
        return null
    }

    /** 写文本：优先 ACTION_SET_TEXT，失败则剪贴板 + ACTION_PASTE 兜底 */
    private fun setNodeText(node: AccessibilityNodeInfo, text: String): Boolean {
        val args = Bundle().apply {
            putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text)
        }
        if (node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args)) return true
        return try {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("qianwen", text))
            node.performAction(AccessibilityNodeInfo.ACTION_PASTE)
        } catch (e: Exception) {
            log("❌ 写入文本失败：${e.message}")
            false
        }
    }

    /** 向上找可点击的父控件并点击 */
    private fun clickAncestor(node: AccessibilityNodeInfo) {
        var parent = node.parent
        var guard = 0
        while (parent != null && guard++ < 10) {
            if (parent.isClickable) {
                parent.performAction(AccessibilityNodeInfo.ACTION_CLICK)
                return
            }
            parent = parent.parent
        }
    }

    /** 坐标兜底：点输入框右侧，或屏幕右下角 */
    private fun tapRightOf(input: AccessibilityNodeInfo) {
        val bounds = Rect()
        input.getBoundsInScreen(bounds)
        val width = resources.displayMetrics.widthPixels
        val height = resources.displayMetrics.heightPixels
        val x = if (bounds.right + 65 < width) (bounds.right + 65).toFloat() else (width - 80).toFloat()
        val y = if (bounds.centerY() in 0 until height) bounds.centerY().toFloat() else (height - 80).toFloat()
        dispatchTap(x, y)
    }

    private fun dispatchTap(x: Float, y: Float) {
        val path = Path().apply {
            moveTo(x, y)
            lineTo(x + 0.1f, y) // stroke 长度必须 > 0
        }
        val stroke = GestureDescription.StrokeDescription(path, 0, 80)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        dispatchGesture(gesture, null, null)
    }
}
