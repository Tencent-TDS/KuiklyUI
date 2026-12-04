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

package com.tencent.kuikly.compose.ui.draw

import com.tencent.kuikly.compose.ui.graphics.Color
import com.tencent.kuikly.compose.ui.graphics.ColorFilter
import com.tencent.kuikly.core.base.attr.ColorMatrix as KuiklyColorMatrix
import com.tencent.kuikly.core.views.ImageAttr
import com.tencent.kuikly.core.views.ImageConst
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class PainterColorFilterTest {

    @Test
    fun tintColorDoesNotEmitRedundantColorFilterResetWhenUnset() {
        val attr = ImageAttr()
        applyColorFilterToImageAttr(attr, ColorFilter.tint(Color.Red))

        assertEquals(Color.Red.toKuiklyColor().toString(), attr.getProp(ImageConst.TINT_COLOR))
        assertNull(attr.getProp(ImageConst.COLOR_FILTER))
    }

    @Test
    fun switchingFromColorMatrixToTintClearsPreviousColorFilter() {
        val attr = ImageAttr()
        val matrix = KuiklyColorMatrix.rec709Gray
        applyColorFilterToImageAttr(attr, ColorFilter.colorMatrix(matrix))
        assertNotNull(attr.getProp(ImageConst.COLOR_FILTER))
        assertNull(attr.getProp(ImageConst.TINT_COLOR))

        applyColorFilterToImageAttr(attr, ColorFilter.tint(Color.Blue))
        assertEquals(Color.Blue.toKuiklyColor().toString(), attr.getProp(ImageConst.TINT_COLOR))
        assertEquals("", attr.getProp(ImageConst.COLOR_FILTER))
    }

    @Test
    fun switchingFromTintToColorMatrixClearsPreviousTintColor() {
        val attr = ImageAttr()
        applyColorFilterToImageAttr(attr, ColorFilter.tint(Color.Red))
        assertEquals(Color.Red.toKuiklyColor().toString(), attr.getProp(ImageConst.TINT_COLOR))

        val matrix = KuiklyColorMatrix.rec709Gray
        applyColorFilterToImageAttr(attr, ColorFilter.colorMatrix(matrix))
        assertEquals(matrix.toColorMatrixString(), attr.getProp(ImageConst.COLOR_FILTER))
        assertEquals("", attr.getProp(ImageConst.TINT_COLOR))
    }

    @Test
    fun clearingColorFilterResetsOnlyPreviouslySetProps() {
        val attr = ImageAttr()
        applyColorFilterToImageAttr(attr, ColorFilter.tint(Color.Red))
        applyColorFilterToImageAttr(attr, null)

        assertEquals("", attr.getProp(ImageConst.TINT_COLOR))
        assertNull(attr.getProp(ImageConst.COLOR_FILTER))
    }
}
