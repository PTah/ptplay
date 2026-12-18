package ru.ptplay.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import ru.ptplay.app.ui.PtPlayRoot
import ru.ptplay.app.ui.theme.PtPlayTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            PtPlayTheme {
                PtPlayRoot()
            }
        }
    }
}
