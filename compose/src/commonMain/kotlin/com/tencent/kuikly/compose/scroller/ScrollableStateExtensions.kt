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

import com.tencent.kuikly.compose.foundation.ScrollState
import com.tencent.kuikly.compose.foundation.gestures.Orientation
import com.tencent.kuikly.compose.foundation.gestures.ScrollableState
import com.tencent.kuikly.compose.foundation.lazy.LazyListState
import com.tencent.kuikly.compose.foundation.lazy.grid.LazyGridState
import com.tencent.kuikly.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import com.tencent.kuikly.compose.foundation.drawer.DrawerInternalPagerState
import com.tencent.kuikly.compose.foundation.pager.PagerState
import com.tencent.kuikly.compose.views.applyOffsetDelta
import com.tencent.kuikly.compose.gestures.KuiklyScrollInfo
import com.tencent.kuikly.compose.gestures.KuiklyScrollableState
import com.tencent.kuikly.core.views.ScrollParams

/**
 * Get the KuiklyScrollInfo instance corresponding to ScrollableState
 */
internal val ScrollableState.kuiklyInfo: KuiklyScrollInfo
    get() = when (this) {
        is LazyListState -> scrollableState.kuiklyInfo
        is PagerState -> scrollableState.kuiklyInfo
        is DrawerInternalPagerState -> scrollableState.kuiklyInfo
        is LazyGridState -> scrollableState.kuiklyInfo
        is LazyStaggeredGridState -> scrollableState.kuiklyInfo
        is ScrollState -> scrollableState.kuiklyInfo
        is KuiklyScrollableState -> kuiklyInfo
        else -> KuiklyScrollInfo()
    }

/**
 * Handle scroll events
 * @param delta scroll offset
 * @return actual consumed offset
 */
internal fun ScrollableState.kuiklyOnScroll(delta: Float): Float = when (this) {
    is LazyListState -> scrollableState.kuiklyOnScroll(delta)
    is PagerState -> scrollableState.kuiklyOnScroll(delta)
    is DrawerInternalPagerState -> scrollableState.kuiklyOnScroll(delta)
    is LazyGridState -> scrollableState.kuiklyOnScroll(delta)
    is LazyStaggeredGridState -> scrollableState.kuiklyOnScroll(delta)
    is ScrollState -> scrollableState.kuiklyOnScroll(delta)
    is KuiklyScrollableState -> kuiklyOnScroll(delta)
    else -> dispatchRawDelta(delta)
}

/**
 * Handle scroll end events
 */
internal fun ScrollableState.kuiklyOnScrollEnd(params: ScrollParams) {
    when (this) {
        is LazyListState -> scrollableState.kuiklyOnScrollEnd(params)
        is PagerState -> {
            // NOTE: Do NOT clear isSnapAnimating here.
            // scrollEnd fires before data-load remeasure, so clearing here
            // leaves updateFromMeasureResult unprotected. isSnapAnimating is
            // cleared in the applyMeasureResult_job after FIXING decision.
            scrollableState.kuiklyOnScrollEnd(params)
            onNativeScrollEnd()
        }
        is DrawerInternalPagerState -> scrollableState.kuiklyOnScrollEnd(params)
        is LazyGridState -> scrollableState.kuiklyOnScrollEnd(params)
        is LazyStaggeredGridState -> scrollableState.kuiklyOnScrollEnd(params)
        is ScrollState -> scrollableState.kuiklyOnScrollEnd(params)
        is KuiklyScrollableState -> kuiklyOnScrollEnd(params)
        else -> { /* No need to handle */ }
    }
    // Pager uses a different scroll-end sync path; skip lazy scroll expansion here.
    if (this !is PagerState && this !is DrawerInternalPagerState && this !is KuiklyScrollableState) {
        tryExpandStartSizeNoScroll()
    }
}

/**
 * Check if at top position
 * If PullToRefresh exists, need to consider the index it occupies
 */
internal fun ScrollableState.isAtTop(): Boolean = when(this) {
    is LazyListState -> {
        if (kuiklyInfo.hasPullToRefresh && kuiklyInfo.pullToRefreshTopInsetPx > 0) {
            // With top inset, index=1 offset=0 means PTR padding scrolled away — not at top.
            firstVisibleItemIndex == 0
        } else {
            val pullToRefreshOffset = if (kuiklyInfo.hasPullToRefresh) 1 else 0
            firstVisibleItemIndex <= pullToRefreshOffset && firstVisibleItemScrollOffset == 0
        }
    }
    is PagerState -> firstVisiblePage == 0 && firstVisiblePageOffset == 0
    is DrawerInternalPagerState -> firstVisiblePage == 0 && firstVisiblePageOffset == 0
    is LazyGridState -> {
        val pullToRefreshOffset = if (kuiklyInfo.hasPullToRefresh) 1 else 0
        firstVisibleItemIndex <= pullToRefreshOffset && firstVisibleItemScrollOffset == 0
    }
    is LazyStaggeredGridState -> {
        if (kuiklyInfo.hasPullToRefresh && kuiklyInfo.pullToRefreshTopInsetPx > 0) {
            firstVisibleItemIndex == 0
        } else {
            val pullToRefreshOffset = if (kuiklyInfo.hasPullToRefresh) 1 else 0
            firstVisibleItemIndex <= pullToRefreshOffset && firstVisibleItemScrollOffset == 0
        }
    }
    is ScrollState -> value == 0
    else -> false
}

