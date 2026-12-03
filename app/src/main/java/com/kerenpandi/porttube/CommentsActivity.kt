package com.kerenpandi.porttube

import android.os.Bundle
import android.view.View
import android.widget.EditText
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.google.android.gms.auth.api.identity.AuthorizationRequest
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.api.Scope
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
    private var commentsExtractor: CommentsExtractor? = null
    private var nextPage: Page? = null
    @Volatile private var loadingMore = false
    private val executor = Executors.newSingleThreadExecutor()

    private var videoUrl: String? = null
    private var channelIdHint: String? = null
    private var pendingCommentText: String? = null

    private val authLauncher = registerForActivityResult(
        ActivityResultContracts.StartIntentSenderForResult()
    ) { res ->
        val data = res.data
        if (res.resultCode == RESULT_OK && data != null) {
            Identity.getAuthorizationClient(this)
                .getAuthorizationResultFromIntent(data)
                .addOnSuccessListener { r ->
                    val token = r.accessToken
                    val text = pendingCommentText
                    if (token.isNullOrEmpty()) {
                        toast("Login OK tapi token kosong")
                    } else if (text != null) {
                        postCommentNow(token, text)
                    }
                }
                .addOnFailureListener { toast("Login gagal: ${it.message}") }
        } else {
            toast("Login dibatalkan")
        }
        pendingCommentText = null
    }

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

        findViewById<TextView>(R.id.btn_post).setOnClickListener {
            val input = findViewById<EditText>(R.id.et_comment)
            val text = input.text.toString().trim()
            if (text.isEmpty()) {
                toast("Tulis dulu komentarnya")
                return@setOnClickListener
            }
            input.setText("")
            requestTokenAndPost(text)
        }

        videoUrl = intent.getStringExtra(EXTRA_URL)
        channelIdHint = intent.getStringExtra(EXTRA_CHANNEL_ID)
        if (videoUrl.isNullOrEmpty()) {
            finish()
            return
        }
        load(videoUrl!!)
    }

    // ===== posting komentar (YouTube Data API v3 + Google OAuth) =====

    private fun requestTokenAndPost(text: String) {
        pendingCommentText = text
        toast("Minta izin login Google...")
        val request = AuthorizationRequest.builder()
            .setRequestedScopes(listOf(Scope(SCOPE_YOUTUBE)))
            .build()
        Identity.getAuthorizationClient(this)
            .authorize(request)
            .addOnSuccessListener { result ->
                if (result.hasResolution()) {
                    val pi = result.pendingIntent
                    if (pi != null) {
                        authLauncher.launch(IntentSenderRequest.Builder(pi.intentSender).build())
                    } else {
                        toast("Tidak bisa meminta izin Google")
                        pendingCommentText = null
                    }
                } else {
                    val token = result.accessToken
                    val text2 = pendingCommentText
                    if (token.isNullOrEmpty() || text2 == null) {
                        toast("Token tidak didapat")
                    } else {
                        postCommentNow(token, text2)
                    }
                }
            }
            .addOnFailureListener {
                toast("Gagal login Google: ${it.message}")
                pendingCommentText = null
            }
    }

    private fun postCommentNow(token: String, text: String) {
        toast("Mengirim komentar...")
        val url = videoUrl
        executor.execute {
            val err = YouTubeCommentApi.postComment(
                token, videoIdOf(url ?: ""), channelIdHint, text
            )
            runOnUiThread {
                if (err == null) {
                    toast("Komentar terkirim \u2705")
                    url?.let { load(it) }
                } else {
                    toast(err)
                }
            }
        }
    }

    // ===== membaca komentar (NewPipe Extractor) =====

    @Suppress("UNCHECKED_CAST")
    private fun load(videoUrl: String) {
        progress.visibility = View.VISIBLE
        errorView.visibility = View.GONE
        executor.execute {
            var error: String? = null
            try {
                val linkHandler = ServiceList.YouTube.commentsLHFactory.fromUrl(videoUrl)
                val ext = ServiceList.YouTube.getCommentsExtractor(linkHandler)
                    as CommentsExtractor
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

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_LONG).show()

    private fun videoIdOf(url: String): String {
        val patterns = listOf("[?&]v=([\\w-]{11})", "youtu\\.be/([\\w-]{11})", "/shorts/([\\w-]{11})")
        for (p in patterns) {
            val m = Regex(p).find(url)
            if (m != null) return m.groupValues[1]
        }
        return ""
    }

    companion object {
        const val EXTRA_URL = "extra_url"
        const val EXTRA_CHANNEL_ID = "extra_channel_id"
        const val SCOPE_YOUTUBE = "https://www.googleapis.com/auth/youtube.force-ssl"
    }
}
