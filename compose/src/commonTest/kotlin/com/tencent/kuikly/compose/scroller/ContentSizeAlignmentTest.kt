/*
 * Tencent is pleased to support the open source community by making KuiklyUI
 * available.
 * Copyright (C) 2026 Tencent. All rights reserved.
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
import com.tencent.kuikly.compose.foundation.ExperimentalFoundationApi
import com.tencent.kuikly.compose.foundation.gestures.Orientation
import com.tencent.kuikly.compose.foundation.lazy.LazyListMeasureResult
import com.tencent.kuikly.compose.foundation.lazy.LazyListState
import com.tencent.kuikly.compose.foundation.lazy.grid.LazyGridMeasureResult
import com.tencent.kuikly.compose.foundation.lazy.grid.LazyGridState
import com.tencent.kuikly.compose.foundation.lazy.layout.MutableIntervalList
import com.tencent.kuikly.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridMeasureResult
import com.tencent.kuikly.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridSlots
import com.tencent.kuikly.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridSpanProvider
import com.tencent.kuikly.compose.foundation.lazy.staggeredgrid.LazyStaggeredGridState
import com.tencent.kuikly.compose.layout.restoreScrollerViewOnReuse
import com.tencent.kuikly.compose.ui.layout.AlignmentLine
import com.tencent.kuikly.compose.ui.layout.MeasureResult
import com.tencent.kuikly.compose.ui.unit.Constraints
import com.tencent.kuikly.compose.ui.unit.Density
import com.tencent.kuikly.compose.ui.unit.IntSize
import com.tencent.kuikly.core.base.PagerScope
import com.tencent.kuikly.core.base.ViewBuilder
import com.tencent.kuikly.core.nvi.serialization.json.JSONObject
import com.tencent.kuikly.core.pager.IPager
import com.tencent.kuikly.core.pager.PageData
import com.tencent.kuikly.core.pager.Pager
import com.tencent.kuikly.core.views.ScrollerAttr
import com.tencent.kuikly.core.views.ScrollerEvent
import com.tencent.kuikly.core.views.ScrollerView
import kotlinx.coroutines.CancellableContinuation
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Delay
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.InternalCoroutinesApi
import kotlinx.coroutines.Runnable
import kotlin.coroutines.CoroutineContext
import kotlin.coroutines.EmptyCoroutineContext
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ContentSizeAlignmentTest {

    @Test
    fun alignedAtTopPositiveOffsetBeyondMaxWithShortContentIsBounce() {
        assertTrue(
            isNativeBottomBounce(
                offset = 40,
                composeOffset = 0f,
                realContentSize = 2116,
                currentContentSize = 2116,
                viewportSize = 2116,
                supportsBounce = true,
            ),
        )
    }

    @Test
    fun offsetEqualToMaxScrollRangeIsNotBounce() {
        assertFalse(
            isNativeBottomBounce(
                offset = 0,
                composeOffset = 0f,
                realContentSize = 2116,
                currentContentSize = 2116,
                viewportSize = 2116,
                supportsBounce = true,
            ),
        )
        assertFalse(
            isNativeBottomBounce(
                offset = 884,
                composeOffset = 0f,
                realContentSize = 2116,
                currentContentSize = 3000,
                viewportSize = 2116,
                supportsBounce = true,
            ),
        )
    }

    @Test
    fun staleSmallerCurrentContentSizeWithUnknownRealSizeIsNotBounce() {
        // Real content grew (e.g. 9000px) so realContentSize is null, while currentContentSize
        // is still stale at 2973 and native holds offset = 1000. Must NOT skip alignment.
        assertFalse(
            isNativeBottomBounce(
                offset = 1000,
                composeOffset = 0f,
                realContentSize = null,
                currentContentSize = 2973,
                viewportSize = 2116,
                supportsBounce = true,
            ),
        )
    }

    @Test
    fun contentTallerThanViewportIsNotBounceEvenBeyondCurrentMax() {
        assertFalse(
            isNativeBottomBounce(
                offset = 1000,
                composeOffset = 0f,
                realContentSize = 2973,
                currentContentSize = 2973,
                viewportSize = 2116,
                supportsBounce = true,
            ),
        )
    }

    @Test
    fun shortContentWithUnshrunkCurrentContentSizeWithinRangeIsNotBounce() {
        assertFalse(
            isNativeBottomBounce(
                offset = 500,
                composeOffset = 0f,
                realContentSize = 2116,
                currentContentSize = 9000,
                viewportSize = 2116,
                supportsBounce = true,
            ),
        )
    }

    @Test
    fun nonBouncePlatformNeverSkipsAlignment() {
        assertFalse(
            isNativeBottomBounce(
                offset = 40,
                composeOffset = 0f,
                realContentSize = 2116,
                currentContentSize = 2116,
                viewportSize = 2116,
                supportsBounce = false,
            ),
        )
    }

    @Test
    fun desyncedWithin150msWindowAfterShrinkIsNotMisclassifiedAsBounce() {
        // After shrinking 30->3 items while scrolled at 857px, calculateAndUpdateContentSize()
        // preserves currentContentSize = composeOffset(857) + viewport(2116) = 2973.
        // An immediate upward drag reports offset = 867 > (2973 - 2116), which must still
        // be treated as desync rather than native bounce because composeOffset > 0.
        assertFalse(
            isNativeBottomBounce(
                offset = 867,
                composeOffset = 857f,
                realContentSize = 2116,
                currentContentSize = 2973,
                viewportSize = 2116,
                supportsBounce = true,
            ),
        )
    }

    @OptIn(ExperimentalFoundationApi::class)
    @Test
    fun unmeasuredEmptyLazyStatesReturnNullTotalContentSize() {
        assertNull(LazyListState().totalContentSize())
        assertNull(LazyGridState().totalContentSize())
        assertNull(LazyStaggeredGridState(0, 0).totalContentSize())
    }

    @Test
    fun measuredEmptyLazyListReturnsZeroTotalContentSize() {
        val state = LazyListState()
        state.applyMeasureResult(
            result = LazyListMeasureResult(
                firstVisibleItem = null,
                firstVisibleItemScrollOffset = 0,
                canScrollForward = false,
                consumedScroll = 0f,
                measureResult = emptyMeasureResult(1080, 2116),
                scrollBackAmount = 0f,
                visibleItemsInfo = emptyList(),
                positionedItems = emptyList(),
                viewportStartOffset = 0,
                viewportEndOffset = 2116,
                totalItemsCount = 0,
                reverseLayout = false,
                orientation = Orientation.Vertical,
                afterContentPadding = 0,
                mainAxisItemSpacing = 0,
                remeasureNeeded = false,
                coroutineScope = CoroutineScope(EmptyCoroutineContext),
                density = Density(3f),
                childConstraints = Constraints(maxWidth = 1080, maxHeight = 2116),
            ),
            isLookingAhead = false,
        )

        assertEquals(0, state.totalContentSize())
    }

    @OptIn(ExperimentalFoundationApi::class)
    @Test
    fun measuredEmptyLazyGridReturnsZeroTotalContentSize() {
        val state = LazyGridState()
        state.applyMeasureResult(
            result = LazyGridMeasureResult(
                firstVisibleLine = null,
                firstVisibleLineScrollOffset = 0,
                canScrollForward = false,
                consumedScroll = 0f,
                measureResult = emptyMeasureResult(1080, 2116),
                remeasureNeeded = false,
                coroutineScope = CoroutineScope(EmptyCoroutineContext),
                density = Density(3f),
                slotsPerLine = 2,
                prefetchInfoRetriever = { emptyList() },
                positionedItems = emptyList(),
                visibleItemsInfo = emptyList(),
                viewportStartOffset = 0,
                viewportEndOffset = 2116,
                totalItemsCount = 0,
                reverseLayout = false,
                orientation = Orientation.Vertical,
                afterContentPadding = 0,
                mainAxisItemSpacing = 0,
            ),
        )

        assertEquals(0, state.totalContentSize())
    }

    @OptIn(ExperimentalFoundationApi::class)
    @Test
    fun measuredEmptyLazyStaggeredGridReturnsZeroTotalContentSize() {
        val state = LazyStaggeredGridState(0, 0)
        state.applyMeasureResult(
            result = LazyStaggeredGridMeasureResult(
                firstVisibleItemIndices = intArrayOf(0, 0),
                firstVisibleItemScrollOffsets = intArrayOf(0, 0),
                consumedScroll = 0f,
                measureResult = emptyMeasureResult(1080, 2116),
                canScrollForward = false,
                isVertical = true,
                remeasureNeeded = false,
                slots = LazyStaggeredGridSlots(intArrayOf(0, 540), intArrayOf(540, 540)),
                spanProvider = LazyStaggeredGridSpanProvider(MutableIntervalList()),
                density = Density(3f),
                positionedItems = emptyList(),
                totalItemsCount = 0,
                visibleItemsInfo = emptyList(),
                viewportSize = IntSize(1080, 2116),
                viewportStartOffset = 0,
                viewportEndOffset = 2116,
                beforeContentPadding = 0,
                afterContentPadding = 0,
                mainAxisItemSpacing = 0,
                coroutineScope = CoroutineScope(EmptyCoroutineContext),
            ),
        )

        assertEquals(0, state.totalContentSize())
    }

    @OptIn(ExperimentalFoundationApi::class)
    @Test
    fun clampedGrowthRestoresScrollRangeAcrossLazyStates() {
        assertTrue(isContentSizeClampedToViewport(2116, 2116))
        assertFalse(isContentSizeClampedToViewport(2116, 0))
        assertFalse(isContentSizeClampedToViewport(4000, 2116))

        // 1. LazyList: 0 -> 30 after clamped empty (realContentSize == 0)
        val list = LazyListState()
        list.kuiklyInfo.cachedTotalItems = 0
        list.kuiklyInfo.realContentSize = 0
        list.kuiklyInfo.currentContentSize = 2116
        list.onItemCountChanged(30, viewportSize = 2116)
        assertTrue(list.kuiklyInfo.pendingScrollRangeRestore)
        assertNull(list.kuiklyInfo.realContentSize)
        list.consumePendingScrollRangeRestore(canScrollForward = true, viewportSize = 2116)
        assertFalse(list.kuiklyInfo.pendingScrollRangeRestore)
        // No scroll view: density falls back to 3, DEFAULT_CONTENT_SIZE is 3000dp.
        assertEquals(2116 + 3000 * 3, list.kuiklyInfo.currentContentSize)

        // 2. LazyGrid: 0 -> 20 even if realContentSize was cleared while still clamped
        val grid = LazyGridState()
        grid.kuiklyInfo.cachedTotalItems = 0
        grid.kuiklyInfo.realContentSize = null
        grid.kuiklyInfo.currentContentSize = 2116
        grid.onItemCountChanged(20, viewportSize = 2116)
        assertTrue(grid.kuiklyInfo.pendingScrollRangeRestore)
        grid.consumePendingScrollRangeRestore(canScrollForward = true, viewportSize = 2116)
        assertFalse(grid.kuiklyInfo.pendingScrollRangeRestore)
        assertEquals(2116 + 3000 * 3, grid.kuiklyInfo.currentContentSize)

        // 3. LazyStaggeredGrid: short list 3 -> 30 while clamped
        val staggered = LazyStaggeredGridState(0, 0)
        staggered.kuiklyInfo.cachedTotalItems = 3
        staggered.kuiklyInfo.realContentSize = 2116
        staggered.kuiklyInfo.currentContentSize = 2116
        staggered.onItemCountChanged(30, viewportSize = 2116)
        assertTrue(staggered.kuiklyInfo.pendingScrollRangeRestore)
        staggered.consumePendingScrollRangeRestore(canScrollForward = true, viewportSize = 2116)
        assertFalse(staggered.kuiklyInfo.pendingScrollRangeRestore)
        assertEquals(2116 + 3000 * 3, staggered.kuiklyInfo.currentContentSize)
    }

    @Test
    fun shortGrowthAndShrinkClearPendingScrollRangeRestore() {
        // Growth 1 -> 2 that still fits in viewport must NOT expand and must clear pending flag
        // so later unrelated measures do not observe stale state.
        val state = LazyListState()
        state.kuiklyInfo.cachedTotalItems = 1
        state.kuiklyInfo.realContentSize = 2116
        state.kuiklyInfo.currentContentSize = 2116
        state.onItemCountChanged(2, viewportSize = 2116)
        assertTrue(state.kuiklyInfo.pendingScrollRangeRestore)

        state.consumePendingScrollRangeRestore(canScrollForward = false, viewportSize = 2116)
        assertFalse(state.kuiklyInfo.pendingScrollRangeRestore)
        assertEquals(2116, state.kuiklyInfo.currentContentSize)

        // Later measure with canScrollForward = true without another growth stays untouched.
        state.consumePendingScrollRangeRestore(canScrollForward = true, viewportSize = 2116)
        assertEquals(2116, state.kuiklyInfo.currentContentSize)

        // Shrink clears any unconsumed pendingScrollRangeRestore.
        state.kuiklyInfo.pendingScrollRangeRestore = true
        state.onItemCountChanged(0, viewportSize = 2116)
        assertFalse(state.kuiklyInfo.pendingScrollRangeRestore)
        assertTrue(state.kuiklyInfo.offsetDirty)

        // Unclamped or unknown viewport drops pendingScrollRangeRestore without expanding.
        state.kuiklyInfo.currentContentSize = 5000
        state.kuiklyInfo.pendingScrollRangeRestore = true
        state.consumePendingScrollRangeRestore(canScrollForward = true, viewportSize = 2116)
        assertFalse(state.kuiklyInfo.pendingScrollRangeRestore)
        assertEquals(5000, state.kuiklyInfo.currentContentSize)

        state.kuiklyInfo.currentContentSize = 2116
        state.kuiklyInfo.pendingScrollRangeRestore = true
        state.consumePendingScrollRangeRestore(canScrollForward = true, viewportSize = 0)
        assertFalse(state.kuiklyInfo.pendingScrollRangeRestore)
        assertEquals(2116, state.kuiklyInfo.currentContentSize)
    }

    @Test
    fun measureHooksDoNotSubscribeSnapshotReadsOnCurrentContentSize() {
        val state = LazyListState()
        state.kuiklyInfo.cachedTotalItems = 3
        state.kuiklyInfo.realContentSize = 2116
        state.kuiklyInfo.currentContentSize = 2116

        val observedReads = mutableListOf<Any>()
        Snapshot.observe(readObserver = { observedReads.add(it) }) {
            state.onItemCountChanged(30, viewportSize = 2116)
            state.consumePendingScrollRangeRestore(canScrollForward = true, viewportSize = 2116)
        }

        assertTrue(observedReads.isEmpty(), "Expected no snapshot reads during measure hooks, got $observedReads")
        assertEquals(2116 + 3000 * 3, state.kuiklyInfo.currentContentSize)
    }

    @Test
    fun pendingForceExpandSurvivesReplacementAndBypassesDraggingAfterDelay() {
        val dispatcher = ManualDelayDispatcher()
        val state = LazyListState()
        val (scrollView, pageData) = createTestScrollView("android")
        scrollView.isDragging = true
        state.kuiklyInfo.scope = CoroutineScope(dispatcher)
        state.kuiklyInfo.scrollView = scrollView
        state.kuiklyInfo.pageData = pageData
        state.kuiklyInfo.androidBackgroundAlignmentState.onPageInvisible()
        state.kuiklyInfo.cachedTotalItems = 30
        state.kuiklyInfo.contentOffset = 500
        state.kuiklyInfo.offsetDirty = false

        // Control check: without forceExpand, isDragging == true blocks alignment after 150ms.
        state.tryExpandStartSizeNoScroll(forceExpand = false)
        dispatcher.advanceTimeBy(150)
        assertFalse(state.kuiklyInfo.offsetDirty)
        assertFalse(state.kuiklyInfo.pendingForceExpand)

        // Start a forceExpand = true job, then replace it 50ms later with forceExpand = false.
        state.tryExpandStartSizeNoScroll(forceExpand = true)
        assertTrue(state.kuiklyInfo.pendingForceExpand)
        dispatcher.advanceTimeBy(50)
        state.onItemCountChanged(3, viewportSize = 2116)
        state.kuiklyInfo.offsetDirty = false // isolate alignment execution check
        assertTrue(state.kuiklyInfo.pendingForceExpand)

        // 100ms later (old job would have fired at 150ms), cancelled old job must not fire or clear flag.
        dispatcher.advanceTimeBy(100)
        assertFalse(state.kuiklyInfo.offsetDirty)
        assertTrue(state.kuiklyInfo.pendingForceExpand)

        // 50ms later (new job reaches 150ms), inherited forceExpandNow bypasses isDragging and clears flag.
        dispatcher.advanceTimeBy(50)
        assertTrue(state.kuiklyInfo.offsetDirty)
        assertFalse(state.kuiklyInfo.pendingForceExpand)
    }

    @Test
    fun pendingForceExpandSurvivesOhosDelay25AndNullScopeDoesNotLeak() {
        // Null scope must not leak pendingForceExpand = true.
        val noScopeState = LazyListState()
        noScopeState.tryExpandStartSizeNoScroll(forceExpand = true)
        assertFalse(noScopeState.kuiklyInfo.pendingForceExpand)

        // OHOS branch 1 suspends for delay(25) after delay(150); cancelling during delay(25)
        // must not drop pendingForceExpand before the replacement job executes.
        val dispatcher = ManualDelayDispatcher()
        val state = LazyListState(firstVisibleItemIndex = 5)
        val (scrollView, pageData) = createTestScrollView("ohos")
        scrollView.isDragging = true
        state.kuiklyInfo.scope = CoroutineScope(dispatcher)
        state.kuiklyInfo.scrollView = scrollView
        state.kuiklyInfo.pageData = pageData
        state.kuiklyInfo.contentOffset = 0
        state.kuiklyInfo.offsetDirty = false

        state.tryExpandStartSizeNoScroll(forceExpand = true)
        dispatcher.advanceTimeBy(150)
        // Now suspended inside OHOS delay(25); flag must still be true.
        assertTrue(state.kuiklyInfo.pendingForceExpand)
        assertFalse(state.kuiklyInfo.offsetDirty)

        // Replace mid-delay(25) with forceExpand = false.
        dispatcher.advanceTimeBy(10)
        state.tryExpandStartSizeNoScroll(forceExpand = false)
        assertTrue(state.kuiklyInfo.pendingForceExpand)
        assertFalse(state.kuiklyInfo.offsetDirty)

        // Advance past replacement job's 150ms + 25ms.
        dispatcher.advanceTimeBy(150)
        assertTrue(state.kuiklyInfo.pendingForceExpand)
        dispatcher.advanceTimeBy(25)
        assertFalse(state.kuiklyInfo.pendingForceExpand)
        assertTrue(state.kuiklyInfo.offsetDirty)
    }

    @OptIn(ExperimentalFoundationApi::class)
    @Test
    fun pullToRefreshTopCheckAndShrinkGrowPaths() {
        // LazyList with PTR (index 0 = PTR item, index 1 = first content item)
        val listWithPtr = LazyListState(firstVisibleItemIndex = 1, firstVisibleItemScrollOffset = 0)
        listWithPtr.kuiklyInfo.hasPullToRefresh = true
        assertTrue(listWithPtr.isAtTop())
        // With topInset > 0, index 1 means PTR inset scrolled away -> not at top.
        listWithPtr.kuiklyInfo.pullToRefreshTopInsetPx = 120
        assertFalse(listWithPtr.isAtTop())

        // LazyGrid with PTR: shrinking 30 -> 1 (only PTR header left) marks offsetDirty and clears exact size.
        val gridWithPtr = LazyGridState(firstVisibleItemIndex = 1, firstVisibleItemScrollOffset = 0)
        gridWithPtr.kuiklyInfo.hasPullToRefresh = true
        assertTrue(gridWithPtr.isAtTop())
        gridWithPtr.kuiklyInfo.cachedTotalItems = 31
        gridWithPtr.kuiklyInfo.realContentSize = 8000
        gridWithPtr.onItemCountChanged(1, viewportSize = 2116)
        assertTrue(gridWithPtr.kuiklyInfo.offsetDirty)
        assertNull(gridWithPtr.kuiklyInfo.realContentSize)

        // Reloading from PTR-only (1 -> 31) while clamped immediately restores scroll range on measure.
        gridWithPtr.kuiklyInfo.currentContentSize = 2116
        gridWithPtr.onItemCountChanged(31, viewportSize = 2116)
        assertTrue(gridWithPtr.kuiklyInfo.pendingScrollRangeRestore)
        gridWithPtr.consumePendingScrollRangeRestore(canScrollForward = true, viewportSize = 2116)
        assertFalse(gridWithPtr.kuiklyInfo.pendingScrollRangeRestore)
        assertEquals(2116 + 3000 * 3, gridWithPtr.kuiklyInfo.currentContentSize)
    }

    @Test
    fun resetAndReuseClearPendingScrollFlags() {
        val state = LazyListState()
        state.kuiklyInfo.pendingForceExpand = true
        state.kuiklyInfo.pendingScrollRangeRestore = true
        state.kuiklyInfo.resetForNewScrollView()
        assertFalse(state.kuiklyInfo.pendingForceExpand)
        assertFalse(state.kuiklyInfo.pendingScrollRangeRestore)

        val (scrollView, _) = createTestScrollView("android")
        state.kuiklyInfo.scrollView = scrollView
        state.kuiklyInfo.pendingForceExpand = true
        state.kuiklyInfo.pendingScrollRangeRestore = true
        restoreScrollerViewOnReuse(
            sv = scrollView,
            kuiklyInfo = state.kuiklyInfo,
            isPagerView = false,
            orientation = Orientation.Vertical,
        )
        assertFalse(state.kuiklyInfo.pendingForceExpand)
        assertFalse(state.kuiklyInfo.pendingScrollRangeRestore)
    }

    @Test
    fun onItemCountChangedHandlesInitialLoadGrowAndShrink() {
        val state = LazyListState()
        state.kuiklyInfo.realContentSize = null
        state.kuiklyInfo.cachedTotalItems = 0

        // Initial load from 0 with unknown realContentSize keeps realContentSize untouched and clean
        state.onItemCountChanged(10)
        assertEquals(10, state.kuiklyInfo.cachedTotalItems)
        assertFalse(state.kuiklyInfo.offsetDirty)

        // Shrink marks offsetDirty and invalidates realContentSize
        state.kuiklyInfo.realContentSize = 5000
        state.onItemCountChanged(3)
        assertEquals(3, state.kuiklyInfo.cachedTotalItems)
        assertTrue(state.kuiklyInfo.offsetDirty)
        assertNull(state.kuiklyInfo.realContentSize)

        // Grow after measured empty (cachedTotalItems == 0, realContentSize == 0) invalidates realContentSize
        state.kuiklyInfo.cachedTotalItems = 0
        state.kuiklyInfo.realContentSize = 0
        state.kuiklyInfo.offsetDirty = false
        state.onItemCountChanged(5)
        assertEquals(5, state.kuiklyInfo.cachedTotalItems)
        assertFalse(state.kuiklyInfo.offsetDirty)
        assertNull(state.kuiklyInfo.realContentSize)
    }

    @Test
    fun deferredAndroidOffsetAlignmentReturnsDeferredAndKeepsOffsetDirty() {
        val dummyPager = object : Pager() {
            override fun body(): ViewBuilder = {}
        }
        val scope = object : PagerScope {
            override val pagerId: String = "test_pager"
            override fun getPager(): IPager = dummyPager
        }
        val state = LazyListState()
        state.kuiklyInfo.scrollView = ScrollerView<ScrollerAttr, ScrollerEvent>()
        state.kuiklyInfo.pageData = PageData(scope).apply {
            init(JSONObject().apply { put("platform", "android") })
        }
        state.kuiklyInfo.androidBackgroundAlignmentState.onPageInvisible()
        state.kuiklyInfo.offsetDirty = false

        val result = state.applyScrollViewOffsetDelta(-200)

        assertEquals(OffsetAlignmentResult.DEFERRED, result)
        assertTrue(state.kuiklyInfo.offsetDirty)
    }

    @Test
    fun zeroDeltaOrMissingScrollViewReturnsSkipped() {
        val state = LazyListState()
        assertEquals(OffsetAlignmentResult.SKIPPED, state.applyScrollViewOffsetDelta(-200))

        state.kuiklyInfo.scrollView = ScrollerView<ScrollerAttr, ScrollerEvent>()
        assertEquals(OffsetAlignmentResult.SKIPPED, state.applyScrollViewOffsetDelta(0))
    }

    private fun createTestScrollView(platform: String): Pair<ScrollerView<ScrollerAttr, ScrollerEvent>, PageData> {
        val dummyPager = object : Pager() {
            override fun body(): ViewBuilder = {}
            override fun pagerDensity(): Float = 3f
        }
        val scope = object : PagerScope {
            override val pagerId: String = "test_pager"
            override fun getPager(): IPager = dummyPager
        }
        val pageData = PageData(scope).apply {
            init(JSONObject().apply { put("platform", platform) })
        }
        val scrollView = object : ScrollerView<ScrollerAttr, ScrollerEvent>() {
            override fun getPager(): IPager = dummyPager
        }
        return scrollView to pageData
    }

    private fun emptyMeasureResult(width: Int, height: Int): MeasureResult = object : MeasureResult {
        override val width: Int = width
        override val height: Int = height
        override val alignmentLines: Map<AlignmentLine, Int> = emptyMap()
        override fun placeChildren() {}
    }

    @OptIn(InternalCoroutinesApi::class, ExperimentalCoroutinesApi::class)
    private class ManualDelayDispatcher : CoroutineDispatcher(), Delay {
        private data class Scheduled(
            val dueTimeMs: Long,
            val continuation: CancellableContinuation<Unit>,
        )

        private var nowMs: Long = 0L
        private val pending = mutableListOf<Scheduled>()

        override fun dispatch(context: CoroutineContext, block: Runnable) {
            block.run()
        }

        override fun scheduleResumeAfterDelay(
            timeMillis: Long,
            continuation: CancellableContinuation<Unit>,
        ) {
            val entry = Scheduled(nowMs + timeMillis, continuation)
            pending.add(entry)
            continuation.invokeOnCancellation {
                pending.remove(entry)
            }
        }

        fun advanceTimeBy(deltaMs: Long) {
            val targetMs = nowMs + deltaMs
            while (true) {
                val next = pending.minByOrNull { it.dueTimeMs } ?: break
                if (next.dueTimeMs > targetMs) break
                pending.remove(next)
                nowMs = next.dueTimeMs
                if (next.continuation.isActive) {
                    with(next.continuation) { resumeUndispatched(Unit) }
                }
            }
            nowMs = targetMs
        }
    }
}
