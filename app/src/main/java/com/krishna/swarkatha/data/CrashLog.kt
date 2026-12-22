package com.krishna.swarkatha.data

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

object CrashLog {
    private const val FILE_NAME = "last_crash.txt"

    fun install(context: Context) {
        val appCtx = context.applicationContext
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
            record(appCtx, "Uncaught on thread '${thread.name}'", throwable)
            previous?.uncaughtException(thread, throwable)
        }
    }

    fun record(context: Context, tag: String, throwable: Throwable) {
        runCatching {
            val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
            val body = buildString {
                appendLine("[$stamp] $tag")
                appendLine(throwable.stackTraceToString())
            }
            File(context.filesDir, FILE_NAME).writeText(body.take(12_000), Charsets.UTF_8)
        }
    }

    fun read(context: Context): String? {
        return runCatching {
            val f = File(context.filesDir, FILE_NAME)
            if (f.exists()) f.readText(Charsets.UTF_8).takeIf { it.isNotBlank() } else null
        }.getOrNull()
    }

    fun clear(context: Context) {
        runCatching { File(context.filesDir, FILE_NAME).delete() }
    }
}
