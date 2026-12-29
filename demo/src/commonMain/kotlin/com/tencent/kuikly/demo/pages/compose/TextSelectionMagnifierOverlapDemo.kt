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
import com.tencent.kuikly.compose.foundation.Image
import com.tencent.kuikly.compose.foundation.LiquidGlassStyle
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
import com.tencent.kuikly.compose.foundation.liquidGlass
import com.tencent.kuikly.compose.foundation.lazy.LazyColumn
import com.tencent.kuikly.compose.foundation.shape.RoundedCornerShape
import com.tencent.kuikly.compose.foundation.text.selection.LocalTextSelectionColors
import com.tencent.kuikly.compose.foundation.text.selection.TextSelectionColors
import com.tencent.kuikly.compose.material3.Text
import com.tencent.kuikly.compose.resources.DrawableResource
import com.tencent.kuikly.compose.resources.InternalResourceApi
import com.tencent.kuikly.compose.resources.painterResource
import com.tencent.kuikly.compose.setContent
import com.tencent.kuikly.compose.text.SelectionContainer
import com.tencent.kuikly.compose.text.TextSelectionType
import com.tencent.kuikly.compose.text.rememberSelectionContainerState
import com.tencent.kuikly.compose.ui.Alignment
import com.tencent.kuikly.compose.ui.Modifier
import com.tencent.kuikly.compose.ui.draw.clip
import com.tencent.kuikly.compose.ui.graphics.Brush
import com.tencent.kuikly.compose.ui.graphics.Color
import com.tencent.kuikly.compose.ui.input.pointer.pointerInput
import com.tencent.kuikly.compose.ui.layout.ContentScale
import com.tencent.kuikly.compose.ui.platform.LocalDensity
import com.tencent.kuikly.compose.ui.text.font.FontWeight
import com.tencent.kuikly.compose.ui.unit.dp
import com.tencent.kuikly.compose.ui.unit.sp
import com.tencent.kuikly.core.annotations.Page
import com.tencent.kuikly.core.base.attr.ImageUri

@OptIn(InternalResourceApi::class)
private val demoPenguinBg by lazy(LazyThreadSafetyMode.NONE) {
    DrawableResource(ImageUri.commonAssets("penguin2.png").toUrl(""))
}

