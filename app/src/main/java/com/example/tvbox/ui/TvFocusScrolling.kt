package com.example.tvbox.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.BringIntoViewSpec
import androidx.compose.foundation.gestures.LocalBringIntoViewSpec
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import kotlin.math.absoluteValue

/**
 * 列表焦点滚动策略。
 *
 * Compose 1.8+ 把「焦点项如何滚进可视区」抽成了 BringIntoViewSpec：
 * 所有可滚动容器（LazyRow / LazyColumn / Scrollable）都会读 LocalBringIntoViewSpec。
 * 默认实现在 TV（有 FEATURE_LEANBACK）上已经按 30% pivot 滚动，这里显式接管，
 * 好处是：
 *   1. 焦点、滚动行为完全不依赖系统默认值，可调参数（pivot 比例、动画时长）；
 *   2. 出问题时能一行改回来。
 *
 * pivotFraction = 0.30 表示：焦点项的左/上边缘尽量停在容器 30% 处，
 * 这样上下都有内容预览，符合 TV 遥控器浏览习惯。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TvFocusScrolling(
    pivotFraction: Float = 0.30f,
    content: @Composable () -> Unit,
) {
    val spec = remember(pivotFraction) {
        TvPivotBringIntoViewSpec(pivotFraction = pivotFraction)
    }
    CompositionLocalProvider(LocalBringIntoViewSpec provides spec, content = content)
}

@OptIn(ExperimentalFoundationApi::class)
private class TvPivotBringIntoViewSpec(
    private val pivotFraction: Float,
) : BringIntoViewSpec {

    override fun calculateScrollDistance(offset: Float, size: Float, containerSize: Float): Float {
        if (containerSize <= 0f) return 0f

        val itemSize = size.absoluteValue
        val pivotTarget = pivotFraction * containerSize
        val spaceAfterPivot = containerSize - pivotTarget

        // 焦点项比容器还大，或者按 pivot 摆放会把它挤出尾部时，退化为「贴边对齐」。
        val targetLeadingEdge =
            if (itemSize <= containerSize && spaceAfterPivot < itemSize) {
                containerSize - itemSize
            } else {
                pivotTarget
            }

        return offset - targetLeadingEdge
    }
}
