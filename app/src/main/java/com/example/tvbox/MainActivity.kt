package com.example.tvbox

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import com.example.tvbox.ui.TvBoxApp
import com.example.tvbox.ui.theme.TvBoxTheme

/**
 * 单 Activity + Compose for TV。
 * TV 端不要用 AppCompat / Leanback Fragment，全部由 Compose 接管。
 */
class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 全屏：进入 App 就隐藏系统状态栏/导航栏，从边缘上滑可临时唤出
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            hide(WindowInsetsCompat.Type.systemBars())
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        }

        setContent {
            TvBoxTheme {
                TvBoxApp()
            }
        }
    }
}
