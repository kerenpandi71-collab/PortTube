package com.kerenpandi.porttube

import android.app.PictureInPictureParams
import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.util.Rational
import android.view.View
import android.widget.TextView
import android.widget.Toast
import androidx.appcompat.app.AppCompatActivity
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import org.schabi.newpipe.extractor.channel.ChannelInfoItem
import org.schabi.newpipe.extractor.playlist.PlaylistInfoItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.dash.DashMediaSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import androidx.media3.ui.PlayerView
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import org.schabi.newpipe.extractor.InfoItem
import org.schabi.newpipe.extractor.ServiceList
import org.schabi.newpipe.extractor.stream.StreamInfo
import java.util.concurrent.Executors

@UnstableApi
class PlayerActivity : AppCompatActivity() {

    private var player: ExoPlayer? = null
    private lateinit var playerView: PlayerView
    private lateinit var titleView: TextView
    private lateinit var metaView: TextView
    private lateinit var progress: View
    private lateinit var errorView: TextView
    private var videoUrl: String? = null
    private var currentUploaderUrl: String? = null
    private var currentVideoId: String = ""
    private var playStateListener: Player.Listener? = null
    private val executor = Executors.newSingleThreadExecutor()

    private lateinit var btnLike: TextView
    private lateinit var btnSubscribe: TextView

