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

package com.tencent.kuikly.demo.pages.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.tencent.kuikly.compose.ComposeContainer
import com.tencent.kuikly.compose.foundation.Canvas
import com.tencent.kuikly.compose.foundation.background
import com.tencent.kuikly.compose.foundation.layout.Column
import com.tencent.kuikly.compose.foundation.layout.fillMaxSize
import com.tencent.kuikly.compose.foundation.layout.fillMaxWidth
import com.tencent.kuikly.compose.foundation.layout.height
import com.tencent.kuikly.compose.foundation.layout.padding
import com.tencent.kuikly.compose.material3.Text
import com.tencent.kuikly.compose.setContent
import com.tencent.kuikly.compose.ui.Modifier
import com.tencent.kuikly.compose.ui.geometry.Offset
import com.tencent.kuikly.compose.ui.geometry.Size
import com.tencent.kuikly.compose.ui.graphics.Color
import com.tencent.kuikly.compose.ui.graphics.drawscope.Stroke
import com.tencent.kuikly.compose.ui.platform.LocalActivity
import com.tencent.kuikly.compose.ui.text.ExperimentalTextApi
import com.tencent.kuikly.compose.ui.text.TextStyle
import com.tencent.kuikly.compose.ui.text.drawText
import com.tencent.kuikly.compose.ui.text.drawTextAtBaseline
import com.tencent.kuikly.compose.ui.text.font.FontWeight
import com.tencent.kuikly.compose.ui.text.rememberTextMeasurer
import com.tencent.kuikly.compose.ui.text.style.TextAlign
import com.tencent.kuikly.compose.ui.unit.dp
import com.tencent.kuikly.compose.ui.unit.sp
import com.tencent.kuikly.core.annotations.Page

@Page("CanvasTextDemo")
class CanvasTextDemo : ComposeContainer() {
    override fun willInit() {
        super.willInit()
        setContent {
            Column(
                Modifier.fillMaxSize().background(Color.White)
                    .padding(top = LocalActivity.current.pageData.statusBarHeight.dp)
                    .padding(20.dp)
            ) {
                Text("Canvas text", fontSize = 24.sp, fontWeight = FontWeight.Bold)
                Text("Left: topLeft     Right: baseline", fontSize = 16.sp)
                Text("Blue: line box     Red: baseline", fontSize = 14.sp)
                BaselineSample("Agjp", TextStyle(fontSize = 16.sp))
                BaselineSample("Agjp", TextStyle(fontSize = 28.sp, fontWeight = FontWeight.Bold))
                BaselineSample("中文 Ag", TextStyle(fontSize = 22.sp))
                Text("Multiline: \\n + textAlign", fontSize = 14.sp)
                MultilineSample()
            }
        }
    }
}

@OptIn(ExperimentalTextApi::class)
@Composable
private fun BaselineSample(label: String, style: TextStyle) {
    val measurer = rememberTextMeasurer()
    val layout = remember(measurer, label, style) { measurer.measure(label, style) }
    Canvas(Modifier.fillMaxWidth().height(72.dp)) {
        val top = 16.dp.toPx()
        val baseline = top + layout.firstBaseline
        val right = size.width / 2f
        val box = Size(layout.size.width.toFloat(), layout.size.height.toFloat())
        val border = Color(0xFF327BA8)
        drawRect(border, Offset(0f, top), box, style = Stroke(1.dp.toPx()))
        drawRect(border, Offset(right, top), box, style = Stroke(1.dp.toPx()))
        drawLine(Color(0xFFCF4B43), Offset(0f, baseline), Offset(size.width, baseline), 1.dp.toPx())
        drawText(layout, topLeft = Offset(0f, top))
        drawTextAtBaseline(label, origin = Offset(right, baseline), style = style)
    }
}

@OptIn(ExperimentalTextApi::class)
@Composable
private fun MultilineSample() {
    val text = "Agjp 中文\nSecond line\nThird"
    val style = TextStyle(fontSize = 16.sp)
    val measurer = rememberTextMeasurer()
    val startLayout = remember(measurer) { measurer.measure(text, style) }
    val centerLayout = remember(measurer) {
        measurer.measure(text, style.copy(textAlign = TextAlign.Center))
    }
    val border = Color(0xFF327BA8)
    val lineBoxColor = Color(0xFF6BAED6)
    val baselineColor = Color(0xFFCF4B43)
    val lastBaselineColor = Color(0xFF2E8B57)

    val lineSummary = remember(startLayout) {
        (0 until startLayout.lineCount).joinToString("  ") { i ->
            "L$i[${startLayout.getLineStart(i)}..${startLayout.getLineEnd(i, visibleEnd = true)}]"
        }
    }
    Text("lines=${startLayout.lineCount}  $lineSummary", fontSize = 12.sp, color = Color.DarkGray)

    Canvas(Modifier.fillMaxWidth().height(100.dp)) {
        val top = 12.dp.toPx()
        val right = size.width / 2f
        listOf(startLayout to 0f, centerLayout to right).forEach { (layout, x) ->
            val box = Size(layout.size.width.toFloat(), layout.size.height.toFloat())
            drawRect(border, Offset(x, top), box, style = Stroke(1.dp.toPx()))
            for (i in 0 until layout.lineCount) {
                val lineLeft = x + layout.getLineLeft(i)
                val lineTop = top + layout.getLineTop(i)
                val lineWidth = layout.getLineRight(i) - layout.getLineLeft(i)
                val lineHeight = layout.getLineBottom(i) - layout.getLineTop(i)
                drawRect(
                    lineBoxColor,
                    Offset(lineLeft, lineTop),
                    Size(lineWidth, lineHeight),
                    style = Stroke(0.75.dp.toPx())
                )
                val lineBaseline = top + layout.getLineBaseline(i)
                val color = if (i == layout.lineCount - 1) lastBaselineColor else baselineColor
                drawLine(
                    color,
                    Offset(lineLeft, lineBaseline),
                    Offset(lineLeft + lineWidth, lineBaseline),
                    1.dp.toPx()
                )
            }
            drawText(layout, topLeft = Offset(x, top))
        }
    }

    Canvas(Modifier.fillMaxWidth().height(80.dp)) {
        val baseline = 24.dp.toPx()
        drawLine(baselineColor, Offset(0f, baseline), Offset(size.width, baseline), 1.dp.toPx())
        drawTextAtBaseline(text, origin = Offset(0f, baseline), style = style)
    }
}
