package com.zhenzhi.quakesense.core.common

import android.util.Log

/**
 * 极薄的日志门面。
 * 好处：以后要换成 Timber / Crashlytics，只改这一个文件。
 * release 构建自动降噪（只保留 W 以上）。
 */
object AppLog {

    private const val TAG = "QuakeSense"

    @Volatile
    var verbose: Boolean = false

    fun d(message: String) {
        if (verbose) Log.d(TAG, message)
    }

    fun i(message: String) = Log.i(TAG, message).let { }

    fun w(message: String, throwable: Throwable? = null) = Log.w(TAG, message, throwable).let { }

    fun e(message: String, throwable: Throwable? = null) = Log.e(TAG, message, throwable).let { }
}