    // WAJIB property (bukan lazy) supaya activity-result launcher terdaftar sebelum RESUMED
    private val googleAuth = GoogleAuthDelegate(this)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_player)

        playerView = findViewById(R.id.player_view)
        titleView = findViewById(R.id.tv_player_title)
        metaView = findViewById(R.id.tv_player_meta)
        progress = findViewById(R.id.player_progress)
        errorView = findViewById(R.id.tv_player_error)

        btnLike = findViewById(R.id.btn_like)
        btnSubscribe = findViewById(R.id.btn_subscribe)
        btnLike.setOnClickListener { onLikeClicked() }
        findViewById<TextView>(R.id.btn_share).setOnClickListener { onShareClicked() }
        btnSubscribe.setOnClickListener { toggleSubscribe() }
        findViewById<TextView>(R.id.btn_channel).setOnClickListener { openChannel() }

        handleIntent(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    private fun handleIntent(intent: Intent) {
        var url = intent.getStringExtra(EXTRA_URL)
        if (url == null) {
            val data = intent.data?.toString()
            if (data != null && (data.contains("youtube.com") || data.contains("youtu.be"))) {
                url = data
            }
        }
        if (url.isNullOrEmpty()) {
            finish()
            return
        }
        titleView.text = intent.getStringExtra(EXTRA_TITLE) ?: ""
        videoUrl = url
        findViewById<View>(R.id.btn_comments).setOnClickListener {
            val canonical = videoUrl?.let { canonicalWatchUrl(it) } ?: videoUrl
            if (canonical != null) {
                val intent = Intent(this, CommentsActivity::class.java)
                intent.putExtra(CommentsActivity.EXTRA_URL, canonical)
                currentUploaderUrl?.let { intent.putExtra(CommentsActivity.EXTRA_CHANNEL_ID, it) }
                startActivity(intent)
            }
        }
        loadVideo(url)
    }

    private fun loadVideo(url: String) {
        progress.visibility = View.VISIBLE
        errorView.visibility = View.GONE
        executor.execute {
            var error: String? = null
            try {
                val info = StreamInfo.getInfo(ServiceList.YouTube, url)
                runOnUiThread {
                    titleView.text = info.name
                    currentUploaderUrl = info.uploaderUrl
                    currentVideoId = videoIdOf(url)
                    refreshLikeUi()
                    refreshSubscribeUi()
                    val views = if (info.viewCount > 0) VideoAdapter.formatViews(info.viewCount) + " ditonton" else ""
                    metaView.text = listOfNotNull(info.uploaderName, views.ifEmpty { null })
                        .joinToString(" · ")
                    metaView.setOnClickListener {
                        val up = info.uploaderUrl
                        if (!up.isNullOrEmpty()) {
                            val intent = Intent(this@PlayerActivity, ChannelActivity::class.java)
                            intent.putExtra(ChannelActivity.EXTRA_URL, up)
                            startActivity(intent)
                        }
                    }
                    setupRelated(info.relatedItems)
                    setupPlayer(info)
                }
            } catch (e: Exception) {
                error = e.message ?: e.toString()
            }
            error?.let { runOnUiThread { showError(it) } }
        }
    }

    private fun setupPlayer(info: StreamInfo) {
        player = PlayerHolder.get(this)
        playerView.player = player
        // hapus listener lama supaya tidak menumpuk di player singleton
        playStateListener?.let { player?.removeListener(it) }
        val listener = object : Player.Listener {
            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED || playbackState == Player.STATE_IDLE) {
                    PlaybackService.stop(this@PlayerActivity)
                }
            }
        }
        playStateListener = listener
        player?.addListener(listener)

        val httpFactory = DefaultHttpDataSource.Factory()
            .setUserAgent("Mozilla/5.0 (Linux; Android 12; SM-G991B) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Mobile Safari/537.36")
            .setAllowCrossProtocolRedirects(true)
            .setDefaultRequestProperties(mapOf("Origin" to "https://www.youtube.com"))
        val dataSourceFactory = DefaultDataSource.Factory(this, httpFactory)

        val mediaItem: MediaItem
        val mediaSource: MediaSource

        if (!info.hlsUrl.isNullOrEmpty()) {
            mediaItem = MediaItem.Builder()
                .setUri(info.hlsUrl)
                .setMimeType(MimeTypes.APPLICATION_M3U8)
                .build()
            mediaSource = HlsMediaSource.Factory(dataSourceFactory).createMediaSource(mediaItem)
        } else if (!info.dashMpdUrl.isNullOrEmpty()) {
            mediaItem = MediaItem.Builder()
                .setUri(info.dashMpdUrl)
                .setMimeType(MimeTypes.APPLICATION_MPD)
                .build()
            mediaSource = DashMediaSource.Factory(dataSourceFactory).createMediaSource(mediaItem)
        } else {
            val streams = info.videoStreams.filter { !it.content.isNullOrEmpty() }
            val best = streams.filter { !it.isVideoOnly }.maxByOrNull { it.height }
                ?: streams.maxByOrNull { it.height }
                ?: info.audioStreams.firstOrNull { !it.content.isNullOrEmpty() }
            if (best == null || best.content.isNullOrEmpty()) {
                showError("Tidak ada stream video yang tersedia")
                return
            }
            mediaItem = MediaItem.fromUri(best.content)
            mediaSource = ProgressiveMediaSource.Factory(dataSourceFactory)
                .createMediaSource(mediaItem)
        }

        player?.setMediaSource(mediaSource)
        player?.prepare()
        player?.playWhenReady = true
        progress.visibility = View.GONE
        PlaybackService.start(this, info.name)
    }

    // ===== aksi ala YouTube: like / share / subscribe / channel =====

    private fun videoIdOf(url: String): String {
        val patterns = listOf("[?&]v=([\\w-]{11})", "youtu\\.be/([\\w-]{11})", "/shorts/([\\w-]{11})")
        for (p in patterns) {
            val m = Regex(p).find(url)
            if (m != null) return m.groupValues[1]
        }
        return ""
    }

    private fun likePrefs() = getSharedPreferences("porttube_likes", MODE_PRIVATE)

    private fun isLiked(): Boolean {
        if (currentVideoId.isEmpty()) return false
        return likePrefs().getStringSet("videos", emptySet())?.contains(currentVideoId) == true
    }

    private fun refreshLikeUi() {
        btnLike.text = if (isLiked()) "\ud83d\udc4d Disukai" else "\ud83d\udc4d Like"
    }

    private fun onLikeClicked() {
        if (isLiked()) {
            toast("Video ini sudah kamu sukai")
            return
        }
        toast("Minta izin login Google...")
        googleAuth.requestToken { token ->
            if (token == null) {
                toast("Login dibatalkan atau gagal")
                return@requestToken
            }
            val vid = currentVideoId
            executor.execute {
                val err = YouTubeActions.likeVideo(token, vid)
                runOnUiThread {
                    if (err == null) {
                        val set = HashSet(likePrefs().getStringSet("videos", emptySet()) ?: emptySet())
                        set.add(vid)
                        likePrefs().edit().putStringSet("videos", set).apply()
                        refreshLikeUi()
                        toast("Terima kasih sudah like \u2705")
                    } else {
                        toast(err)
                    }
                }
            }
        }
    }

    private fun onShareClicked() {
        val url = videoUrl ?: return
        val send = Intent(Intent.ACTION_SEND)
        send.type = "text/plain"
        send.putExtra(Intent.EXTRA_TEXT, url)
        startActivity(Intent.createChooser(send, "Bagikan video"))
    }

    private fun subscribePrefs() = getSharedPreferences("porttube_subs", MODE_PRIVATE)

    private fun isSubscribedHere(): Boolean {
        val up = currentUploaderUrl ?: return false
        return subscribePrefs().getStringSet("channels", emptySet())?.contains(up) == true
    }

    private fun refreshSubscribeUi() {
        if (isSubscribedHere()) {
            btnSubscribe.text = "\u2713 DISUBSCRIBE"
            btnSubscribe.setBackgroundResource(R.drawable.bg_btn_dark)
            btnSubscribe.setTextColor(getColor(R.color.text_primary))
        } else {
            btnSubscribe.text = "SUBSCRIBE"
            btnSubscribe.setBackgroundResource(R.drawable.bg_btn_red)
            btnSubscribe.setTextColor(getColor(android.R.color.white))
        }
    }

    private fun toggleSubscribe() {
        val up = currentUploaderUrl
        if (up.isNullOrEmpty()) {
            toast("Channel belum termuat, coba lagi sebentar")
            return
        }
        val set = HashSet(subscribePrefs().getStringSet("channels", emptySet()) ?: emptySet())
        if (set.contains(up)) {
            set.remove(up)
            toast("Berhenti mengikuti channel")
        } else {
            set.add(up)
            toast("Subscribe \u2705 Lihat tab Langganan")
        }
        subscribePrefs().edit().putStringSet("channels", set).apply()
        refreshSubscribeUi()
    }

    private fun openChannel() {
        val up = currentUploaderUrl
        if (up.isNullOrEmpty()) {
            toast("Channel belum termuat, coba lagi sebentar")
            return
        }
        val intent = Intent(this, ChannelActivity::class.java)
        intent.putExtra(ChannelActivity.EXTRA_URL, up)
        startActivity(intent)
    }

    private fun toast(msg: String) = Toast.makeText(this, msg, Toast.LENGTH_LONG).show()

    private fun canonicalWatchUrl(raw: String): String? {
        val patterns = listOf(
            Regex("[?&]v=([A-Za-z0-9_-]{11})"),
            Regex("youtu\\.be/([A-Za-z0-9_-]{11})"),
            Regex("/shorts/([A-Za-z0-9_-]{11})")
        )
        for (p in patterns) {
            val m = p.find(raw)
            if (m != null) return "https://www.youtube.com/watch?v=" + m.groupValues[1]
        }
        return null
    }

    private fun setupRelated(items: List<InfoItem>) {
        val rv = findViewById<RecyclerView>(R.id.rv_related)
        if (rv.adapter == null) {
            rv.layoutManager = LinearLayoutManager(this)
            rv.adapter = VideoAdapter { item ->
                if (item is PlaylistInfoItem) {
                    // playlist belum didukung, abaikan
                } else if (item is ChannelInfoItem) {
                    val intent = Intent(this, ChannelActivity::class.java)
                    intent.putExtra(ChannelActivity.EXTRA_URL, item.url)
                    startActivity(intent)
                } else {
                    val intent = Intent(this, PlayerActivity::class.java)
                    intent.putExtra(EXTRA_URL, item.url)
                    intent.putExtra(EXTRA_TITLE, item.name)
                    startActivity(intent)
                }
            }
        }
        (rv.adapter as VideoAdapter).setItems(items)
    }

    private fun showError(message: String) {
        progress.visibility = View.GONE
        errorView.visibility = View.VISIBLE
        errorView.text = message
    }

    override fun onDestroy() {
        super.onDestroy()
        playerView.player = null
        if (isFinishing) {
            player?.stop()
            PlaybackService.stop(this)
        }
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        // keluar dari aplikasi saat video jalan -> masuk mode mini player (PiP)
        minimizeToPip()
    }

    // tekan back saat video jalan -> video jadi mini player melayang + pindah ke Beranda
    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (Build.VERSION.SDK_INT >= 26 && player?.isPlaying == true && !isInPictureInPictureMode) {
            minimizeToPip()
            val home = Intent(this, MainActivity::class.java)
            home.addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            startActivity(home)
            return
        }
        super.onBackPressed()
    }

    private fun minimizeToPip() {
        if (Build.VERSION.SDK_INT >= 26 && player?.isPlaying == true &&
            packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_PICTURE_IN_PICTURE)
        ) {
            try {
                val params = PictureInPictureParams.Builder()
                    .setAspectRatio(Rational(16, 9))
                    .build()
                enterPictureInPictureMode(params)
            } catch (_: Exception) {
            }
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean, newConfig: android.content.res.Configuration) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        // sembunyikan kontrol saat mini player, tampilkan lagi saat fullscreen
        playerView.useController = !isInPictureInPictureMode
    }

    companion object {
        const val EXTRA_URL = "extra_url"
        const val EXTRA_TITLE = "extra_title"
    }
}
