package com.axil.vlcplayer

import android.Manifest
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.ActivityInfo
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.OpenableColumns
import android.util.Rational
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.lifecycleScope
import com.axil.vlcplayer.data.MediaLibraryRepository
import com.axil.vlcplayer.model.VideoItem
import com.axil.vlcplayer.nativebridge.*
import com.axil.vlcplayer.player.VlcPlaybackEngine
import com.axil.vlcplayer.ui.LibraryScreen
import com.axil.vlcplayer.ui.PlayerScreen
import com.axil.vlcplayer.ui.theme.AxilVlcTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private lateinit var playbackEngine: VlcPlaybackEngine
    private lateinit var libraryRepository: MediaLibraryRepository

    private var videos by mutableStateOf<List<VideoItem>>(emptyList())
    private var hasStoragePermission by mutableStateOf(false)
    private var inPlayerScreen by mutableStateOf(false)
    private var isInPip by mutableStateOf(false)

    private val storagePermission: String
        get() = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            Manifest.permission.READ_MEDIA_VIDEO
        } else {
            Manifest.permission.READ_EXTERNAL_STORAGE
        }

    private val permissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasStoragePermission = granted
        if (granted) refreshVideos()
    }

    private val openVideoLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            try {
                contentResolver.takePersistableUriPermission(
                    uri,
                    Intent.FLAG_GRANT_READ_URI_PERMISSION
                )
            } catch (_: SecurityException) {
            }
            openUriInPlayer(uri)
        }
    }

    private val openSubtitleLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            playbackEngine.addExternalSubtitle(uri)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Enable HDR color mode & keep screen awake for 8K HDR 60fps playback
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            window.colorMode = ActivityInfo.COLOR_MODE_HDR
        }
        // Request highest available 60Hz+ display refresh rate for smooth 60fps video pacing
        val lp = window.attributes
        lp.preferredRefreshRate = 60f
        window.attributes = lp

        playbackEngine = VlcPlaybackEngine(this)
        libraryRepository = MediaLibraryRepository(this)

        hasStoragePermission = ContextCompat.checkSelfPermission(
            this, storagePermission
        ) == PackageManager.PERMISSION_GRANTED
        if (hasStoragePermission) {
            refreshVideos()
        }

        handleIncomingIntent(intent)

        setContent {
            AxilVlcTheme {
                val playerState by playbackEngine.uiState.collectAsState()

                BackHandler(enabled = inPlayerScreen) {
                    playbackEngine.pause()
                    inPlayerScreen = false
                }

                LaunchedEffect(inPlayerScreen) {
                    setImmersiveMode(inPlayerScreen)
                }

                // Match display refresh rate to video cadence via native Axil engine
                LaunchedEffect(inPlayerScreen, playerState.telemetry.fps) {
                    if (inPlayerScreen) {
                        val maxHz = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                            display?.supportedModes?.maxOfOrNull { it.refreshRate }?.toInt() ?: 60
                        } else {
                            60
                        }
                        val targetHz = AxilEngine.optimalDisplayRefreshHz(
                            playerState.telemetry.fps,
                            maxHz
                        )
                        val attrs = window.attributes
                        if (attrs.preferredRefreshRate != targetHz) {
                            attrs.preferredRefreshRate = targetHz
                            window.attributes = attrs
                        }
                    }
                }

                if (inPlayerScreen) {
                    PlayerScreen(
                        engine = playbackEngine,
                        state = playerState,
                        isInPipMode = isInPip,
                        onBack = {
                            playbackEngine.pause()
                            inPlayerScreen = false
                        },
                        onEnterPip = { enterPipIfSupported() },
                        onPickExternalSubtitle = {
                            openSubtitleLauncher.launch(arrayOf("*/*"))
                        }
                    )
                } else {
                    LibraryScreen(
                        videos = videos,
                        hasStoragePermission = hasStoragePermission,
                        onRequestPermission = { permissionLauncher.launch(storagePermission) },
                        onRefreshVideos = { refreshVideos() },
                        onPickLocalFile = { openVideoLauncher.launch(arrayOf("video/*", "*/*")) },
                        onPlayVideo = { item ->
                            inPlayerScreen = true
                            playbackEngine.openMedia(item.uri, item.title, item.containerFormat)
                        },
                        onPlayStreamUrl = { url, title ->
                            inPlayerScreen = true
                            playbackEngine.openMedia(Uri.parse(url), title)
                        }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent?.action == Intent.ACTION_VIEW) {
            intent.data?.let { openUriInPlayer(it) }
        }
    }

    private fun openUriInPlayer(uri: Uri) {
        val title = resolveDisplayName(uri)
        val container = libraryRepository.sniffUriContainer(uri, title)
        inPlayerScreen = true
        playbackEngine.openMedia(uri, title, container)
    }

    private fun resolveDisplayName(uri: Uri): String {
        try {
            contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) {
                        c.getString(idx)?.let { return it }
                    }
                }
            }
        } catch (_: Exception) {
        }
        return uri.lastPathSegment ?: "Video"
    }

    private fun refreshVideos() {
        lifecycleScope.launch {
            videos = libraryRepository.scanDeviceVideos()
        }
    }

    private fun enterPipIfSupported() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
        ) {
            val params = PictureInPictureParams.Builder()
                .setAspectRatio(Rational(16, 9))
                .build()
            enterPictureInPictureMode(params)
        }
    }

    override fun onPictureInPictureModeChanged(isInPictureInPictureMode: Boolean) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode)
        isInPip = isInPictureInPictureMode
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (inPlayerScreen && playbackEngine.uiState.value.isPlaying) {
            enterPipIfSupported()
        }
    }

    private fun setImmersiveMode(enabled: Boolean) {
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        controller.isAppearanceLightStatusBars = !enabled
        controller.isAppearanceLightNavigationBars = !enabled
        if (enabled) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    override fun onStop() {
        super.onStop()
        if (!isInPip) {
            playbackEngine.pause()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        playbackEngine.release()
    }
}
