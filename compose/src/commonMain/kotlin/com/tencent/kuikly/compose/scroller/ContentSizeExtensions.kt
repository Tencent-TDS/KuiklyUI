/*
 * Tencent is pleased to support the open source community by making KuiklyUI
 * available.
 * Copyright (C) 2025 Tencent. All rights reserved.
 * Licensed under the License of KuiklyUI;
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 * https://github.com/Tencent-TDS/KuiklyUI/blob/main/LICENSE
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.tencent.kuikly.compose.scroller

import androidx.compose.runtime.snapshots.Snapshot
import com.tencent.kuikly.compose.foundation.ScrollState
import com.tencent.kuikly.compose.foundation.gestures.Orientation
import com.tencent.kuikly.compose.foundation.gestures.ScrollableState
import com.tencent.kuikly.compose.foundation.layout.PaddingValues
import com.tencent.kuikly.compose.foundation.lazy.LazyListState
import com.tencent.kuikly.compose.foundation.lazy.grid.LazyGridState
import com.tencent.kuikly.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import com.tencent.kuikly.compose.foundation.drawer.DrawerInternalPagerState
import com.tencent.kuikly.compose.foundation.pager.PagerState
import com.tencent.kuikly.compose.foundation.pager.ScrollViewOffsetAlignmentCancellation
import com.tencent.kuikly.compose.foundation.pager.calculateNewMaxScrollOffset
import com.tencent.kuikly.compose.foundation.pager.mainAxisViewportSize
import com.tencent.kuikly.compose.gestures.KuiklyScrollInfo
import com.tencent.kuikly.compose.scroller.ScrollableStateConstants.DEFAULT_CONTENT_SIZE
import com.tencent.kuikly.compose.ui.unit.Dp
import com.tencent.kuikly.compose.ui.unit.LayoutDirection
import com.tencent.kuikly.compose.ui.util.fastSumBy
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Calculate content size
 */
internal fun ScrollableState.calculateContentSize(): Int {
    val previousExact = kuiklyInfo.realContentSize
    kuiklyInfo.realContentSize = null
    val density = kuiklyInfo.getDensity()
    val minSize = (ScrollableStateConstants.DEFAULT_CONTENT_SIZE * density).toInt()

    val scrollView = kuiklyInfo.scrollView ?: return minSize

    val contentSize = if (kuiklyInfo.orientation == Orientation.Vertical) {
        scrollView.contentView?.renderView?.currentFrame?.height ?: ScrollableStateConstants.DEFAULT_CONTENT_SIZE.toFloat()
    } else {
        scrollView.contentView?.renderView?.currentFrame?.width ?: ScrollableStateConstants.DEFAULT_CONTENT_SIZE.toFloat()
    } * density

    val viewportSize = kuiklyInfo.viewportSize

    // Return exact content height if total compose container height can be calculated
    val realContentSize = totalContentSize()
    if (realContentSize != null) {
        // Compensate for Modifier padding shrinking Compose internal viewport relative to native viewport
        val composeViewport = composeViewportMainAxisSize() ?: viewportSize
        val viewportDelta = viewportSize - composeViewport
        // Compensate for contentPadding which does not affect viewportSize but is excluded from totalContentSize
        val contentPaddingCompensation = (contentPadding.totalPadding(kuiklyInfo.orientation).value * density).roundToInt()
        var exact = realContentSize + viewportDelta + contentPaddingCompensation
        // lastItem.offset is viewport-relative. After a fling reaches the last item,
        // a stale offset can inflate contentSize and skip native bounce.
        // Measure clears the pin when layout actually changes.
        // After a programmatic jump, composeOffset can already exceed the pinned size;
        // that pin is stale and must be released. At the true end, composeOffset is
        // clamped to exact-viewport, so it never exceeds previousExact and the pin holds.
        if (previousExact != null && exact > previousExact && this.isLazyListOrGrid()) {
            if (kuiklyInfo.composeOffset.toInt() <= previousExact) {
                exact = previousExact
            }
        }
        // Compose can report both directions as non-scrollable while the native
        // content frame is still a few pixels larger than the viewport. Those pixels
        // become a real scroll range, and the drag is reset because Compose is already
        // at the top. Clamp to the viewport so that range does not exist.
        if (this.isLazyListOrGrid() && viewportSize > 0 && !canScrollForward && !canScrollBackward) {
            exact = viewportSize
        }
        kuiklyInfo.realContentSize = exact
        return exact
    }

    val bottomOffset = kuiklyInfo.composeOffset.toInt() + viewportSize
    // Expand buffer if bottom offset is close to content size
    if (contentSize - bottomOffset < ScrollableStateConstants.CONTENT_SIZE_BUFFER * density) {
        return (contentSize + ScrollableStateConstants.DEFAULT_EXPAND_SIZE* density).toInt()
    }

    return contentSize.toInt()
}

