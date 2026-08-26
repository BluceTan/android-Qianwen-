package com.test.testapplication.util

import android.util.Log
import com.test.testapplication.BuildConfig

/**
 * 统一日志入口。
 *
 * 用法：
 *   AppLog.d("一句话")              // tag 自动用调用者的类名
 *   AppLog.d("MyTag", "一句话")     // 指定 tag
 *   AppLog.e("MyTag", exception, "出错了")
 *
 * 行为：
 *   - debug 变体：全部打印到 Logcat
 *   - release 变体：直接静默，不产生任何日志
 */
object AppLog {

    // Logcat 对 tag 长度有硬性限制（23 个字符），超了会被截断
    private const val MAX_TAG_LENGTH = 23

    // BuildConfig.DEBUG：debug 构建为 true，release 构建为 false
    private val enabled: Boolean = BuildConfig.DEBUG

    // ---------- 自动 tag 版本：适合在函数/组件里直接用 ----------

    fun v(message: String) = log(Log.VERBOSE, callerTag(), message, null)
    fun d(message: String) = log(Log.DEBUG, callerTag(), message, null)
    fun i(message: String) = log(Log.INFO, callerTag(), message, null)
    fun w(message: String) = log(Log.WARN, callerTag(), message, null)
    fun e(message: String) = log(Log.ERROR, callerTag(), message, null)
    fun e(throwable: Throwable, message: String) = log(Log.ERROR, callerTag(), message, throwable)

    // ---------- 显式 tag 版本：适合在 lambda 里用（lambda 的类名不好看） ----------

    fun v(tag: String, message: String) = log(Log.VERBOSE, tag, message, null)
    fun d(tag: String, message: String) = log(Log.DEBUG, tag, message, null)
    fun i(tag: String, message: String) = log(Log.INFO, tag, message, null)
    fun w(tag: String, message: String) = log(Log.WARN, tag, message, null)
    fun e(tag: String, message: String) = log(Log.ERROR, tag, message, null)
    fun e(tag: String, throwable: Throwable, message: String) =
        log(Log.ERROR, tag, message, throwable)

    // ---------- 内部实现 ----------

    /**
     * 通过调用栈找到"谁调用了 AppLog"，取它的类名当 tag。
     * 栈结构：0 = callerTag 本身，1 = AppLog.d 这类入口，2 = 真正的调用者。
     */
    private fun callerTag(): String {
        val caller = Throwable().stackTrace.getOrNull(2) ?: return "AppLog"
        return shortenTag(caller.className.substringAfterLast('.'))
    }

    private fun shortenTag(tag: String): String =
        if (tag.length <= MAX_TAG_LENGTH) tag else tag.substring(0, MAX_TAG_LENGTH)

    private fun log(level: Int, tag: String, message: String, throwable: Throwable?) {
        if (!enabled) return
        when (level) {
            Log.VERBOSE -> Log.v(tag, message, throwable)
            Log.DEBUG -> Log.d(tag, message, throwable)
            Log.INFO -> Log.i(tag, message, throwable)
            Log.WARN -> Log.w(tag, message, throwable)
            Log.ERROR -> Log.e(tag, message, throwable)
            else -> Log.println(level, tag, message)
        }
    }
}
