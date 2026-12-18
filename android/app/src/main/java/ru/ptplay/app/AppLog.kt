package ru.ptplay.app

import android.content.Context
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object AppLog {
    private const val TAG = "ptplay"
    private val lock = Any()
    private var file: File? = null

    fun init(context: Context) {
        file = File(context.filesDir, "ptplay.log")
    }

    fun i(message: String) {
        Log.i(TAG, message)
        append("I", message)
    }

    fun e(message: String, error: Throwable? = null) {
        if (error == null) Log.e(TAG, message) else Log.e(TAG, message, error)
        append("E", if (error == null) message else "$message: ${error.javaClass.simpleName}: ${error.message}")
    }

    private fun append(level: String, message: String) {
        val target = file ?: return
        val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        synchronized(lock) {
            runCatching {
                if (target.length() > 512 * 1024) target.writeText("")
                target.appendText("$stamp $level $message\n")
            }
        }
    }
}