internal fun ScrollableState.calculateAndUpdateContentSize() {
    // 更新当前的contentSize大小
    val oldContentSize = kuiklyInfo.currentContentSize
    val newContentSize = calculateContentSize()

    // 如果contentSize变小了，需要确保composeOffset不会超出边界
    if (newContentSize < oldContentSize) {
        val newMaxScrollOffset = maxOf(0, newContentSize - kuiklyInfo.viewportSize)
        if (kuiklyInfo.composeOffset > newMaxScrollOffset) {
            // 如果composeOffset超出新的边界，增加contentSize来保持composeOffset不变
            val requiredContentSize = kuiklyInfo.composeOffset.toInt() + kuiklyInfo.viewportSize
            kuiklyInfo.currentContentSize = maxOf(newContentSize, requiredContentSize)
        } else {
            kuiklyInfo.currentContentSize = newContentSize
        }
    } else {
        kuiklyInfo.currentContentSize = newContentSize
    }
    kuiklyInfo.updateContentSizeToRender()
}

internal fun PaddingValues.totalPadding(orientation: Orientation): Dp {
    return if (orientation == Orientation.Vertical) {
        calculateTopPadding() + calculateBottomPadding()
    } else {
        val layoutDirection = LayoutDirection.Ltr
        calculateLeftPadding(layoutDirection) + calculateRightPadding(layoutDirection)
    }
}

/**
 * Calculate total content size
 */
internal fun ScrollableState.totalContentSize(): Int? {
    val curOffset = kuiklyInfo.composeOffset
    return when(this) {
        is LazyListState -> calculateLazyListContentSize(curOffset)
        is PagerState -> calculatePagerContentSize(curOffset)
        is DrawerInternalPagerState -> calculateDynamicPagerContentSize(curOffset)
        is LazyGridState -> calculateLazyGridContentSize(curOffset)
        is LazyStaggeredGridState -> calculateLazyStaggeredGridContentSize(curOffset)
        is ScrollState -> calculateScrollStateContentSize()
        else -> null
    }
}

/**
 * Get the main axis size (in pixels) of the Compose internal viewport.
 * Modifier padding shrinks the Compose internal viewport, causing a delta with the native ScrollView viewport.
 */
private fun ScrollableState.composeViewportMainAxisSize(): Int? {
    return when(this) {
        is LazyListState -> {
            if (layoutInfo.orientation == Orientation.Vertical) layoutInfo.viewportSize.height
            else layoutInfo.viewportSize.width
        }
        is LazyGridState -> {
            if (layoutInfo.orientation == Orientation.Vertical) layoutInfo.viewportSize.height
            else layoutInfo.viewportSize.width
        }
        is LazyStaggeredGridState -> {
            if (layoutInfo.orientation == Orientation.Vertical) layoutInfo.viewportSize.height
            else layoutInfo.viewportSize.width
        }
        is ScrollState -> viewportSize
        else -> null
    }
}

private fun LazyListState.calculateLazyListContentSize(curOffset: Float): Int? {
    if (layoutInfo.totalItemsCount == 0 && (composeViewportMainAxisSize() ?: 0) > 0) {
        return 0
    }
    val lastItem = layoutInfo.visibleItemsInfo.lastOrNull()
    return if (lastItem != null && lastItem.index == layoutInfo.totalItemsCount - 1) {
        (curOffset + lastItem.offset + lastItem.size).toInt()
    } else null
}

