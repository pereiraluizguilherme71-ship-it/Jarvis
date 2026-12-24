package com.luiz.jarvis

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.viewmodel.compose.viewModel
import com.luiz.jarvis.core.JarvisController
import com.luiz.jarvis.ui.JarvisApp
import com.luiz.jarvis.ui.JarvisTheme

/** Só a porta de entrada. A lógica vive em core/ui/ai/voice/tools/data. */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            JarvisTheme {
                val controller: JarvisController = viewModel()
                JarvisApp(controller)
            }
        }
    }
}
