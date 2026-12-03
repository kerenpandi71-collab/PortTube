package com.kerenpandi.porttube

import android.content.Intent
import android.os.Bundle
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.kiosk.KioskExtractor
import org.schabi.newpipe.extractor.search.SearchInfo
import java.util.concurrent.Executors

class MainActivity : AppCompatActivity() {

    private lateinit var adapter: VideoAdapter
    private lateinit var rv: RecyclerView
    private lateinit var progress: View
    private lateinit var errorView: TextView
    private val executor = Executors.newSingleThreadExecutor()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        rv = findViewById(R.id.rv)
        progress = findViewById(R.id.progress)
        errorView = findViewById(R.id.tv_error)

        adapter = VideoAdapter { item ->
            val intent = Intent(this, PlayerActivity::class.java)
            intent.putExtra(PlayerActivity.EXTRA_URL, item.url)
            intent.putExtra(PlayerActivity.EXTRA_TITLE, item.name)
            startActivity(intent)
        }
        rv.layoutManager = LinearLayoutManager(this)
        rv.adapter = adapter

        val input = findViewById<EditText>(R.id.search_input)
        findViewById<TextView>(R.id.btn_search).setOnClickListener {
            doSearch(input.text.toString().trim())
        }
        input.setOnEditorActionListener { _, actionId, _ ->
            if (actionId == EditorInfo.IME_ACTION_SEARCH) {
                doSearch(input.text.toString().trim())
                true
            } else {
                false
            }
        }

        findViewById<TextView>(R.id.tab_trending).setOnClickListener { loadKiosk(null) }
        findViewById<TextView>(R.id.tab_music).setOnClickListener { loadKiosk("Music") }
        findViewById<TextView>(R.id.tab_gaming).setOnClickListener { loadKiosk("Gaming") }

        loadKiosk(null)
    }

    private fun doSearch(query: String) {
        if (query.isEmpty()) return
        setLoading(true)
        executor.execute {
            var error: String? = null
            try {
                val info = SearchInfo.getInfo(
                    ServiceList.YouTube,
                    ServiceList.YouTube.searchQHFactory.fromQuery(query)
                )
                runOnUiThread { showItems(info.relatedItems) }
            } catch (e: Exception) {
                error = e.message ?: e.toString()
            }
            error?.let { runOnUiThread { showError("Gagal mencari: $it") } }
        }
    }

    private fun loadKiosk(kioskId: String?) {
        setLoading(true)
        executor.execute {
            val result = runCatching { fetchKiosk(kioskId) }
                .recoverCatching { e ->
                    if (kioskId == null) {
                        // fallback: trending bisa diblokir untuk locale tertentu
                        fetchSearch("trending")
                    } else {
                        throw e
                    }
                }
            result.onSuccess { items -> runOnUiThread { showItems(items) } }
            result.onFailure { e -> runOnUiThread { showError("Gagal memuat: ${e.message}") } }
        }
    }

    @Suppress("UNCHECKED_CAST")
    private fun fetchKiosk(kioskId: String?): List<InfoItem> {
        val kioskList = ServiceList.YouTube.getKioskList()
        val extractor = if (kioskId == null) {
            kioskList.defaultKioskExtractor as KioskExtractor<InfoItem>
        } else {
            kioskList.getExtractorById(kioskId, null) as KioskExtractor<InfoItem>
        }
        extractor.fetchPage()
        return extractor.initialPage.items
    }

    private fun fetchSearch(query: String): List<InfoItem> {
        return SearchInfo.getInfo(
            ServiceList.YouTube,
            ServiceList.YouTube.searchQHFactory.fromQuery(query)
        ).relatedItems
    }

    private fun showItems(items: List<InfoItem>) {
        if (items.isEmpty()) {
            showError("Tidak ada video yang ditemukan")
            return
        }
        errorView.visibility = View.GONE
        progress.visibility = View.GONE
        adapter.setItems(items)
    }

    private fun setLoading(loading: Boolean) {
        errorView.visibility = View.GONE
        progress.visibility = if (loading) View.VISIBLE else View.GONE
    }

    private fun showError(message: String) {
        progress.visibility = View.GONE
        errorView.visibility = View.VISIBLE
        errorView.text = message
    }
}