/**
 * Check if the last index is visible
 */
internal fun ScrollableState.lastItemVisible(): Boolean = when(this) {
    is LazyListState -> layoutInfo.visibleItemsInfo.lastOrNull()?.index == layoutInfo.totalItemsCount - 1
    is PagerState -> currentPage == pageCount - 1
    is DrawerInternalPagerState -> currentPage == pageCount - 1
    is LazyGridState -> layoutInfo.visibleItemsInfo.lastOrNull()?.index == layoutInfo.totalItemsCount - 1
    is LazyStaggeredGridState -> layoutInfo.visibleItemsInfo.lastOrNull()?.index == layoutInfo.totalItemsCount - 1
    is ScrollState -> value >= maxValue
    else -> false
}

/**
 * Check if the offset is valid
 */
internal fun ScrollableState.isValidOffsetDelta(delta: Int): Boolean {
    if (kuiklyInfo.scrollView?.renderView == null || delta == 0) return false
    val newOffset = kuiklyInfo.contentOffset + delta
    return newOffset >= 0 && newOffset <= (kuiklyInfo.currentContentSize - kuiklyInfo.viewportSize)
}

/**
 * Animate scroll to the top (item index 0) for supported lazy containers.
 * Keep the API style consistent with [isAtTop].
 */
internal suspend fun ScrollableState.animateScrollToTop() {
    when (this) {
        is LazyListState -> this.animateScrollToItem(0)
        is LazyGridState -> this.animateScrollToItem(0)
        is LazyStaggeredGridState -> this.animateScrollToItem(0)
        is DrawerInternalPagerState -> this.animateScrollToPage(0)
        is PagerState -> this.animateScrollToPage(0)
        else -> {}
    }
}

/**
 * Check if the native scroll offset should be rejected.
 * Currently only DrawerInternalPagerState can reject offsets (to guard against
 * platform-level offset resets such as HarmonyOS HandleCrashTop()).
 * Returns true if the offset should be ignored and the native side corrected back.
 */
internal fun ScrollableState.shouldRejectNativeScrollOffset(newOffset: Int): Boolean = when (this) {
    is DrawerInternalPagerState -> shouldRejectNativeScrollOffset(newOffset)
    else -> false
}

/**
 * Outcome of [applyScrollViewOffsetDelta].
 */
internal enum class OffsetAlignmentResult {
    /** Offset delta was applied to the native scroll view immediately. */
    APPLIED,

    /** Alignment was deferred (e.g. Android page is invisible) and marked dirty for resume. */
    DEFERRED,

    /** No scroll view is bound or [delta] is 0; nothing was changed. */
    SKIPPED,
}

/**
 * Apply scroll view offset delta.
 *
 * @return [OffsetAlignmentResult.APPLIED] when applied immediately,
 *   [OffsetAlignmentResult.DEFERRED] when deferred to page resume, or
 *   [OffsetAlignmentResult.SKIPPED] when there is no scroll view or [delta] is 0.
 */
internal fun ScrollableState.applyScrollViewOffsetDelta(delta: Int): OffsetAlignmentResult {
    if (kuiklyInfo.scrollView == null || delta == 0) return OffsetAlignmentResult.SKIPPED

    if (shouldDeferAndroidOffsetAlignment()) {
        kuiklyInfo.offsetDirty = true
        return OffsetAlignmentResult.DEFERRED
    }

    val newOffset = kuiklyInfo.scrollView!!.applyOffsetDelta(delta, kuiklyInfo)
    kuiklyInfo.composeOffset = if (kuiklyInfo.orientation == Orientation.Vertical) {
        newOffset.y.toFloat()
    } else {
        newOffset.x.toFloat()
    }
    return OffsetAlignmentResult.APPLIED
} 

/**
 * Request scroll to top in a non-suspending way. This defers the jump to when layout is ready,
 * avoiding timing issues right after ScrollView recreation.
 */
internal fun ScrollableState.requestScrollToTop() {
    when (this) {
        is LazyListState -> requestScrollToItem(0)
        is LazyGridState -> requestScrollToItem(0)
        is LazyStaggeredGridState -> requestScrollToItem(0)
        is DrawerInternalPagerState -> requestScrollToPage(0)
        is PagerState -> requestScrollToPage(0)
        // ScrollState does not have request API; skip for now
        else -> {}
    }
}

/**
 * Check if scroll to top callback is set.
 * If callback is set, invoke it and return true; otherwise return false.
 */
internal fun ScrollableState.handleScrollToTopCallback(): Boolean {
    val callback = kuiklyInfo.scrollToTopCallback
    return if (callback != null) {
        callback.invoke()
        true
    } else {
        false
    }
}
