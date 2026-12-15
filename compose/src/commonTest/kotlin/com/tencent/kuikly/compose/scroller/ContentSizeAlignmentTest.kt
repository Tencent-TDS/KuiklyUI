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
import kotlinx.coroutines.CoroutineScope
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

    private fun emptyMeasureResult(width: Int, height: Int): MeasureResult = object : MeasureResult {
        override val width: Int = width
        override val height: Int = height
        override val alignmentLines: Map<AlignmentLine, Int> = emptyMap()
        override fun placeChildren() {}
    }
}
