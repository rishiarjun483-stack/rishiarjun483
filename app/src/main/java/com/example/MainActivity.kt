package com.example

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.example.core.AiraAppContainer
import com.example.core.configureAppCheck
import com.example.ui.AiraApp
import com.example.ui.theme.AiraTheme

class MainActivity : ComponentActivity() {

    private lateinit var appContainer: AiraAppContainer

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // STEP 1: Configure Firebase App Check with launch intent before UI or ViewModels.
        configureAppCheck(this, intent)

        appContainer = AiraAppContainer(this)

        enableEdgeToEdge()
        setContent {
            AiraTheme {
                AiraApp(container = appContainer)
            }
        }
    }

    override fun onDestroy() {
        if (isFinishing && ::appContainer.isInitialized) {
            appContainer.voiceAssistantManager.release()
        }
        super.onDestroy()
    }
}
