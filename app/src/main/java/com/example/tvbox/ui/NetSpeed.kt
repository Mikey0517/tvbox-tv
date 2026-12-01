package com.example.tvbox.ui

import android.net.TrafficStats
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import kotlinx.coroutines.delay

/**
 * 实时下载速度（KB/s）。
 *
 * 为什么用 TrafficStats 而不是播放器的下载统计：ExoPlayer 的
 * AnalyticsListener 里没有现成的"当前速率"，而 TrafficStats 的
 * totalRxBytes 差值是系统级计数，播放器、封面、spider 的流量都算，
 * 用来做「缓冲中显示网速」这种提示足够了，而且零依赖。
 */
@Composable
fun rememberNetworkSpeedKb(active: Boolean = true, intervalMs: Long = 1000L): Int {
    var speedKb by remember { mutableIntStateOf(0) }
    LaunchedEffect(active) {
        if (!active) {
            speedKb = 0
            return@LaunchedEffect
        }
        var last = TrafficStats.getTotalRxBytes()
        while (true) {
            delay(intervalMs)
            val now = TrafficStats.getTotalRxBytes()
            val delta = now - last
            last = now
            speedKb = if (delta <= 0) 0 else (delta / 1024L).toInt()
        }
    }
    return speedKb
}

/** KB/s -> 可读文本。 */
fun formatSpeed(kb: Int): String = when {
    kb <= 0 -> "0 KB/s"
    kb < 1024 -> kb.toString() + " KB/s"
    else -> String.format("%.1f MB/s", kb / 1024f)
}
