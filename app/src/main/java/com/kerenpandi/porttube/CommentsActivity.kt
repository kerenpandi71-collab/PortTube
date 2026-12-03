package com.kerenpandi.porttube

import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.ListExtractor
import org.schabi.newpipe.extractor.Page
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.comments.CommentsExtractor
import org.schabi.newpipe.extractor.comments.CommentsInfoItem
import java.util.concurrent.Executors

class CommentsActivity : AppCompatActivity() {

    private lateinit var adapter: CommentAdapter
    private lateinit var rv: RecyclerView
    private lateinit var progress: View
    private lateinit var errorView: TextView
    private var commentsExtractor: CommentsExtractor<CommentsInfoItem>? = null
    private var nextPage: Page? = null
    @Volatile private var loadingMore = false
    private val executor = Executors.newSingleThreadExecutor()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_comments)

        rv = findViewById(R.id.rv_comments)
        progress = findViewById(R.id.progress_comments)
        errorView = findViewById(R.id.tv_error_comments)

        adapter = CommentAdapter()
        rv.layoutManager = LinearLayoutManager(this)
        rv.adapter = adapter

        rv.addOnScrollListener(object : RecyclerView.OnScrollListener() {
            override fun onScrolled(recyclerView: RecyclerView, dx: Int, dy: Int) {
                val lm = recyclerView.layoutManager as? LinearLayoutManager ?: return
                if (lm.findLastVisibleItemPosition() >= adapter.itemCount - 4) loadMore()
            }
        })

        findViewById<TextView>(R.id.btn_back).setOnClickListener { finish() }

        val url = intent.getStringExtra(EXTRA_URL)
        if (url.isNullOrEmpty()) {
            finish()
            return
        }
        load(url)
    }

    @Suppress("UNCHECKED_CAST")
    private fun load(videoUrl: String) {
        progress.visibility = View.VISIBLE
        errorView.visibility = View.GONE
        executor.execute {
            var error: String? = null
            try {
                val linkHandler = ServiceList.YouTube.commentsLHFactory.fromUrl(videoUrl)
                val ext = ServiceList.YouTube.getCommentsExtractor(linkHandler)
                    as CommentsExtractor<CommentsInfoItem>
                ext.fetchPage()
                val page = ext.initialPage
                commentsExtractor = ext
                nextPage = page.nextPage
                runOnUiThread {
                    progress.visibility = View.GONE
                    if (page.items.isEmpty()) {
                        showError("Belum ada komentar")
                    } else {
                        adapter.setItems(page.items)
                    }
                }
            } catch (e: Exception) {
                error = e.message ?: e.toString()
            }
            error?.let { runOnUiThread { showError("Gagal memuat komentar: $it") } }
        }
    }

    private fun loadMore() {
        if (loadingMore) return
        val page = nextPage ?: return
        loadingMore = true
        executor.execute {
            var result: ListExtractor.InfoItemsPage<CommentsInfoItem>? = null
            try {
                result = commentsExtractor?.getPage(page)
            } catch (_: Exception) {
            }
            runOnUiThread {
                loadingMore = false
                result?.let {
                    nextPage = if (it.hasNextPage()) it.nextPage else null
                    adapter.addItems(it.items)
                }
            }
        }
    }

    private fun showError(message: String) {
        progress.visibility = View.GONE
        errorView.visibility = View.VISIBLE
        errorView.text = message
    }

    companion object {
        const val EXTRA_URL = "extra_url"
    }
}
