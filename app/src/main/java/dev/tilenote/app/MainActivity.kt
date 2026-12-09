package dev.tilenote.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import dev.tilenote.app.ui.TileNoteApp
import dev.tilenote.app.ui.WorkspaceViewModel

class MainActivity : ComponentActivity() {
    private val viewModel: WorkspaceViewModel by viewModels {
        WorkspaceViewModel.Factory(application)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent { TileNoteApp(viewModel) }
    }
}
