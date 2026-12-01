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

package com.tencent.kuikly.core.views.shadow

import com.tencent.kuikly.core.base.AbstractBaseView
import com.tencent.kuikly.core.base.PagerScope
import com.tencent.kuikly.core.base.Shadow
import com.tencent.kuikly.core.base.Size
import com.tencent.kuikly.core.base.ViewConst
import com.tencent.kuikly.core.views.FontStyle
import com.tencent.kuikly.core.views.FontWeight
import com.tencent.kuikly.core.views.TextConst

open class TextShadow(pagerId: String, viewRef: Int, viewName: String) : Shadow(
    pagerId, viewRef,
    viewName
) {
    var isDirty = true
        private set
    private var lastWidth: Float? = null
    private var lastHeight: Float? = null
    private var lastSize: Size? = null
    internal var calculateFromCache = false
        private set

    override fun setProp(key: String, value: Any) {
        super.setProp(key, value)
        markDirty()
    }

    override fun calculateRenderViewSize(width: Float, height: Float): Size {
        if (!isDirty
            && lastWidth == width
            && lastHeight == height
            && lastSize != null
        ) {
            calculateFromCache = true
            return lastSize!!
        }
        calculateFromCache = false
        val size = super.calculateRenderViewSize(width, height)
        markNotDirty()
        lastWidth = width
        lastHeight = height
        lastSize = size
        return size
    }

    fun markDirty() {
        if (isDirty) {
            return
        }
        isDirty = true
        lastSize = null
    }

    private fun markNotDirty() {
        isDirty = false
    }

    companion object {
        /**
         * 内部使用：测量单行文本尺寸（单位 dp）。
         */
        fun measureOnce(
            scope: PagerScope,
            text: String,
            fontSize: Float,
            fontStyle: FontStyle = FontStyle.NORMAL,
            fontWeight: FontWeight = FontWeight.NORMAL,
            fontFamily: String = ""
        ): Size = measureOnce(
            scope.pagerId,
            AbstractBaseView.allocateNativeRef(),
            text,
            fontSize,
            fontStyle,
            fontWeight,
            fontFamily
        )

        internal fun measureOnce(
            pagerId: String,
            ref: Int,
            text: String,
            fontSize: Float,
            fontStyle: FontStyle,
            fontWeight: FontWeight,
            fontFamily: String
        ): Size {
            val shadow = TextShadow(pagerId, ref, ViewConst.TYPE_RICH_TEXT)
            return try {
                shadow.setProp("text", text)
                shadow.setProp(TextConst.FONT_STYLE, fontStyle.value)
                shadow.setProp(TextConst.FONT_WEIGHT, fontWeight.value)
                shadow.setProp(TextConst.FONT_SIZE, fontSize)
                shadow.setProp(TextConst.TEXT_USE_DP_FONT_SIZE_DIM, 1)
                if (fontFamily.isNotEmpty()) shadow.setProp(TextConst.FONT_FAMILY, fontFamily)
                shadow.calculateRenderViewSize(100000f, 100000f)
            } finally {
                shadow.removeFromParentComponent()
            }
        }
    }
}