package com.lexiang.tv.tool

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.lexiang.tv.tool.ui.LexiangApp
import com.lexiang.tv.tool.ui.ThemeSettings

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Resolve the saved theme (or system night mode) before the first composition.
        ThemeSettings.load(this)
        setContent { LexiangApp() }
    }
}
