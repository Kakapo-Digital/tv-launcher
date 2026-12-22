package com.kakapodigital.tvlauncher

import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    private val model: HomeViewModel by viewModels()
    private var opening: Job? = null

    // onResume runs after the prompt closes and refreshes, so there's nothing to do here.
    private val askPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            HomeScreen(
                model = model,
                isHomeScreen = HomeButton.isOn,
                onAllowWatchNext = { askPermission.launch(READ_TV_LISTINGS) },
                onOpenLink = { packageName, link -> report(Apps.openLink(this, packageName, link)) },
                onOpenVideo = ::openVideo,
                onOpenApp = { report(Apps.open(this, it)) },
                onOpenSettings = { report(Apps.start(this, it.intent)) },
            )
        }
    }

    override fun onResume() {
        super.onResume()
        model.refresh(checkSelfPermission(READ_TV_LISTINGS) == PackageManager.PERMISSION_GRANTED)
    }

    /** The Home button, or opening the app again while it's running. */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        opening?.cancel()
        model.goToTop()
    }

    private fun openVideo(tile: Tile) {
        opening?.cancel()
        val pick = tile.pick ?: return report(Apps.openLink(this, tile.packageName, tile.link))
        // The lookup takes about a second, so show that the press was noticed.
        Toast.makeText(this, "Opening ${tile.title}…", Toast.LENGTH_SHORT).show()
        opening = lifecycleScope.launch {
            val link = TitleLinks.find(pick).orEmpty()
            // Not if they've gone somewhere else in the meantime.
            if (lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED)) report(Apps.openLink(this@MainActivity, tile.packageName, link))
        }
    }

    private fun report(opened: Boolean) {
        if (!opened) Toast.makeText(this, "Couldn't open that", Toast.LENGTH_SHORT).show()
    }
}