private fun PagerState.calculatePagerContentSize(curOffset: Float): Int? {
    val lastItem = layoutInfo.visiblePagesInfo.lastOrNull()
    return if (lastItem != null && lastItem.index == pageCount - 1) {
        // Use stable maxScrollOffset+viewport instead of spring presentation offset.
        // Under-settled offsets (e.g. 427.666) can shrink contentSize by 1px on @3x,
        // thrashing UIScrollView maxOffset and leaking a 1px edge gap at page bounds.
        val layoutSize = layoutInfo.mainAxisViewportSize
        val stable = (layoutInfo.calculateNewMaxScrollOffset(pageCount) + layoutSize).toInt()
        // calculateContentSize() already compensates contentPadding; keep this value
        // without padding to avoid double-counting for Pager.
        val paddingPx = (contentPadding.totalPadding(layoutInfo.orientation).value *
            kuiklyInfo.getDensity()).roundToInt()
        (stable - paddingPx).coerceAtLeast(0)
    } else null
}

private fun DrawerInternalPagerState.calculateDynamicPagerContentSize(curOffset: Float): Int? {
    val lastItem = layoutInfo.visiblePagesInfo.lastOrNull()
    return if (lastItem != null && lastItem.index == pageCount - 1) {
        val lastPageSize = pageSizeForPage(lastItem.index)
        (curOffset + lastItem.offset + lastPageSize).toInt()
    } else null
}

private fun LazyGridState.calculateLazyGridContentSize(curOffset: Float): Int? {
    if (layoutInfo.totalItemsCount == 0 && (composeViewportMainAxisSize() ?: 0) > 0) {
        return 0
    }
    val lastItem = layoutInfo.visibleItemsInfo.lastOrNull()
    return if (lastItem != null && lastItem.index == layoutInfo.totalItemsCount - 1) {
        if (layoutInfo.orientation == Orientation.Vertical) {
            (curOffset + lastItem.offset.y + lastItem.size.height).toInt()
        } else {
            (curOffset + lastItem.offset.x + lastItem.size.width).toInt()
        }
    } else null
}

private fun LazyStaggeredGridState.calculateLazyStaggeredGridContentSize(curOffset: Float): Int? {
    if (layoutInfo.totalItemsCount == 0 && (composeViewportMainAxisSize() ?: 0) > 0) {
        return 0
    }
    val lastItem = layoutInfo.visibleItemsInfo.lastOrNull()
    return if (lastItem != null && lastItem.index == layoutInfo.totalItemsCount - 1) {
        if (layoutInfo.orientation == Orientation.Vertical) {
            (curOffset + lastItem.offset.y + lastItem.size.height).toInt()
        } else {
            (curOffset + lastItem.offset.x + lastItem.size.width).toInt()
        }
    } else null
}

private fun ScrollState.calculateScrollStateContentSize(): Int? {
    return if (maxValue != Int.MAX_VALUE) {
        maxValue + viewportSize
    } else null
}

private const val PULL_TO_REFRESH_ITEM_KEY = "pull_to_refresh"

/**
 * Whether Compose is at top for scroll-sync correction.
 * Only differs from [isAtTop] when PTR [KuiklyScrollInfo.pullToRefreshTopInsetPx] > 0.
 */
private fun ScrollableState.isComposeAtTopForScrollSync(): Boolean {
    if (kuiklyInfo.pullToRefreshTopInsetPx > 0) {
        val (index, offset) = when (this) {
            is LazyListState -> firstVisibleItemIndex to firstVisibleItemScrollOffset
            is LazyStaggeredGridState -> firstVisibleItemIndex to firstVisibleItemScrollOffset
            else -> return isAtTop()
        }
        return index == 0 && offset == 0
    }
    return isAtTop()
}

