package com.music.bitchord

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.viewModels
import androidx.core.view.WindowCompat
import com.music.bitchord.data.listentogether.JamInviteLink
import com.music.bitchord.playback.MusicLink
import com.music.bitchord.playback.PlayerDeepLink
import com.music.bitchord.playback.rememberMediaController
import com.music.bitchord.playback.rememberPlayerState
import com.music.bitchord.ui.MainViewModel
import com.music.bitchord.ui.theme.BitChordTheme
import com.music.bitchord.ui.tv.TvApp
import com.music.bitchord.ui.tv.display.TvRefreshRateController
import com.music.bitchord.ui.tv.theme.BitChordTvTheme

/**
 * Dedicated TV Activity for Android TV, Google TV, and Fire TV devices.
 * Launched via `android.intent.category.LEANBACK_LAUNCHER`.
 */
class TvActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Attach TV Refresh Rate and Display Controller
        TvRefreshRateController.attach(this)

        // Make window full edge-to-edge for 1080p/4K television screens
        WindowCompat.setDecorFitsSystemWindows(window, false)
        window.addFlags(WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS)

        setContent {
            BitChordTvTheme {
                // The phone's Material theme too, so the components shared with
                // it (lyrics, mood sleeves) are set in SF Pro on its type scale.
                BitChordTheme(darkTheme = true) {
                    val mediaController = rememberMediaController()
                    val playerState = rememberPlayerState(mediaController)

                    TvApp(
                        viewModel = viewModel,
                        mediaController = mediaController,
                        playerState = playerState,
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        consumeLinks(intent)
    }

    private fun consumeLinks(intent: Intent) {
        PlayerDeepLink.consume(intent)
        JamInviteLink.consume(intent)
        MusicLink.consume(intent)
    }

    private var isShuttingDown = false

    private fun shutdownAndExit() {
        if (isShuttingDown) return
        isShuttingDown = true
        runCatching {
            val future = androidx.media3.session.MediaController.Builder(
                applicationContext,
                androidx.media3.session.SessionToken(
                    applicationContext,
                    android.content.ComponentName(
                        applicationContext,
                        com.music.bitchord.playback.PlaybackService::class.java,
                    ),
                ),
            ).buildAsync()
            future.addListener({
                runCatching { future.get().run { stop(); release() } }
            }, androidx.core.content.ContextCompat.getMainExecutor(applicationContext))
        }
        runCatching {
            stopService(Intent(applicationContext, com.music.bitchord.playback.PlaybackService::class.java))
        }
        runCatching { finishAndRemoveTask() }
        android.os.Handler(android.os.Looper.getMainLooper()).postDelayed({
            android.os.Process.killProcess(android.os.Process.myPid())
        }, 250)
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        // Exit completely when leaving via the TV Home button so no background
        // threads or RAM stay tied up on low-memory 32-bit TCL TVs.
        shutdownAndExit()
    }

    override fun onDestroy() {
        if (isFinishing && !isShuttingDown) {
            shutdownAndExit()
        }
        super.onDestroy()
        TvRefreshRateController.detach()
    }
}
