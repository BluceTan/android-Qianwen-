package com.test.testapplication.automation

import android.content.Context
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import com.iflytek.sparkchain.core.SparkChain
import com.iflytek.sparkchain.core.SparkChainConfig
import com.iflytek.sparkchain.core.asr.ASR
import com.iflytek.sparkchain.core.asr.AsrCallbacks
import kotlin.concurrent.thread

/**
 * 讯飞 SparkChain 语音听写（在线）封装。
 *
 * 基于 SparkChain Android SDK 2.1.3 官方 Demo（ai.asr.asrActivity）的真实 API：
 * - 初始化：SparkChainConfig.builder().appID().apiKey().apiSecret() + SparkChain.getInst().init()
 * - 听写：new ASR() → language/domain/accent/vinfo/dwa 配置 → start(tag) → write(1280字节PCM) → stop(false)
 * - 回调：AsrCallbacks 需要实现 onResult / onError / onBeginOfSpeech / onEndOfSpeech 四个方法
 *
 * 需要：SparkChain.aar + AppID/APIKey/APISecret 三个密钥 + 麦克风权限 + 网络。
 */
object IatRecognizer {
    private var initialized = false
    private var asr: ASR? = null
    private var recording = false
    private var recordThread: Thread? = null

    /** 识别完成后的文字回调 */
    var onResult: ((String) -> Unit)? = null

    /** 状态/错误回调 */
    var onStatus: ((String) -> Unit)? = null

    /** 出错回调（供 UI 弹窗提示） */
    var onError: ((String) -> Unit)? = null

    val isReady: Boolean
        get() = initialized

    /** 用三个密钥初始化 SparkChain（全局一次，重复调用直接返回） */
    fun ensureInit(context: Context, appId: String, apiKey: String, apiSecret: String) {
        if (initialized) return
        val config = SparkChainConfig.builder()
            .appID(appId)
            .apiKey(apiKey)
            .apiSecret(apiSecret)
        val ret = SparkChain.getInst().init(context.applicationContext, config)
        initialized = ret == 0
        onStatus?.invoke(
            if (initialized) "✅ SparkChain 已初始化"
            else "❌ SparkChain 初始化失败，错误码 $ret"
        )
        if (!initialized) {
            onError?.invoke("讯飞 SparkChain 初始化失败，错误码 $ret")
        }
    }

    /** 开始听写：开启 ASR 会话 + 启动麦克风录音；返回是否真正进入录音 */
    fun start(): Boolean {
        if (!initialized) {
            onStatus?.invoke("❌ SparkChain 未初始化")
            onError?.invoke("SparkChain 未初始化")
            return false
        }
        if (recording) return true

        val engine = ASR().apply {
            language("zh_cn")     // 语种：中文
            domain("iat")         // 领域：日常用语
            accent("mandarin")    // 方言：普通话
            vinfo(true)           // 返回子句端点信息
            dwa("wpgs")           // 中文动态修正
            registerCallbacks(callbacks)
        }
        asr = engine
        val ret = engine.start("qianwen-voice")
        if (ret != 0) {
            asr = null
            onStatus?.invoke("❌ 听写会话启动失败，错误码 $ret")
            onError?.invoke("听写会话启动失败，错误码 $ret")
            return false
        }
        recording = true
        onStatus?.invoke("🎤 请说话…")
        startRecording(engine)
        return true
    }

    /** 结束听写：停录音并等云端最终结果 */
    fun stop() {
        recording = false
        recordThread?.join(2000)
        asr?.stop(false)
        asr = null
    }

    fun cancel() {
        recording = false
        recordThread?.join(1000)
        asr?.stop(true)
        asr = null
    }

    /** 麦克风采集：16k / 16bit / 单声道 PCM，每 40ms 读 1280 字节喂给 ASR */
    private fun startRecording(engine: ASR) {
        recordThread = thread(name = "qianwen-record") {
            val sampleRate = 16000
            val minBuf = AudioRecord.getMinBufferSize(
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT
            )
            val record = AudioRecord(
                MediaRecorder.AudioSource.MIC,
                sampleRate,
                AudioFormat.CHANNEL_IN_MONO,
                AudioFormat.ENCODING_PCM_16BIT,
                maxOf(minBuf, 1280 * 2)
            )
            try {
                if (record.state != AudioRecord.STATE_INITIALIZED) {
                    onStatus?.invoke("❌ 麦克风初始化失败，请先授权")
                    onError?.invoke("麦克风初始化失败，请先授权")
                    return@thread
                }
                record.startRecording()
                val buf = ByteArray(1280)
                while (recording) {
                    val n = record.read(buf, 0, buf.size)
                    if (n > 0) {
                        engine.write(buf.copyOf(n))
                    }
                }
            } catch (e: Exception) {
                onStatus?.invoke("❌ 录音异常：${e.message}")
                onError?.invoke("录音异常：${e.message}")
            } finally {
                try {
                    record.stop()
                } catch (_: Exception) {
                }
                record.release()
            }
        }
    }

    private val callbacks = object : AsrCallbacks {
        override fun onResult(result: ASR.ASRResult, usrTag: Any?) {
            val text = result.bestMatchText
            when (result.status) {
                0 -> onStatus?.invoke("🎤 正在听…")
                1 -> onStatus?.invoke("📝 $text")
                2 -> { // 最终结果
                    recording = false
                    asr?.stop(false)
                    asr = null
                    if (text.isNotBlank()) {
                        onStatus?.invoke("📝 识别完成：$text")
                        onResult?.invoke(text)
                    } else {
                        onStatus?.invoke("⚠️ 没有识别到内容")
                    }
                }
            }
        }

        override fun onError(error: ASR.ASRError, usrTag: Any?) {
            recording = false
            asr?.stop(true)
            asr = null
            onStatus?.invoke("❌ 听写失败：${error.code} ${error.errMsg}")
            onError?.invoke("听写失败：${error.code} ${error.errMsg}")
        }

        override fun onBeginOfSpeech() {
            onStatus?.invoke("🎤 检测到说话…")
        }

        override fun onEndOfSpeech() {
            onStatus?.invoke("⏹ 说话结束，正在识别…")
        }
    }
}
