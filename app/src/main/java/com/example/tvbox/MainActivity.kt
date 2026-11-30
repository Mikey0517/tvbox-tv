package com.example.tvbox

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import com.example.tvbox.ui.TvBoxApp
import com.example.tvbox.ui.theme.TvBoxTheme

/**
 * 单 Activity + Compose for TV。
 * TV 端不要用 AppCompat / Leanback Fragment，全部由 Compose 接管。
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            TvBoxTheme {
                TvBoxApp()
            }
        }
    }
}
