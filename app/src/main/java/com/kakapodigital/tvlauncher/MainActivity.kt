package com.kakapodigital.tvlauncher

import android.content.pm.PackageManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels

class MainActivity : ComponentActivity() {
    private val model: HomeViewModel by viewModels()

    // onResume runs after the prompt closes and refreshes, so there's nothing to do here.
    private val askPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {}

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            HomeScreen(
                model = model,
                onAllowWatchNext = { askPermission.launch(READ_TV_LISTINGS) },
                onOpenLink = { packageName, link -> report(Apps.openLink(this, packageName, link)) },
                onOpenApp = { report(Apps.open(this, it)) },
            )
        }
    }

    override fun onResume() {
        super.onResume()
        model.refresh(checkSelfPermission(READ_TV_LISTINGS) == PackageManager.PERMISSION_GRANTED)
    }

    private fun report(opened: Boolean) {
        if (!opened) Toast.makeText(this, "Couldn't open that", Toast.LENGTH_SHORT).show()
    }
}
