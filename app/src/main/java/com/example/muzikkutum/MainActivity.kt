package com.example.muzikkutum

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.net.Uri
import android.os.Bundle
import android.provider.OpenableColumns
import android.view.Gravity
import android.widget.*
import org.json.JSONArray
import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URL

data class Track(val uri: Uri, val title: String)
data class JamendoTrack(val id: String, val name: String, val artist: String, val downloadUrl: String, val downloadAllowed: Boolean, val license: String)

class MainActivity : Activity() {
    private val tracks = mutableListOf<Track>()
    private var isPlayingUi = false
    private var currentIndex = -1
    private var isPreparing = false
    private var playbackToken = 0
    private lateinit var listBox: LinearLayout
    private lateinit var nowTitle: TextView
    private lateinit var playButton: TextView
    private lateinit var search: EditText
    private lateinit var countLabel: TextView
    private lateinit var downloadsButton: TextView
    private lateinit var pageScroll: ScrollView
    private var downloadedOnly = false
    private val bg = Color.rgb(12, 10, 23)
    private val panel = Color.rgb(29, 23, 48)
    private val purple = Color.rgb(166, 119, 255)
    private val muted = Color.rgb(157, 160, 180)
    private val pickAudio = 1001

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = bg
        window.navigationBarColor = bg
        loadTracks()
        if (android.os.Build.VERSION.SDK_INT >= 33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 2001)
        }
        buildScreen()
    }

    private fun dp(v: Int) = (v * resources.displayMetrics.density).toInt()

    private fun text(value: String, size: Float, color: Int, bold: Boolean = false): TextView =
        TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            if (bold) setTypeface(typeface, Typeface.BOLD)
        }

    private fun rounded(color: Int, radius: Float): android.graphics.drawable.GradientDrawable =
        android.graphics.drawable.GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(radius.toInt()).toFloat()
        }

    private fun buildScreen() {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(18), dp(20), dp(10))
            setBackgroundColor(bg)
        }
        val top = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        val brand = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
        brand.addView(text("YE MUZIK", 12f, purple, true))
        brand.addView(text("Müziğin, senin dünyan.", 22f, Color.WHITE, true))

        val addTop = TextView(this).apply {
            text = "＋"; textSize = 30f; gravity = Gravity.CENTER; setTextColor(Color.WHITE)
            background = rounded(purple, 18f); setPadding(dp(14), 0, dp(14), dp(4))
            setOnClickListener { chooseTracks() }
        }
        top.addView(brand); top.addView(addTop); root.addView(top)

        // YE Muzik hero cover artwork
        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(18), dp(16), dp(16), dp(16))
            background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(91, 55, 160), Color.rgb(39, 30, 70), Color.rgb(24, 25, 43))
            ).apply { cornerRadius = dp(24).toFloat() }
            layoutParams = LinearLayout.LayoutParams(-1, dp(142)).apply { topMargin = dp(18) }
        }
        val coverDisc = TextView(this).apply {
            text = "♫"; textSize = 42f; gravity = Gravity.CENTER; setTextColor(Color.WHITE)
            background = android.graphics.drawable.GradientDrawable(
                android.graphics.drawable.GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(193, 157, 255), Color.rgb(111, 71, 190))
            ).apply { shape = android.graphics.drawable.GradientDrawable.OVAL }
            layoutParams = LinearLayout.LayoutParams(dp(88), dp(88))
        }
        val heroCopy = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(16), 0, 0, 0)
        }
        heroCopy.addView(text("YE MUZİK", 11f, Color.rgb(220, 204, 255), true))
        val heroTitle = text("Müziğin\nsenin dünyan.", 21f, Color.WHITE, true)
        heroTitle.setPadding(0, dp(5), 0, dp(5))
        heroCopy.addView(heroTitle)
        heroCopy.addView(text("Kütüphaneni keşfet ve dinlemeye başla", 11f, Color.rgb(213, 207, 231)))
        hero.addView(coverDisc)
        hero.addView(heroCopy, LinearLayout.LayoutParams(0, -1, 1f))
        root.addView(hero)

        // Hızlı oynatma kontrolleri: diğer alanlara dokunmak oynatmayı durdurmaz.
        val topControls = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER
            background = rounded(Color.rgb(35, 30, 57), 16f)
            layoutParams = LinearLayout.LayoutParams(-1, dp(54)).apply { topMargin = dp(14) }
        }
        fun controlButton(label: String, action: () -> Unit, size: Float = 18f): TextView =
            text(label, size, Color.WHITE, true).apply {
                gravity = Gravity.CENTER
                setPadding(dp(13), dp(8), dp(13), dp(8))
                setOnClickListener { action() }
            }
        topControls.addView(controlButton("|◀", { playAt(currentIndex - 1) }))
        topControls.addView(controlButton("−10", { seekBy(-10_000) }, 14f))
        topControls.addView(controlButton("▶ / Ⅱ", { togglePlayback() }, 16f))
        topControls.addView(controlButton("+10", { seekBy(10_000) }, 14f))
        topControls.addView(controlButton("▶|", { playAt(currentIndex + 1) }))
        root.addView(topControls)

        val searchWrap = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = rounded(panel, 16f); setPadding(dp(14), 0, dp(14), 0)
            layoutParams = LinearLayout.LayoutParams(-1, dp(52)).apply { topMargin = dp(22); bottomMargin = dp(18) }
        }
        searchWrap.addView(text("⌕", 26f, muted))
        search = EditText(this).apply {
            hint = "Şarkı veya sanatçı ara"; setHintTextColor(muted); setTextColor(Color.WHITE)
            textSize = 15f; setSingleLine(true); background = null; setPadding(dp(10), 0, 0, 0)
            addTextChangedListener(object : android.text.TextWatcher {
                override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
                override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) { renderTracks() }
                override fun afterTextChanged(s: android.text.Editable?) {}
            })
        }
        searchWrap.addView(search, LinearLayout.LayoutParams(0, -1, 1f)); root.addView(searchWrap)

        val urlImport = TextView(this).apply {
            text = "⇩  URL'den müzik ekle"
            textSize = 14f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            background = rounded(Color.rgb(55, 39, 86), 14f)
            layoutParams = LinearLayout.LayoutParams(-1, dp(48)).apply { bottomMargin = dp(18) }
            setOnClickListener { showUrlImportDialog() }
        }
        root.addView(urlImport)

        val noTubeButton = TextView(this).apply {
            text = "🌐  noTube'u Aç"
            textSize = 14f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            background = rounded(Color.rgb(55, 45, 82), 14f)
            layoutParams = LinearLayout.LayoutParams(-1, dp(48)).apply { bottomMargin = dp(18) }
            setOnClickListener {
                val page = Uri.parse("https://notube.dev/tr")
                try {
                    startActivity(Intent(Intent.ACTION_VIEW, page))
                } catch (_: Exception) {
                    Toast.makeText(this@MainActivity, "Tarayıcı açılamadı.", Toast.LENGTH_LONG).show()
                }
            }
        }
        root.addView(noTubeButton)

        val onlineSearch = TextView(this).apply {
            text = "♫  İnternetten müzik bul (Jamendo)"
            textSize = 14f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            background = rounded(Color.rgb(38, 67, 75), 14f)
            layoutParams = LinearLayout.LayoutParams(-1, dp(48)).apply { bottomMargin = dp(18) }
            setOnClickListener { showJamendoSearchDialog() }
        }
        root.addView(onlineSearch)

        downloadsButton = TextView(this).apply {
            text = "⬇  İndirilenler"
            textSize = 14f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            background = rounded(Color.rgb(55, 45, 82), 14f)
            layoutParams = LinearLayout.LayoutParams(-1, dp(46)).apply { bottomMargin = dp(14) }
            setOnClickListener {
                downloadedOnly = !downloadedOnly
                renderTracks()
                // İndirilenler'e basıldığında liste bölümünü doğrudan ekrana getir.
                pageScroll.post { pageScroll.smoothScrollTo(0, listBox.top) }
            }
        }
        root.addView(downloadsButton)

        val googleSearch = TextView(this).apply {
            text = "⌕  Google'da müzik ara"
            textSize = 14f; setTextColor(Color.WHITE); gravity = Gravity.CENTER
            background = rounded(Color.rgb(57, 57, 75), 14f)
            layoutParams = LinearLayout.LayoutParams(-1, dp(48)).apply { bottomMargin = dp(18) }
            setOnClickListener { showGoogleSearchDialog() }
        }
        root.addView(googleSearch)

        val heading = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL }
        heading.addView(text("Şarkılarım", 20f, Color.WHITE, true), LinearLayout.LayoutParams(0, -2, 1f))
        countLabel = text("\${tracks.size} parça", 13f, muted)
        heading.addView(countLabel); root.addView(heading)
        val hint = text("Cihazından müzik ekle, kendi listeni oluştur.", 13f, muted)
        hint.setPadding(0, dp(5), 0, dp(14)); root.addView(hint)

        // Şarkı listesini ana sayfa ile aynı kaydırma alanında tut.
        // Önceki iç içe ScrollView düzeninde liste ekranın altında görünmeden kalabiliyordu.
        listBox = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(listBox, LinearLayout.LayoutParams(-1, -2))

        val mini = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
            background = rounded(Color.rgb(35, 30, 57), 18f); setPadding(dp(14), dp(10), dp(12), dp(10))
            layoutParams = LinearLayout.LayoutParams(-1, dp(76)).apply { topMargin = dp(12) }
        }
        val disc = TextView(this).apply {
            text = "♫"; textSize = 24f; gravity = Gravity.CENTER; setTextColor(Color.WHITE)
            background = rounded(purple, 14f); layoutParams = LinearLayout.LayoutParams(dp(48), dp(48))
        }
        val info = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, dp(8), 0); layoutParams = LinearLayout.LayoutParams(0, -2, 1f) }
        nowTitle = text("Henüz şarkı çalmıyor", 14f, Color.WHITE, true)
        info.addView(nowTitle); info.addView(text("Şimdi çalınıyor", 11f, muted))
        val prev = text("|◀", 17f, muted, true).apply { setOnClickListener { playAt(currentIndex - 1) } }
        playButton = text("▶", 23f, Color.WHITE, true).apply {
            gravity = Gravity.CENTER; setOnClickListener { togglePlayback() }; setPadding(dp(10), dp(6), dp(8), dp(6))
        }
        val stop = text("■", 16f, muted, true).apply { setPadding(dp(9), 0, 0, 0); setOnClickListener { stopPlayback() } }
        val next = text("▶|", 17f, muted, true).apply { setPadding(dp(10), 0, 0, 0); setOnClickListener { playAt(currentIndex + 1) } }
        mini.addView(disc); mini.addView(info); mini.addView(prev); mini.addView(playButton); mini.addView(stop); mini.addView(next)
        root.addView(mini)
        pageScroll = ScrollView(this).apply {
            isFillViewport = true
            addView(root)
        }
        setContentView(pageScroll)
        renderTracks()
    }


    private fun showUrlImportDialog() {
        val field = EditText(this).apply {
            hint = "https://.../sarki.mp3"
            setTextColor(Color.WHITE)
            setHintTextColor(muted)
            setSingleLine(true)
        }
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(20), dp(8), dp(20), 0)
            addView(field)
            addView(text("Yalnızca doğrudan ses dosyası bağlantıları indirilir. YouTube bağlantılarından ses çıkarılmaz.", 12f, muted))
        }
        val dialog = android.app.AlertDialog.Builder(this)
            .setTitle("URL'den müzik ekle")
            .setView(wrap)
            .setNegativeButton("Vazgeç", null)
            .setPositiveButton("İndir", null)
            .create()
        dialog.setOnShowListener {
            dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val value = field.text.toString().trim()
                if (!value.startsWith("https://") && !value.startsWith("http://")) {
                    field.error = "Geçerli bir http/https bağlantısı gir."
                    return@setOnClickListener
                }
                val host = try { Uri.parse(value).host?.lowercase()?.removePrefix("www.") ?: "" } catch (_: Exception) { "" }
                if (host in listOf("youtube.com", "m.youtube.com", "music.youtube.com", "youtu.be")) {
                    field.error = "YouTube bağlantısından ses indirilemez. İzinli bir MP3/M4A bağlantısı kullan."
                    return@setOnClickListener
                }
                dialog.dismiss()
                downloadAudioUrl(value)
            }
        }
        dialog.show()
    }

    private fun downloadAudioUrl(rawUrl: String, preferredTitle: String? = null) {
        Toast.makeText(this, "Müzik indiriliyor…", Toast.LENGTH_SHORT).show()
        Thread {
            var tempFile: File? = null
            try {
                val connection = URL(rawUrl).openConnection() as HttpURLConnection
                connection.connectTimeout = 15000
                connection.readTimeout = 30000
                connection.instanceFollowRedirects = true
                connection.setRequestProperty("User-Agent", "MuzikKutum/1.0")
                connection.connect()
                val code = connection.responseCode
                if (code !in 200..299) throw Exception("Sunucu yanıtı: " + code)
                val mime = (connection.contentType ?: "").substringBefore(";").lowercase()
                val path = URL(connection.url.toString()).path
                val ext = path.substringAfterLast('.', "").lowercase()
                val allowedExt = ext in listOf("mp3", "m4a", "aac", "wav", "ogg", "opus", "flac")
                if (!mime.startsWith("audio/") && !allowedExt) {
                    throw Exception("Bu bağlantı doğrudan ses dosyası değil. MP3/M4A/WAV dosya URL'si kullan.")
                }
                if (connection.contentLengthLong > 100L * 1024L * 1024L) throw Exception("Dosya 100 MB sınırını aşıyor.")
                val extension = if (allowedExt) ext else when (mime) {
                    "audio/mpeg" -> "mp3"
                    "audio/mp4", "audio/x-m4a" -> "m4a"
                    "audio/wav", "audio/x-wav" -> "wav"
                    "audio/aac" -> "aac"
                    "audio/ogg" -> "ogg"
                    else -> "audio"
                }
                val folder = File(filesDir, "music")
                folder.mkdirs()
                val safeName = (preferredTitle ?: path.substringAfterLast('/').substringBeforeLast('.'))
                    .replace(Regex("[^A-Za-z0-9ğüşöçıİĞÜŞÖÇ _-]"), "_")
                    .take(60).ifBlank { "Muzik_" + System.currentTimeMillis() }
                tempFile = File.createTempFile("download_", "." + extension, folder)
                connection.inputStream.use { input ->
                    FileOutputStream(tempFile).use { output ->
                        val buffer = ByteArray(8192)
                        var copied = 0L
                        while (true) {
                            val count = input.read(buffer)
                            if (count < 0) break
                            copied += count
                            if (copied > 100L * 1024L * 1024L) throw Exception("Dosya 100 MB sınırını aşıyor.")
                            output.write(buffer, 0, count)
                        }
                    }
                }
                val finalFile = File(folder, safeName + "_" + System.currentTimeMillis() + "." + extension)
                if (!tempFile.renameTo(finalFile)) throw Exception("Dosya kaydedilemedi.")
                tempFile = null
                connection.disconnect()
                runOnUiThread {
                    val uri = Uri.fromFile(finalFile)
                    tracks.add(Track(uri, safeName))
                    saveTracks()
                    renderTracks()
                    Toast.makeText(this, "Müzik uygulama hafızasına kaydedildi.", Toast.LENGTH_LONG).show()
                    playAt(tracks.lastIndex)
                }
            } catch (e: Exception) {
                tempFile?.delete()
                runOnUiThread {
                    Toast.makeText(this, e.message ?: "İndirme başarısız.", Toast.LENGTH_LONG).show()
                }
            }
        }.start()
    }

    private fun showGoogleSearchDialog() {
        val field = EditText(this).apply {
            hint = "Şarkı veya sanatçı adı"
            setTextColor(Color.WHITE); setHintTextColor(muted); setSingleLine(true)
        }
        val wrap = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), 0)
            addView(field)
            addView(text("Google sonuçları üçüncü taraf sitelerdir. İndirmeden önce sitenin lisansını ve indirme iznini kontrol et; sonuçların güvenli veya izinli olduğu garanti edilmez.", 12f, muted))
        }
        val dialog = android.app.AlertDialog.Builder(this).setTitle("Google'da müzik ara").setView(wrap)
            .setNegativeButton("Kapat", null).setPositiveButton("Google'da ara", null).create()
        dialog.setOnShowListener {
            dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val query = field.text.toString().trim()
                if (query.isBlank()) { field.error = "Bir şarkı veya sanatçı yaz."; return@setOnClickListener }
                dialog.dismiss()
                val searchText = "$query ücretsiz müzik indirme lisans"
                val url = Uri.parse("https://www.google.com/search").buildUpon()
                    .appendQueryParameter("q", searchText).build()
                try { startActivity(Intent(Intent.ACTION_VIEW, url)) }
                catch (_: Exception) { Toast.makeText(this, "Tarayıcı açılamadı.", Toast.LENGTH_SHORT).show() }
            }
        }
        dialog.show()
    }

    private fun showJamendoSearchDialog() {
        val savedId = getSharedPreferences("music_library", MODE_PRIVATE).getString("jamendo_client_id", "") ?: ""
        val wrap = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(20), dp(8), dp(20), 0) }
        val queryField = EditText(this).apply { hint = "Şarkı veya sanatçı adı"; setTextColor(Color.WHITE); setHintTextColor(muted); setSingleLine(true) }
        val clientField = EditText(this).apply { hint = "Jamendo Client ID"; setText(savedId); setTextColor(Color.WHITE); setHintTextColor(muted); setSingleLine(true) }
        wrap.addView(queryField); wrap.addView(clientField)
        wrap.addView(text("Sanatçının indirmeye izin verdiği Creative Commons parçaları aranır. Ücretsiz Client ID: developer.jamendo.com", 12f, muted))
        val dialog = android.app.AlertDialog.Builder(this).setTitle("İnternetten müzik ara").setView(wrap)
            .setNegativeButton("Kapat", null).setPositiveButton("Ara", null).create()
        dialog.setOnShowListener {
            dialog.getButton(android.app.AlertDialog.BUTTON_POSITIVE).setOnClickListener {
                val query = queryField.text.toString().trim()
                val clientId = clientField.text.toString().trim()
                if (query.isBlank()) { queryField.error = "Bir şarkı veya sanatçı yaz."; return@setOnClickListener }
                if (clientId.isBlank()) { clientField.error = "Jamendo Client ID gerekli."; return@setOnClickListener }
                getSharedPreferences("music_library", MODE_PRIVATE).edit().putString("jamendo_client_id", clientId).apply()
                dialog.dismiss()
                searchJamendo(query, clientId)
            }
        }
        dialog.show()
    }

    private fun searchJamendo(query: String, clientId: String) {
        Toast.makeText(this, "Jamendo'da aranıyor…", Toast.LENGTH_SHORT).show()
        Thread {
            try {
                val q = java.net.URLEncoder.encode(query, "UTF-8")
                val key = java.net.URLEncoder.encode(clientId, "UTF-8")
                val endpoint = "https://api.jamendo.com/v3.0/tracks/?client_id=$key&format=json&limit=25&search=$q&include=licenses&audioformat=mp32"
                val conn = URL(endpoint).openConnection() as HttpURLConnection
                conn.connectTimeout = 15000; conn.readTimeout = 20000
                conn.setRequestProperty("User-Agent", "MuzikKutum/1.0")
                if (conn.responseCode !in 200..299) throw Exception("Jamendo sunucu yanıtı: ${conn.responseCode}")
                val body = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()
                val array = org.json.JSONObject(body).optJSONArray("results") ?: JSONArray()
                val found = mutableListOf<JamendoTrack>()
                for (i in 0 until array.length()) {
                    val item = array.optJSONObject(i) ?: continue
                    found.add(JamendoTrack(item.optString("id"), item.optString("name", "Bilinmeyen parça"),
                        item.optString("artist_name", "Bilinmeyen sanatçı"), item.optString("audiodownload"),
                        item.optBoolean("audiodownload_allowed", false),
                        item.optJSONObject("licenses")?.optString("ccurl", "") ?: ""))
                }
                runOnUiThread { showJamendoResults(found) }
            } catch (e: Exception) {
                runOnUiThread { Toast.makeText(this, e.message ?: "Arama başarısız.", Toast.LENGTH_LONG).show() }
            }
        }.start()
    }

    private fun showJamendoResults(results: List<JamendoTrack>) {
        if (results.isEmpty()) {
            android.app.AlertDialog.Builder(this).setMessage("Sonuç bulunamadı. Başka bir arama dene.")
                .setPositiveButton("Tamam", null).show()
            return
        }
        val labels = results.map { t ->
            t.name + " — " + t.artist + if (t.downloadAllowed && t.downloadUrl.isNotBlank()) "\n⬇ İndirmeye izin veriliyor" else "\nYalnızca dinlenebilir"
        }.toTypedArray()
        android.app.AlertDialog.Builder(this).setTitle("Jamendo sonuçları").setItems(labels) { _, which ->
            val track = results[which]
            if (!track.downloadAllowed || track.downloadUrl.isBlank()) {
                Toast.makeText(this, "Sanatçı bu parçanın indirilmesine izin vermemiş.", Toast.LENGTH_LONG).show()
            } else {
                val licenseInfo = if (track.license.isNotBlank()) "\nLisans: " + track.license else ""
                android.app.AlertDialog.Builder(this).setTitle(track.name)
                    .setMessage(track.artist + licenseInfo + "\n\nParçayı indirip çevrimdışı kütüphanene ekleyelim mi?")
                    .setNegativeButton("Vazgeç", null)
                    .setPositiveButton("İndir") { _, _ -> downloadAudioUrl(track.downloadUrl, track.name + " - " + track.artist) }
                    .show()
            }
        }.setNegativeButton("Kapat", null).show()
    }

    private fun chooseTracks() {
        val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).apply {
            addCategory(Intent.CATEGORY_OPENABLE); type = "audio/*"; putExtra(Intent.EXTRA_ALLOW_MULTIPLE, true)
        }
        startActivityForResult(intent, pickAudio)
    }

    @Deprecated("Deprecated Android callback retained for compatibility")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        if (requestCode != pickAudio || resultCode != RESULT_OK || data == null) return
        val found = mutableListOf<Uri>()
        data.clipData?.let { clip -> for (i in 0 until clip.itemCount) found.add(clip.getItemAt(i).uri) }
        data.data?.let { if (!found.contains(it)) found.add(it) }
        found.forEach { uri ->
            try { contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (_: Exception) {}
            if (tracks.none { it.uri == uri }) tracks.add(Track(uri, displayName(uri)))
        }
        saveTracks(); renderTracks()
        if (currentIndex < 0 && tracks.isNotEmpty()) playAt(0)
    }

    private fun displayName(uri: Uri): String {
        if (uri.scheme == "youtube") return "YouTube • " + (uri.host ?: uri.lastPathSegment ?: "Video")
        var name = "Bilinmeyen şarkı"
        contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
            if (it.moveToFirst()) name = it.getString(0) ?: name
        }
        return name.substringBeforeLast(".")
    }

    private fun renderTracks() {
        if (!::listBox.isInitialized) return
        listBox.removeAllViews()
        val query = if (::search.isInitialized) search.text.toString().trim().lowercase() else ""
        val filtered = tracks.withIndex().filter {
            // İndirilenler görünümünde uygulamaya eklenmiş cihaz müzikleri de gösterilir.
            val isOnDevice = it.value.uri.scheme == "content" ||
                (it.value.uri.scheme == "file" && (it.value.uri.path ?: "").startsWith(File(filesDir, "music").absolutePath))
            (!downloadedOnly || isOnDevice) && it.value.title.lowercase().contains(query)
        }
        if (::downloadsButton.isInitialized) {
            val downloadedCount = tracks.count { track ->
                track.uri.scheme == "content" ||
                    (track.uri.scheme == "file" && (track.uri.path ?: "").startsWith(File(filesDir, "music").absolutePath))
            }
            downloadsButton.text = if (downloadedOnly) "♫  Tüm şarkılar ($downloadedCount)" else "⬇  İndirilenler ($downloadedCount)"
        }
        if (::countLabel.isInitialized) countLabel.text = "\${tracks.size} parça"
        if (filtered.isEmpty()) {
            val empty = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER
                setPadding(dp(20), dp(38), dp(20), dp(38)); background = rounded(panel, 18f)
            }
            empty.addView(text("♫", 42f, purple, true))
            empty.addView(text(if (tracks.isEmpty()) "Henüz müzik eklemedin" else "Sonuç bulunamadı", 17f, Color.WHITE, true))
            empty.addView(text("＋ düğmesine dokunarak cihazından şarkı seç.", 13f, muted))
            listBox.addView(empty)
        }
        filtered.forEach { indexed ->
            val index = indexed.index; val track = indexed.value
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER_VERTICAL
                background = rounded(if (index == currentIndex) Color.rgb(43, 35, 69) else panel, 15f)
                setPadding(dp(12), dp(11), dp(12), dp(11))
                layoutParams = LinearLayout.LayoutParams(-1, dp(68)).apply { bottomMargin = dp(8) }
                setOnClickListener { onTrackSelected(index) }
                setOnLongClickListener {
                    val file = downloadedFile(track.uri)
                    if (file != null) {
                        android.app.AlertDialog.Builder(this@MainActivity)
                            .setTitle("İndirilen müzik")
                            .setMessage("${track.title} parçasını indirilenlerden silmek istiyor musun?")
                            .setNegativeButton("Vazgeç", null)
                            .setPositiveButton("Sil") { _, _ ->
                                if (index == currentIndex) stopPlayback()
                                file.delete()
                                tracks.removeAt(index)
                                if (currentIndex > index) currentIndex--
                                saveTracks(); renderTracks()
                                Toast.makeText(this@MainActivity, "İndirilen parça silindi.", Toast.LENGTH_SHORT).show()
                            }.show()
                    } else {
                        Toast.makeText(this@MainActivity, "Bu parça uygulama içinden indirilen bir dosya değil.", Toast.LENGTH_SHORT).show()
                    }
                    true
                }
            }
            val icon = TextView(this).apply {
                text = if (index == currentIndex) "♫" else "♪"; textSize = 22f; gravity = Gravity.CENTER
                setTextColor(purple); background = rounded(Color.rgb(45, 39, 65), 12f)
                layoutParams = LinearLayout.LayoutParams(dp(44), dp(44))
            }
            val labels = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; setPadding(dp(12), 0, dp(4), 0)
                layoutParams = LinearLayout.LayoutParams(0, -2, 1f)
            }
            labels.addView(text(track.title, 14f, Color.WHITE, true).apply { maxLines = 1; ellipsize = android.text.TextUtils.TruncateAt.END })
            labels.addView(text(if (index == currentIndex) "Şimdi çalınıyor" else "Yerel müzik", 11f, muted))
            row.addView(icon); row.addView(labels)
            row.addView(text(if (index == currentIndex && isPlayingUi) "Ⅱ" else "▶", 18f, Color.WHITE, true))
            listBox.addView(row)
        }
    }

    private fun serviceIntent(action: String): Intent = Intent(this, MusicPlaybackService::class.java).setAction(action)

    private fun playAt(requested: Int) {
        if (tracks.isEmpty()) return
        val index = ((requested % tracks.size) + tracks.size) % tracks.size
        currentIndex = index
        isPlayingUi = true
        nowTitle.text = tracks[index].title
        playButton.text = "Ⅱ"
        renderTracks()
        val intent = serviceIntent(MusicPlaybackService.ACTION_PLAY).apply {
            putStringArrayListExtra(MusicPlaybackService.EXTRA_URIS, ArrayList(tracks.map { it.uri.toString() }))
            putStringArrayListExtra(MusicPlaybackService.EXTRA_TITLES, ArrayList(tracks.map { it.title }))
            putExtra(MusicPlaybackService.EXTRA_INDEX, index)
        }
        try {
            if (android.os.Build.VERSION.SDK_INT >= 26) startForegroundService(intent) else startService(intent)
        } catch (_: Exception) {
            isPlayingUi = false
            playButton.text = "▶"
            Toast.makeText(this, "Müzik servisi başlatılamadı.", Toast.LENGTH_LONG).show()
        }
    }

    private fun seekBy(deltaMs: Int) {
        val action = if (deltaMs < 0) MusicPlaybackService.ACTION_REWIND else MusicPlaybackService.ACTION_FORWARD
        startService(serviceIntent(action))
    }

    private fun togglePlayback() {
        if (currentIndex < 0) {
            if (tracks.isNotEmpty()) playAt(0)
            else Toast.makeText(this, "Önce müzik ekle.", Toast.LENGTH_SHORT).show()
            return
        }
        startService(serviceIntent(MusicPlaybackService.ACTION_TOGGLE))
        isPlayingUi = !isPlayingUi
        playButton.text = if (isPlayingUi) "Ⅱ" else "▶"
        renderTracks()
    }

    private fun downloadedFile(uri: Uri): File? {
        if (uri.scheme != "file") return null
        val file = File(uri.path ?: return null).canonicalFile
        val musicDir = File(filesDir, "music").canonicalFile
        return if (file.path.startsWith(musicDir.path + File.separator) && file.isFile) file else null
    }

    private fun saveTracks() {
        val prefs = getSharedPreferences("music_library", MODE_PRIVATE)
        val uris = JSONArray(); val titles = JSONArray()
        tracks.forEach { uris.put(it.uri.toString()); titles.put(it.title) }
        prefs.edit().putString("uris", uris.toString()).putString("titles", titles.toString()).apply()
    }

    private fun loadTracks() {
        val prefs = getSharedPreferences("music_library", MODE_PRIVATE)
        val raw = prefs.getString("uris", "[]") ?: "[]"
        val savedTitles = try { JSONArray(prefs.getString("titles", "[]") ?: "[]") } catch (_: Exception) { JSONArray() }
        try {
            val array = JSONArray(raw)
            for (i in 0 until array.length()) {
                val uri = Uri.parse(array.getString(i))
                val title = savedTitles.optString(i).takeIf { it.isNotBlank() } ?: displayName(uri)
                if (uri.scheme != "file" || File(uri.path ?: "").exists()) tracks.add(Track(uri, title))
            }
        } catch (_: Exception) {}
    }


    private fun onTrackSelected(index: Int) {
        if (tracks[index].uri.scheme == "youtube") {
            val videoId = tracks[index].uri.host ?: tracks[index].uri.lastPathSegment ?: return
            val url = Uri.parse("https://www.youtube.com/watch?v=$videoId")
            try {
                startActivity(Intent(Intent.ACTION_VIEW, url).apply { setPackage("com.google.android.youtube") })
            } catch (_: Exception) {
                startActivity(Intent(Intent.ACTION_VIEW, url))
            }
            return
        }
        if (index == currentIndex && currentIndex >= 0) {
            togglePlayback()
        } else {
            playAt(index)
        }
    }

    private fun stopPlayback() {
        startService(serviceIntent(MusicPlaybackService.ACTION_STOP))
        isPlayingUi = false
        currentIndex = -1
        playButton.text = "▶"
        nowTitle.text = "Henüz şarkı çalmıyor"
        renderTracks()
    }

    override fun onDestroy() { super.onDestroy() }
}
