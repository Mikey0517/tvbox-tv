package com.example.tvbox.ui

import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.focus.FocusRequester

/**
 * 请求焦点的一个健壮版本。
 *
 * LazyRow / LazyColumn 的子项是懒加载的：切换分类的那一帧里，新列表的子项可能还没
 * attach 完，此时 requestFocus() 会抛 IllegalStateException（节点未 attach）或被静默忽略，
 * 表现就是「焦点留在分类上，没进列表」。
 *
 * 这里按帧重试：只要目标节点还没拿到焦点，就等下一帧再试，最多 maxFrames 帧。
 * requestFocus() 本身返回 Boolean，可以直接用返回值判断是否成功。
 */
suspend fun requestFocusWhenReady(requester: FocusRequester, maxFrames: Int = 20): Boolean {
    repeat(maxFrames) {
        withFrameNanos { }
        val focused = runCatching { requester.requestFocus() }.getOrDefault(false)
        if (focused) return true
    }
    return false
}
