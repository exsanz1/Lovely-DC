package com.ldrwidget.app

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import com.ldrwidget.app.ui.navigation.LdrAppRoot
import com.ldrwidget.app.ui.theme.LdrCoupleTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        val container = (application as LdrApplication).container

        setContent {
            LdrCoupleTheme {
                LdrAppRoot(container = container)
            }
        }
    }
}