/**
 * Whether a positive native [offset] represents bottom bounce when content does not exceed
 * the viewport, rather than a real scroll desync:
 * 1. The platform supports native elastic overscroll bounce (`iOS`, `OHOS`, `macOS`).
 * 2. Compose is already aligned at 0 ([composeOffset] <= 0f) and layout has a positive [viewportSize].
 * 3. The exact content size is known ([realContentSize] != null) and does not exceed [viewportSize];
 *    when [realContentSize] is null (unknown/stale) or larger than [viewportSize], native bounce
 *    cannot return to 0 on its own and alignment must not be skipped.
 * 4. [offset] exceeds the current native scroll range `max(0, currentContentSize - viewportSize)`,
 *    confirming native itself cannot hold [offset] without bouncing back.
 */
internal fun isNativeBottomBounce(
    offset: Int,
    composeOffset: Float,
    realContentSize: Int?,
    currentContentSize: Int,
    viewportSize: Int,
    supportsBounce: Boolean,
): Boolean {
    if (!supportsBounce) return false
    if (composeOffset > 0f || viewportSize <= 0) return false
    if (realContentSize == null || realContentSize > viewportSize) return false
    return offset > max(0, currentContentSize - viewportSize)
}

private fun KuiklyScrollInfo.shouldSkipAlignmentForBounce(offset: Int): Boolean =
    isNativeBottomBounce(
        offset = offset,
        composeOffset = composeOffset,
        realContentSize = realContentSize,
        currentContentSize = currentContentSize,
        viewportSize = viewportSize,
        supportsBounce = pageData?.let { it.isIOS || it.isOhOs || it.isMacOS } == true,
    )

/**
 * Native content size is clamped to the viewport, so the scroll range is 0.
 */
internal fun isContentSizeClampedToViewport(currentContentSize: Int, viewportSize: Int): Boolean =
    viewportSize > 0 && currentContentSize <= viewportSize

/**
 * React to lazy item count changes during measure, invalidating exact content size and
 * scheduling offset/contentSize realignment when items shrink or when non-initial items grow.
 *
 * Growth while [KuiklyScrollInfo.currentContentSize] is clamped to the viewport only marks
 * [KuiklyScrollInfo.pendingScrollRangeRestore]. The expansion itself waits until
 * [consumePendingScrollRangeRestore] after the non-lookahead measure pass, when this measure's
 * `canScrollForward` is known. Expanding here would use the previous layout and would open a
 * blank range for content that is still shorter than the viewport.
 */
internal fun ScrollableState.onItemCountChanged(
    newCount: Int,
    viewportSize: Int = kuiklyInfo.viewportSize,
) {
    // Avoid subscribing the enclosing measure pass to currentContentSize (a mutableStateOf).
    val isClamped = Snapshot.withoutReadObservation {
        isContentSizeClampedToViewport(kuiklyInfo.currentContentSize, viewportSize)
    }
    if (newCount < kuiklyInfo.cachedTotalItems) {
        kuiklyInfo.offsetDirty = true
        kuiklyInfo.pendingScrollRangeRestore = false
        kuiklyInfo.clearExactContentSize()
        tryExpandStartSizeNoScroll()
    } else if (
        newCount > kuiklyInfo.cachedTotalItems &&
        (kuiklyInfo.cachedTotalItems > 0 || kuiklyInfo.realContentSize != null || isClamped)
    ) {
        kuiklyInfo.clearExactContentSize()
        if (isClamped) {
            kuiklyInfo.pendingScrollRangeRestore = true
        }
        tryExpandStartSizeNoScroll()
    }
    kuiklyInfo.cachedTotalItems = newCount
}

/**
 * Apply and clear a pending scroll-range restore after a non-lookahead measure pass.
 *
 * [viewportSize] defaults to the native viewport. Always clears
 * [KuiklyScrollInfo.pendingScrollRangeRestore] once consumed so a growth that remains
 * shorter than the viewport does not leave stale state for later unrelated measures.
 */
