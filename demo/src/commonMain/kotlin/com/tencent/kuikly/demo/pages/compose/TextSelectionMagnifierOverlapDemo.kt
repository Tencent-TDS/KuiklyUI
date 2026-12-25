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

package com.tencent.kuikly.demo.pages.compose

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.tencent.kuikly.compose.ComposeContainer
import com.tencent.kuikly.compose.foundation.background
import com.tencent.kuikly.compose.foundation.clickable
import com.tencent.kuikly.compose.foundation.gestures.detectTapGestures
import com.tencent.kuikly.compose.foundation.layout.Arrangement
import com.tencent.kuikly.compose.foundation.layout.Box
import com.tencent.kuikly.compose.foundation.layout.Column
import com.tencent.kuikly.compose.foundation.layout.Row
import com.tencent.kuikly.compose.foundation.layout.Spacer
import com.tencent.kuikly.compose.foundation.layout.fillMaxSize
import com.tencent.kuikly.compose.foundation.layout.fillMaxWidth
import com.tencent.kuikly.compose.foundation.layout.height
import com.tencent.kuikly.compose.foundation.layout.padding
import com.tencent.kuikly.compose.foundation.shape.RoundedCornerShape
import com.tencent.kuikly.compose.foundation.text.selection.LocalTextSelectionColors
import com.tencent.kuikly.compose.foundation.text.selection.TextSelectionColors
import com.tencent.kuikly.compose.material3.Text
import com.tencent.kuikly.compose.setContent
import com.tencent.kuikly.compose.text.SelectionContainer
import com.tencent.kuikly.compose.text.TextSelectionType
import com.tencent.kuikly.compose.text.rememberSelectionContainerState
import com.tencent.kuikly.compose.ui.Alignment
import com.tencent.kuikly.compose.ui.Modifier
import com.tencent.kuikly.compose.ui.draw.clip
import com.tencent.kuikly.compose.ui.graphics.Color
import com.tencent.kuikly.compose.ui.input.pointer.pointerInput
import com.tencent.kuikly.compose.ui.platform.LocalDensity
import com.tencent.kuikly.compose.ui.text.font.FontWeight
import com.tencent.kuikly.compose.ui.unit.dp
import com.tencent.kuikly.compose.ui.unit.sp
import com.tencent.kuikly.core.annotations.Page

/**
 * 复现 iOS 划词放大镜透出底层文字重叠问题：
 * 业务场景（每日速读卡片 / Rena 对话气泡）中，背景色设在外层卡片/气泡容器上，
 * 内层 SelectionContainer 本身未设置背景色（透明）。
 * 拖拽游标触发 KRTextMagnifierView 时，放大镜内会同时看到放大文字和底层原字号文字。
 */
@Page("TextSelectionMagnifierOverlapDemo")
internal class TextSelectionMagnifierOverlapDemo : ComposeContainer() {
    override fun willInit() {
        super.willInit()
        setContent {
            val selectionColors = TextSelectionColors(
                handleColor = Color(0xFF1976D2),
                backgroundColor = Color(0xFF1976D2).copy(alpha = 0.25f)
            )
            CompositionLocalProvider(LocalTextSelectionColors provides selectionColors) {
                MagnifierOverlapReproContent()
            }
        }
    }
}