/**
 * 复现并验证 iOS 划词放大镜在多种背景下的还原效果：
 * 1. 纯色卡片（外层白底）
 * 2. 纯色对话气泡（外层浅蓝底）
 * 3. 渐变背景卡片
 * 4. 同级兄弟节点铺底（Box 兄弟背景）
 * 5. 图片铺底背景（Image + 半透明遮罩）
 * 6. 液态玻璃背景（LiquidGlass）
 * 7. 对照组（SelectionContainer 自身带背景色）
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
    val gradientSelectionState = rememberSelectionContainerState()
    val siblingSelectionState = rememberSelectionContainerState()
    val imageSelectionState = rememberSelectionContainerState()
    val glassSelectionState = rememberSelectionContainerState()
    val controlSelectionState = rememberSelectionContainerState()
    val density = LocalDensity.current

    val readingInitialX = with(density) { 56.dp.toPx() }
    val readingInitialY = with(density) { 28.dp.toPx() }
    val bubbleInitialX = with(density) { 48.dp.toPx() }
    val bubbleInitialY = with(density) { 20.dp.toPx() }
    val gradientInitialX = with(density) { 56.dp.toPx() }
    val gradientInitialY = with(density) { 20.dp.toPx() }
    val commonInitialX = with(density) { 48.dp.toPx() }
    val commonInitialY = with(density) { 20.dp.toPx() }

    var statusText by remember { mutableStateOf("待触发：可点击上方按钮快速选中，或长按任意卡片文字拖动游标") }

    LaunchedEffect(Unit) {
        readingSelectionState.createSelection(readingInitialX, readingInitialY, TextSelectionType.WORD)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF2F4F7))
            .padding(start = 16.dp, end = 16.dp, top = 48.dp, bottom = 32.dp)
    ) {
        item {
            Column(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "iOS 划词放大镜多背景还原测试",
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

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DemoActionChip(
                title = "每日速读",
                color = Color(0xFF1976D2),
                modifier = Modifier.weight(1f)
            ) {
                readingSelectionState.createSelection(readingInitialX, readingInitialY, TextSelectionType.WORD)
                statusText = "每日速读已选中，请拖动游标观察白底还原"
            }
            DemoActionChip(
                title = "对话气泡",
                color = Color(0xFF00897B),
                modifier = Modifier.weight(1f)
            ) {
                bubbleSelectionState.createSelection(bubbleInitialX, bubbleInitialY, TextSelectionType.WORD)
                statusText = "Rena 气泡已选中，请拖动游标观察浅蓝底还原"
            }
            DemoActionChip(
                title = "渐变卡片",
                color = Color(0xFF7B1FA2),
                modifier = Modifier.weight(1f)
            ) {
                gradientSelectionState.createSelection(gradientInitialX, gradientInitialY, TextSelectionType.WORD)
                statusText = "渐变卡片已选中，请从左到右拖动游标观察渐变过渡"
            }
            DemoActionChip(
                title = "清除选区",
                color = Color(0xFF757575),
                modifier = Modifier.weight(1f)
            ) {
                readingSelectionState.clearSelection()
                bubbleSelectionState.clearSelection()
                gradientSelectionState.clearSelection()
                siblingSelectionState.clearSelection()
                imageSelectionState.clearSelection()
                glassSelectionState.clearSelection()
                controlSelectionState.clearSelection()
                statusText = "已清除所有选区，可长按任意文本重新选中"
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DemoActionChip(
                title = "同级铺底",
                color = Color(0xFFE65100),
                modifier = Modifier.weight(1f)
            ) {
                siblingSelectionState.createSelection(commonInitialX, commonInitialY, TextSelectionType.WORD)
                statusText = "同级兄弟铺底已选中，请拖动游标观察放大镜"
            }
            DemoActionChip(
                title = "图片背景",
                color = Color(0xFF283593),
                modifier = Modifier.weight(1f)
            ) {
                imageSelectionState.createSelection(commonInitialX, commonInitialY, TextSelectionType.WORD)
                statusText = "图片背景已选中，请拖动游标观察图片纹理是否还原"
            }
            DemoActionChip(
                title = "液态玻璃",
                color = Color(0xFF0277BD),
                modifier = Modifier.weight(1f)
            ) {
                glassSelectionState.createSelection(commonInitialX, commonInitialY, TextSelectionType.WORD)
                statusText = "液态玻璃已选中，请拖动游标观察玻璃折射底色"
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // 场景 1：每日速读卡片（外层白色背景）
        SectionTitle("场景1：每日速读卡片（纯色白底外层容器）", Color(0xFFD32F2F))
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
                        text = "在跨端渲染架构中，当外层卡片容器承担背景色与圆角裁切，而内层 SelectionContainer 保持透明时，iOS 放大镜通过局部快照保留真实底层像素，不会出现重影。",
                        fontSize = 15.sp,
                        color = Color(0xFF222222)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // 场景 2：Rena 对话气泡（外层浅蓝背景）
        SectionTitle("场景2：Rena 对话气泡（纯色浅蓝外层容器）", Color(0xFF00897B))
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
                    text = "Rena 回复：请长按此气泡内任意文字并拖动左右游标，放大镜内应精准还原浅蓝气泡底色且无重影。",
                    fontSize = 15.sp,
                    color = Color(0xFF0D47A1)
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // 场景 3：渐变背景卡片
        SectionTitle("场景3：渐变背景卡片（线性渐变外层容器）", Color(0xFF7B1FA2))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color(0xFFBBDEFB),
                            Color(0xFFE1BEE7),
                            Color(0xFFFFCDD2),
                        )
                    )
                )
                .padding(14.dp)
        ) {
            SelectionContainer(
                state = gradientSelectionState,
                modifier = Modifier
                    .fillMaxWidth()
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onLongPress = { offset ->
                                gradientSelectionState.createSelection(offset.x, offset.y, TextSelectionType.WORD)
                            }
                        )
                    },
                onSelectStart = { frame ->
                    statusText = "渐变卡片选区开始: (${frame.x.toInt()}, ${frame.y.toInt()})"
                }
            ) {
                Text(
                    text = "渐变色背景测试：请从左侧浅蓝区域一路拖动游标到中间浅紫、右侧浅粉区域，放大镜底色应随手指位置实时变化。",
                    fontSize = 15.sp,
                    color = Color(0xFF1A1A1A)
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // 场景 4：同级兄弟节点铺底（Box 内兄弟色块 + SelectionContainer）
        SectionTitle("场景4：同级兄弟节点铺底（Box 兄弟节点作背景）", Color(0xFFE65100))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
        ) {
            // 兄弟背景层（不在 SelectionContainer 的 superview 链上）
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(
                                Color(0xFFFFF3E0),
                                Color(0xFFFFE0B2),
                            )
                        )
                    )
            )
            SelectionContainer(
                state = siblingSelectionState,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp)
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onLongPress = { offset ->
                                siblingSelectionState.createSelection(offset.x, offset.y, TextSelectionType.WORD)
                            }
                        )
                    },
                onSelectStart = { frame ->
                    statusText = "同级铺底选区开始: (${frame.x.toInt()}, ${frame.y.toInt()})"
                }
            ) {
                Text(
                    text = "同级兄弟铺底测试：此背景是 Box 内的同级兄弟节点而非父容器 background，局部快照应仍能完整还原暖橙渐变底色。",
                    fontSize = 15.sp,
                    color = Color(0xFFBF360C)
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // 场景 5：图片铺底背景（Image + 半透明遮罩 + SelectionContainer）
        SectionTitle("场景5：图片铺底背景（Image 纹理 + 半透明蒙层）", Color(0xFF283593))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
        ) {
            Image(
                painter = painterResource(demoPenguinBg),
                contentDescription = null,
                contentScale = ContentScale.Crop,
                modifier = Modifier.matchParentSize()
            )
            Box(
                modifier = Modifier
                    .matchParentSize()
                    .background(Color.White.copy(alpha = 0.72f))
            )
            SelectionContainer(
                state = imageSelectionState,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp)
                    .pointerInput(Unit) {
                        detectTapGestures(
                            onLongPress = { offset ->
                                imageSelectionState.createSelection(offset.x, offset.y, TextSelectionType.WORD)
                            }
                        )
                    },
                onSelectStart = { frame ->
                    statusText = "图片背景选区开始: (${frame.x.toInt()}, ${frame.y.toInt()})"
                }
            ) {
                Text(
                    text = "图片铺底测试：底层为 Image 企鹅纹理叠半透明白纱蒙层，拖动游标时放大镜内应清晰看到放大后的图片纹理与文字。",
                    fontSize = 15.sp,
                    color = Color(0xFF1A237E)
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // 场景 6：液态玻璃 / 毛玻璃背景（iOS 26 LiquidGlass + 彩色底纹）
        SectionTitle("场景6：液态玻璃背景（LiquidGlass 玻璃态容器）", Color(0xFF0277BD))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color(0xFF81D4FA),
                            Color(0xFFB39DDB),
                            Color(0xFFF48FB1),
                        )
                    )
                )
                .padding(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .liquidGlass(style = LiquidGlassStyle.REGULAR)
                    .padding(14.dp)
            ) {
                SelectionContainer(
                    state = glassSelectionState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .pointerInput(Unit) {
                            detectTapGestures(
                                onLongPress = { offset ->
                                    glassSelectionState.createSelection(offset.x, offset.y, TextSelectionType.WORD)
                                }
                            )
                        },
                    onSelectStart = { frame ->
                        statusText = "液态玻璃选区开始: (${frame.x.toInt()}, ${frame.y.toInt()})"
                    }
                ) {
                    Text(
                        text = "液态玻璃测试：外层使用 liquidGlass 玻璃态效果并透出底层彩色渐变，拖动游标观察放大镜内玻璃折射与底色还原。",
                        fontSize = 15.sp,
                        color = Color(0xFF111111)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // 对照组：直接给 SelectionContainer 设置背景色
        SectionTitle("对照组：背景色直接设在 SelectionContainer 上", Color(0xFF2E7D32))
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
                text = "对照组文本：由于背景色直接设置在 SelectionContainer 上，containerView 本身不透明，放大镜截屏带有底色。",
                fontSize = 15.sp,
                color = Color(0xFF333333)
            )
        }
            }
        }
    }
}

@Composable
private fun SectionTitle(title: String, color: Color) {
    Text(
        text = title,
        fontSize = 13.sp,
        fontWeight = FontWeight.SemiBold,
        color = color
    )
    Spacer(modifier = Modifier.height(6.dp))
}

@Composable
private fun DemoActionChip(
    title: String,
    color: Color,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(color)
            .clickable(onClick = onClick)
            .padding(vertical = 9.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = title,
            fontSize = 12.sp,
            color = Color.White,
            fontWeight = FontWeight.Medium
        )
    }
}
