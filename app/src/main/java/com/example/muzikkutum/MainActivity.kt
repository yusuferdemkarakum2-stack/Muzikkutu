package com.example.muzikkutum

import android.app.Activity
import android.content.Intent
import android.media.MediaPlayer
import android.net.Uri
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity() {
    private var player: MediaPlayer? = null
    private lateinit var status: TextView
    private val pickAudio = 1001

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val layout = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(28, 28, 28, 28)
        }
        val title = TextView(this).apply {
            text = "🎵 Müzik Kutum"
            textSize = 30f
            gravity = Gravity.CENTER
        }
        status = TextView(this).apply {
            text = "Dinlemek için cihazından bir şarkı seç."
            textSize = 16f
            gravity = Gravity.CENTER
            setPadding(0, 28, 0, 28)
        }
        val choose = Button(this).apply {
            text = "Şarkı Ekle"
            setOnClickListener {
                val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
                    addCategory(Intent.CATEGORY_OPENABLE)
                    type = "audio/*"
                }
                startActivityForResult(intent, pickAudio)
            }
        }
        val toggle = Button(this).apply {
            text = "Oynat / Duraklat"
            setOnClickListener {
                val p = player
                if (p == null) status.text = "Önce bir şarkı ekle."
                else if (p.isPlaying) { p.pause(); status.text = "Duraklatıldı" }
                else { p.start(); status.text = "Çalıyor" }
            }
        }
        layout.addView(title)
        layout.addView(status)
        layout.addView(choose)
        layout.addView(toggle)
        setContentView(layout)
    }

    @Deprecated("Deprecated in Android, retained for broad compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode == pickAudio && resultCode == RESULT_OK) {
            val uri: Uri = data?.data ?: return
            try {
                contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            } catch (_: Exception) {}
            player?.release()
            player = MediaPlayer().apply {
                setDataSource(this@MainActivity, uri)
                setOnPreparedListener { it.start(); status.text = "Çalıyor: ${uri.lastPathSegment ?: "Şarkı"}" }
                setOnErrorListener { _, _, _ -> status.text = "Bu ses dosyası açılamadı."; true }
                prepareAsync()
            }
            status.text = "Şarkı yükleniyor…"
        }
    }

    override fun onDestroy() {
        player?.release()
        player = null
        super.onDestroy()
    }
}
