package com.kerenpandi.porttube

import android.content.Intent
import android.os.Bundle
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.activity.result.contract.ActivityResultContracts

class SettingsActivity : AppCompatActivity() {

    override fun attachBaseContext(newBase: android.content.Context) {
        super.attachBaseContext(UiScale.apply(newBase))
    }

    private val exportSubscriptions = registerForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) try {
            contentResolver.openOutputStream(uri)?.use { it.write(SubscriptionStore.exportJson(this).toByteArray(Charsets.UTF_8)) }
            Toast.makeText(this, "Backup langganan berhasil disimpan", Toast.LENGTH_SHORT).show()
        } catch (e: Exception) { Toast.makeText(this, "Gagal ekspor: " + e.message, Toast.LENGTH_LONG).show() }
    }

    private val importSubscriptions = registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) try {
            val json = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() } ?: throw IllegalStateException("File tidak bisa dibaca")
            val count = SubscriptionStore.importJson(this, json)
            Toast.makeText(this, count.toString() + " channel baru diimpor", Toast.LENGTH_LONG).show()
        } catch (e: Exception) { Toast.makeText(this, "Gagal impor: " + e.message, Toast.LENGTH_LONG).show() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        findViewById<TextView>(R.id.settings_back).setOnClickListener { finish() }

        findViewById<TextView>(R.id.row_quality).setOnClickListener { showQualitySetting() }
        findViewById<TextView>(R.id.row_autoplay).setOnClickListener { toggleAutoplay() }
        findViewById<TextView>(R.id.row_ui_scale).setOnClickListener { showScaleSetting() }

        findViewById<TextView>(R.id.row_export).setOnClickListener { exportSubscriptions.launch("porttube-subscriptions.json") }
        findViewById<TextView>(R.id.row_import).setOnClickListener { importSubscriptions.launch(arrayOf("application/json", "text/*")) }

        findViewById<TextView>(R.id.row_history).setOnClickListener {
            startActivity(Intent(this, HistoryActivity::class.java))
        }
        findViewById<TextView>(R.id.row_favorites).setOnClickListener {
            startActivity(Intent(this, FavoritesActivity::class.java))
        }
        findViewById<TextView>(R.id.row_logs).setOnClickListener {
            startActivity(Intent(this, ErrorLogActivity::class.java))
        }
        findViewById<TextView>(R.id.row_about).setOnClickListener {
            androidx.appcompat.app.AlertDialog.Builder(this)
                .setTitle("Tentang PortTube")
                .setMessage(
                    "PortTube " + appVersion() +
                        "\nKlien YouTube ringan berbasis NewPipe Extractor + Media3." +
                        "\n\nSemua pengaturan tersimpan lokal di perangkat."
                )
                .setPositiveButton("Tutup", null)
                .let { GlassBlur.show(it) }
        }

        refreshRows()
    }

    override fun onResume() {
        super.onResume()
        refreshRows()
    }

    private fun refreshRows() {
        val playerPrefs = getSharedPreferences("porttube_player", MODE_PRIVATE)
        val height = playerPrefs.getInt("preferred_quality_height", -1)
        val autoplay = playerPrefs.getBoolean("autoplay_enabled", true)
        val scale = getSharedPreferences("porttube_ui", MODE_PRIVATE).getInt("ui_scale", 100)

        findViewById<TextView>(R.id.row_quality).text =
            "Kualitas pemutaran\n" + (if (height > 0) "${height}p" else "Otomatis (terbaik)")
        findViewById<TextView>(R.id.row_autoplay).text =
            "Putar otomatis berikutnya\n" + (if (autoplay) "Aktif" else "Mati")
        findViewById<TextView>(R.id.row_ui_scale).text =
            "Skala tampilan (DPI)\n$scale%"
    }

    private fun appVersion(): String = try {
        packageManager.getPackageInfo(packageName, 0).versionName ?: ""
    } catch (_: Exception) {
        ""
    }

    private fun showQualitySetting() {
        val heights = intArrayOf(144, 240, 360, 480, 720, 1080, 1440, 2160)
        val current = getSharedPreferences("porttube_player", MODE_PRIVATE)
            .getInt("preferred_quality_height", -1)
        val labels = heights.map { "${it}p" } + "Otomatis (terbaik)"
        val checked = heights.indexOf(current).let { if (it >= 0) it else heights.size }
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("Kualitas pemutaran")
            .setSingleChoiceItems(labels.toTypedArray(), checked) { dialog, which ->
                dialog.dismiss()
                val height = if (which < heights.size) heights[which] else -1
                getSharedPreferences("porttube_player", MODE_PRIVATE).edit()
                    .putInt("preferred_quality_height", height)
                    .apply()
                refreshRows()
                Toast.makeText(this, "Kualitas: " + (if (height > 0) "${height}p" else "Otomatis"), Toast.LENGTH_SHORT).show()
            }
            .setNegativeButton("Batal", null)
            .let { GlassBlur.show(it) }
    }

    private fun toggleAutoplay() {
        val prefs = getSharedPreferences("porttube_player", MODE_PRIVATE)
        val enabled = !prefs.getBoolean("autoplay_enabled", true)
        prefs.edit().putBoolean("autoplay_enabled", enabled).apply()
        refreshRows()
        Toast.makeText(this, if (enabled) "Putar otomatis: Aktif" else "Putar otomatis: Mati", Toast.LENGTH_SHORT).show()
    }

    private fun showScaleSetting() {
        val labels = UiScale.OPTIONS.map { "$it%" }.toTypedArray()
        val current = getSharedPreferences("porttube_ui", MODE_PRIVATE).getInt("ui_scale", 100)
        val checked = UiScale.OPTIONS.indexOf(current).coerceAtLeast(0)
        androidx.appcompat.app.AlertDialog.Builder(this)
            .setTitle("Skala tampilan (DPI UI)")
            .setSingleChoiceItems(labels, checked) { dialog, which ->
                dialog.dismiss()
                getSharedPreferences("porttube_ui", MODE_PRIVATE).edit()
                    .putInt("ui_scale", UiScale.OPTIONS[which])
                    .apply()
                refreshRows()
                Toast.makeText(this, "Skala disimpan, buka ulang halaman untuk menerapkan", Toast.LENGTH_LONG).show()
            }
            .setNegativeButton("Batal", null)
            .let { GlassBlur.show(it) }
    }
}