@Composable
private fun MagnifierOverlapReproContent() {
    val readingSelectionState = rememberSelectionContainerState()
    val bubbleSelectionState = rememberSelectionContainerState()
    val controlSelectionState = rememberSelectionContainerState()
    val density = LocalDensity.current

    val readingInitialX = with(density) { 56.dp.toPx() }
    val readingInitialY = with(density) { 28.dp.toPx() }
    val bubbleInitialX = with(density) { 48.dp.toPx() }
    val bubbleInitialY = with(density) { 20.dp.toPx() }

    var statusText by remember { mutableStateOf("待触发：已自动预选中每日速读文本，直接拖动游标即可触发放大镜") }

    // 页面首帧自动创建一处选区，用户一进入即可直接拖动游标复现放大镜重叠
    LaunchedEffect(Unit) {
        readingSelectionState.createSelection(readingInitialX, readingInitialY, TextSelectionType.WORD)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF2F4F7))
            .padding(16.dp)
    ) {
        Text(
            text = "iOS 划词放大镜透出重叠复现",
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF1A1A1A)
        )
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = statusText,
            fontSize = 12.sp,
            color = Color(0xFF555555)
        )

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF1976D2))
                    .clickable {
                        readingSelectionState.createSelection(readingInitialX, readingInitialY, TextSelectionType.WORD)
                        statusText = "每日速读已选中，请拖动左右游标观察放大镜"
                    }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "选中每日速读",
                    fontSize = 13.sp,
                    color = Color.White,
                    fontWeight = FontWeight.Medium
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF00897B))
                    .clickable {
                        bubbleSelectionState.createSelection(bubbleInitialX, bubbleInitialY, TextSelectionType.WORD)
                        statusText = "Rena 气泡已选中，请拖动左右游标观察放大镜"
                    }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "选中对话气泡",
                    fontSize = 13.sp,
                    color = Color.White,
                    fontWeight = FontWeight.Medium
                )
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(8.dp))
                    .background(Color(0xFF757575))
                    .clickable {
                        readingSelectionState.clearSelection()
                        bubbleSelectionState.clearSelection()
                        controlSelectionState.clearSelection()
                        statusText = "已清除选区，可长按任意文本重新选中"
                    }
                    .padding(vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "清除选区",
                    fontSize = 13.sp,
                    color = Color.White,
                    fontWeight = FontWeight.Medium
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // 场景 1：每日速读卡片（外层卡片有白色背景，内层 SelectionContainer 无背景色）
        Text(
            text = "场景1：每日速读卡片（SelectionContainer 无背景，透出底层文字）",
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color(0xFFD32F2F)
        )
        Spacer(modifier = Modifier.height(6.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color.White)
                .padding(16.dp)
        ) {
            SelectionContainer(
                state = readingSelectionState,
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onLongPress = { offset ->
                                readingSelectionState.createSelection(offset.x, offset.y, TextSelectionType.WORD)
                            }
                        )
                    },
                onSelectStart = { frame ->
                    statusText = "每日速读选区开始: (${frame.x.toInt()}, ${frame.y.toInt()})"
                },
                onSelectChange = { frame ->
                    statusText = "每日速读选区变化中，请观察放大镜内是否重影"
                }
            ) {
                Column {
                    Text(
                        text = "每日速读 · AI 工程实践摘要",
                        fontSize = 16.sp,
                        fontWeight = FontWeight.Bold,
                        color = Color(0xFF111111)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "在跨端渲染架构中，当外层卡片容器承担背景色与圆角裁切，而内层 SelectionContainer 保持透明时，iOS 自绘放大镜若以透明画布截取透明容器，将导致下方原文直接透出并与放大文字重叠。",
                        fontSize = 15.sp,
                        color = Color(0xFF222222)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = "引用来源：KuiklyIOSRender KRTextMagnifierView 源码核对记录",
                        fontSize = 13.sp,
                        color = Color(0xFF666666)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // 场景 2：Rena 对话气泡（外层气泡有浅蓝背景，内层 SelectionContainer 无背景色）
        Text(
            text = "场景2：Rena 对话气泡（SelectionContainer 无背景，透出底层文字）",
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color(0xFFD32F2F)
        )
        Spacer(modifier = Modifier.height(6.dp))

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFFE3F2FD))
                .padding(14.dp)
        ) {
            SelectionContainer(
                state = bubbleSelectionState,
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onLongPress = { offset ->
                                bubbleSelectionState.createSelection(offset.x, offset.y, TextSelectionType.WORD)
                            }
                        )
                    },
                onSelectStart = { frame ->
                    statusText = "Rena 气泡选区开始: (${frame.x.toInt()}, ${frame.y.toInt()})"
                }
            ) {
                Text(
                    text = "Rena 回复：请长按此气泡内任意文字并拖动左右游标，放大镜中会同时出现放大后的气泡文本与下方原字号文本，形成重影。",
                    fontSize = 15.sp,
                    color = Color(0xFF0D47A1)
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // 场景 3：对照组（直接给 SelectionContainer 设置背景色，不重叠）
        Text(
            text = "对照组：背景色直接设在 SelectionContainer 上（无重叠）",
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color(0xFF2E7D32)
        )
        Spacer(modifier = Modifier.height(6.dp))

        SelectionContainer(
            state = controlSelectionState,
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFFFFFDE7))
                .pointerInput(Unit) {
                    detectTapGestures(
                        onLongPress = { offset ->
                            controlSelectionState.createSelection(offset.x, offset.y, TextSelectionType.WORD)
                        }
                    )
                }
                .padding(16.dp)
        ) {
            Text(
                text = "对照组文本：由于背景色直接设置在 SelectionContainer 上，containerView 本身是不透明的，放大镜截屏带有底色，不会透出下方文字。",
                fontSize = 15.sp,
                color = Color(0xFF333333)
            )
        }
    }
}
