package com.glowly.admin

import android.content.Context
import android.util.Log
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * نسخة تشخيص: بتسجّل آخر الخطوات اللي التطبيق وصلها، وبتكتب أي استثناء كامل في filesDir/crash.txt
 * عشان نعرف السبب الحقيقي بدل التخمين. مش بتنفّذ أي حاجة لوحدها ومفيش شبكة.
 */
object Diag {
    private fun stamp(): String = SimpleDateFormat("HH:mm:ss.SSS", Locale.US).format(Date())

    fun stepsFile(ctx: Context) = File(ctx.filesDir, "diag.txt")
    fun crashFile(ctx: Context) = File(ctx.filesDir, "crash.txt")

    @Synchronized
    fun step(ctx: Context, name: String) {
        runCatching {
            val f = stepsFile(ctx)
            f.appendText("${stamp()} STEP $name\n")
            val lines = f.readLines()
            if (lines.size > 200) f.writeText(lines.takeLast(200).joinToString("\n") + "\n")
        }
    }

    private fun logcatTail(): String = runCatching {
        val p = Runtime.getRuntime().exec(arrayOf("logcat", "-d", "-t", "50", "-v", "time"))
        val out = p.inputStream.bufferedReader().readText()
        p.destroy()
        out.takeLast(6000)
    }.getOrDefault("(logcat غير متاح)")

    @Synchronized
    fun record(ctx: Context, step: String?, e: Throwable): String {
        val body = buildString {
            appendLine("=== Glowly diag ${stamp()} ===")
            appendLine("version=${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})")
            appendLine("device=${android.os.Build.MANUFACTURER} ${android.os.Build.MODEL} · Android ${android.os.Build.VERSION.SDK_INT}")
            appendLine("last_step=${step ?: "-"}")
            appendLine()
            appendLine("${e.javaClass.name}: ${e.message}")
            appendLine(e.stackTrace.take(15).joinToString("\n") { "    at $it" })
            var cause = e.cause
            var depth = 0
            while (cause != null && depth < 3) {
                appendLine("  caused by: ${cause.javaClass.name}: ${cause.message}")
                appendLine(cause.stackTrace.take(6).joinToString("\n") { "    at $it" })
                cause = cause.cause
                depth++
            }
            appendLine()
            appendLine("--- آخر الخطوات ---")
            appendLine(runCatching { stepsFile(ctx).readLines().takeLast(40).joinToString("\n") }.getOrDefault(""))
            appendLine("--- logcat (آخر ٥٠ سطر) ---")
            appendLine(logcatTail())
        }
        runCatching { crashFile(ctx).writeText(body) }
        Log.e("GlowlyDiag", body)
        return body
    }

    fun savedCrash(ctx: Context): String =
        runCatching { crashFile(ctx).readText() }.getOrDefault("")
}
