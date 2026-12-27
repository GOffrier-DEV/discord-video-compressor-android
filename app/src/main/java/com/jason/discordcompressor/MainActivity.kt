package com.jason.discordcompressor

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.core.content.IntentCompat
import com.jason.discordcompressor.ui.CompressorApp
import com.jason.discordcompressor.ui.theme.DiscordCompressorTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val sharedVideoUri = extractSharedVideoUri(intent)

        setContent {
            DiscordCompressorTheme {
                Surface(modifier = Modifier.fillMaxSize()) {
                    CompressorApp(initialUri = sharedVideoUri)
                }
            }
        }
    }

    /**
     * When launched from the system share sheet (Gallery/Photos "Share" into this app),
     * pull the shared video out of ACTION_SEND's EXTRA_STREAM. Returns null on a normal
     * launcher launch, in which case the app starts on its own file picker instead.
     */
    private fun extractSharedVideoUri(intent: Intent): Uri? {
        if (intent.action != Intent.ACTION_SEND) return null
        if (intent.type?.startsWith("video/") != true) return null
        return IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
    }
}
