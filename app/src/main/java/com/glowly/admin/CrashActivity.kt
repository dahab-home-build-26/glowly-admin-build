package com.glowly.admin

import android.app.Activity
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.os.Bundle
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.io.File

/** شاشة تشخيص: بتعرض نص الخطأ كامل، قابل للتحديد، مع نسخ ومشاركة. */
class CrashActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val crashText = intent.getStringExtra("crash")
            ?: runCatching { File(filesDir, "crash.txt").readText() }.getOrDefault("مفيش تفاصيل محفوظة")

        val col = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(40, 90, 40, 40)
            setBackgroundColor(Color.WHITE)
        }
        col.addView(TextView(this).apply {
            text = "حصل خطأ في Glowly — ابعتي النص اللي تحت"
            textSize = 17f
            setTextColor(Color.parseColor("#6E2440"))
            setTypeface(typeface, Typeface.BOLD)
        })
        col.addView(TextView(this).apply {
            text = "الملف: filesDir/crash.txt"
            textSize = 11f
            setTextColor(Color.GRAY)
            setPadding(0, 10, 0, 20)
        })
        col.addView(TextView(this).apply {
            text = crashText
            textSize = 9f
            typeface = Typeface.MONOSPACE
            setTextColor(Color.parseColor("#222222"))
            setTextIsSelectable(true)
        })

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            setPadding(0, 24, 0, 0)
        }
        fun btn(label: String, action: () -> Unit) {
            row.addView(Button(this).apply {
                text = label
                textSize = 12f
                setOnClickListener { runCatching { action() } }
            })
        }
        btn("انسخي الخطأ") {
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("Glowly crash", crashText))
            Toast.makeText(this, "اتنسخ", Toast.LENGTH_SHORT).show()
        }
        btn("ابعتي الخطأ") {
            val i = Intent(Intent.ACTION_SEND).apply {
                type = "text/plain"
                putExtra(Intent.EXTRA_TEXT, crashText)
                putExtra(Intent.EXTRA_SUBJECT, "Glowly crash")
            }
            startActivity(Intent.createChooser(i, "ابعتي الخطأ"))
        }
        btn("إغلاق") { finish() }
        col.addView(row)

        val scroll = ScrollView(this).apply { addView(col) }
        setContentView(scroll)
    }
}