internal fun ScrollableState.consumePendingScrollRangeRestore(
    canScrollForward: Boolean,
    viewportSize: Int = kuiklyInfo.viewportSize,
) {
    val info = kuiklyInfo
    if (!info.pendingScrollRangeRestore) return
    info.pendingScrollRangeRestore = false
    // Avoid registering a measure snapshot read on currentContentSize (both here and inside
    // updateContentSizeToRender() -> createContentFrame()).
    Snapshot.withoutReadObservation {
        val currentSize = info.currentContentSize
        if (!canScrollForward || !isContentSizeClampedToViewport(currentSize, viewportSize)) {
            return@withoutReadObservation
        }
        val minDelta = (ScrollableStateConstants.DEFAULT_CONTENT_SIZE * info.getDensity()).toInt()
        info.currentContentSize = currentSize + minDelta
        info.updateContentSizeToRender()
    }
}

/**
 * Estimate Compose scroll offset when PTR item is taller than average (topInset case).
 */
private fun LazyListState.estimateComposeScrollOffset(avgItemSize: Int): Int {
    val index = firstVisibleItemIndex
    if (index <= 0) return firstVisibleItemScrollOffset

    val spacing = layoutInfo.mainAxisItemSpacing
    var sum = 0
    for (i in 0 until index) {
        sum += itemMainAxisSizeAt(i, avgItemSize)
        if (i < index - 1) {
            sum += spacing
        }
    }
    return sum + firstVisibleItemScrollOffset
}

private fun LazyListState.itemMainAxisSizeAt(index: Int, avgItemSize: Int): Int {
    layoutInfo.visibleItemsInfo.find { it.index == index }?.size?.let { return it }
    if (kuiklyInfo.pullToRefreshTopInsetPx > 0 && index == 0) {
        kuiklyInfo.itemMainSpaceCache[PULL_TO_REFRESH_ITEM_KEY]?.let { return it }
    }
    return avgItemSize
}

/**
 * Calculate back expansion size
 */
internal fun ScrollableState.calculateBackExpandSize(offset: Int): Int? {
    if (this !is LazyListState) return null

    val visibleItems = layoutInfo.visibleItemsInfo
    if (visibleItems.isEmpty()) return null

    val density = kuiklyInfo.getDensity()
    val estimateOffset = if (kuiklyInfo.pullToRefreshTopInsetPx > 0) {
        val itemsSum = visibleItems.fastSumBy { it.size }
        val avgItemSize = itemsSum / visibleItems.size
        estimateComposeScrollOffset(avgItemSize)
    } else {
        val itemsSum = visibleItems.fastSumBy { it.size }
        val avgSize = itemsSum / visibleItems.size + layoutInfo.mainAxisItemSpacing
        val firstItem = visibleItems.firstOrNull() ?: return null
        val pullToRefreshOffset = if (kuiklyInfo.hasPullToRefresh) 1 else 0
        val adjustedFirstItemIndex = maxOf(0, firstItem.index - pullToRefreshOffset)
        adjustedFirstItemIndex * avgSize - firstItem.offset
    }

    return if (estimateOffset - offset > ScrollableStateConstants.SCROLL_THRESHOLD * density) {
        estimateOffset - offset + (ScrollableStateConstants.MIN_EXPAND_SIZE * density).toInt()
    } else null
}

/**
 * 尝试扩展起始大小
 */
internal fun ScrollableState.tryExpandStartSize(offset: Int, isScrolling: Boolean) {
    if (kuiklyInfo.scrollView == null) return
    if (kuiklyInfo.skipExpandStartSize) return
    if (this is PagerState) return

    val density = kuiklyInfo.getDensity()
    // scrollview 到顶了，但是compose没到顶
    if (offset <= 0 && !isComposeAtTopForScrollSync() && kuiklyInfo.offsetDirty) {
        var delta = calculateBackExpandSize(offset)
        val minDelta = (ScrollableStateConstants.DEFAULT_CONTENT_SIZE * density).toInt()
        delta = max(delta ?: minDelta, minDelta)

        val littleDelta = (ScrollableStateConstants.SCROLL_THRESHOLD * density).toInt()
        val maxDelta = kuiklyInfo.currentContentSize - kuiklyInfo.viewportSize - kuiklyInfo.contentOffset

        if ((delta + littleDelta) > maxDelta) {
            // 不够直接扩容offset，先扩容contentSize
            kuiklyInfo.currentContentSize += (delta - maxDelta + minDelta)
            kuiklyInfo.updateContentSizeToRender()
        }

        if (!kuiklyInfo.scrollView!!.isDragging) {
            // 让滑动停下来
            applyScrollViewOffsetDelta(littleDelta)
        }
        kuiklyInfo.offsetDirty = true
        applyScrollViewOffsetDelta(delta)
    } else if (offset > 0 && isComposeAtTopForScrollSync() && !kuiklyInfo.shouldSkipAlignmentForBounce(offset)) {
        // compose 到顶了，但是scrollview没到顶
        if (applyScrollViewOffsetDelta(-offset) == OffsetAlignmentResult.APPLIED) {
            kuiklyInfo.offsetDirty = false
            calculateAndUpdateContentSize()
        }
    }
}

