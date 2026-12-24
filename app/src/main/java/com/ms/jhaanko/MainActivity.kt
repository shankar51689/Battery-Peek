package com.ms.jhaanko

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.ms.jhaanko.ui.HomeRoute
import com.ms.jhaanko.ui.JhaankoTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        setContent {
            JhaankoTheme {
                HomeRoute()
            }
        }
    }
}
