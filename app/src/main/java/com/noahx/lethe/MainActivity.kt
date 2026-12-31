package com.noahx.lethe

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.noahx.lethe.ui.LetheRoot
import com.noahx.lethe.ui.theme.LetheTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            LetheTheme {
                LetheRoot()
            }
        }
    }
}