internal fun ScrollableState.tryExpandStartSizeNoScroll(forceExpand: Boolean = false) {
    if (this is PagerState || this is DrawerInternalPagerState) return
    kuiklyInfo.run {
        appleScrollViewOffsetJob?.cancel(ScrollViewOffsetAlignmentCancellation)
        val launchScope = scope
        if (launchScope == null) {
            appleScrollViewOffsetJob = null
            pendingForceExpand = false
            return
        }
        // Merge across job replacements; only clear once all suspension points in the winning
        // job (delay(150) and the OHOS delay(25)) have completed so cancellation never drops it.
        pendingForceExpand = pendingForceExpand || forceExpand
        appleScrollViewOffsetJob = launchScope.launch {
            delay(150)
            val forceExpandNow = pendingForceExpand
            val minDelta = (DEFAULT_CONTENT_SIZE * getDensity()).toInt()
            val epsilon = 0.5 * getDensity()  // 使用 0.5dp 作为误差值
            val reachBtm = contentOffset + viewportSize - currentContentSize >= -epsilon

            if (contentOffset <= 0 && !isComposeAtTopForScrollSync() && (forceExpandNow || scrollView?.isDragging != true)) {
                // 整体把offset 加一下
                var delta = calculateBackExpandSize(contentOffset)
                delta = max(delta ?: minDelta, minDelta)
                val maxDelta = currentContentSize - viewportSize - contentOffset
                if (delta > maxDelta) {
                    // 不够直接扩容offset，先扩容contentSize
                    currentContentSize += (delta - maxDelta + minDelta)
                    updateContentSizeToRender()
                }
                if (pageData?.isOhOs == true) {
                    delay(25)   // 鸿蒙扩容后，不会立刻刷新，也没有刷新api，华为建议添加一个delay来处理
                }
                pendingForceExpand = false
                applyScrollViewOffsetDelta(delta)
                offsetDirty = true
            } else {
                pendingForceExpand = false
                if (
                    contentOffset > 0 &&
                    isComposeAtTopForScrollSync() &&
                    !shouldSkipAlignmentForBounce(contentOffset) &&
                    (forceExpandNow || scrollView?.isDragging != true)
                ) {
                    // compose 到顶了，但是scrollview没到顶
                    if (applyScrollViewOffsetDelta(-contentOffset) == OffsetAlignmentResult.APPLIED) {
                        offsetDirty = false
                        // 对齐后内容可能已不足一屏，立即收缩 contentSize，
                        // 否则原生仍按旧范围滚动，首次滚动回调时 contentSize 骤缩会造成跳动
                        calculateAndUpdateContentSize()
                    }
                } else if (isAtTop() && realContentSize == null && lastItemVisible() && scrollView?.isDragging != true) {
                    // 更新当前的contentSize大小
                    currentContentSize = calculateContentSize()
                    updateContentSizeToRender()
                } else if (canScrollForward && reachBtm) {
                    // 底部无法滑动了，扩容
                    currentContentSize += minDelta
                    updateContentSizeToRender()
                }
            }
        }
    }
}

private fun ScrollableState.isLazyListOrGrid(): Boolean {
    return this is LazyListState || this is LazyGridState || this is LazyStaggeredGridState
}
