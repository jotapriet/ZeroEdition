package com.example.zeroedition

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import com.example.zeroedition.ui.EditionApp
import com.example.zeroedition.ui.model.HubViewModel
import com.example.zeroedition.ui.model.AppUpdateViewModel
import kotlinx.coroutines.launch
import org.koin.androidx.viewmodel.ext.android.viewModel

class MainActivity : ComponentActivity() {
    private val hub: HubViewModel by viewModel()
    private val updates: AppUpdateViewModel by viewModel()
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { EditionApp(hub, updates) }
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.STARTED) { hub.foreground() } }
        lifecycleScope.launch { repeatOnLifecycle(Lifecycle.State.STARTED) { updates.foreground() } }
    }
}
