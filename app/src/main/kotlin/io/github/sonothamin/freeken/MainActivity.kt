package io.github.sonothamin.freeken

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import io.github.sonothamin.freeken.ui.home.HomeScreen
import io.github.sonothamin.freeken.ui.theme.FreekenTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            FreekenTheme {
                HomeScreen()
            }
        }
    }
}
