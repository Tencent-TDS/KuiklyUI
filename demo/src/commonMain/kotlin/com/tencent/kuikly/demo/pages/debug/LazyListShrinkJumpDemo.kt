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

package com.tencent.kuikly.demo.pages.debug

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import com.tencent.kuikly.compose.ComposeContainer
import com.tencent.kuikly.compose.foundation.clickable
import com.tencent.kuikly.compose.foundation.layout.Box
import com.tencent.kuikly.compose.foundation.layout.Column
import com.tencent.kuikly.compose.foundation.layout.Row
import com.tencent.kuikly.compose.foundation.layout.defaultMinSize
import com.tencent.kuikly.compose.foundation.layout.fillMaxSize
import com.tencent.kuikly.compose.foundation.layout.fillMaxWidth
import com.tencent.kuikly.compose.foundation.layout.height
import com.tencent.kuikly.compose.foundation.layout.padding
import com.tencent.kuikly.compose.foundation.lazy.LazyColumn
import com.tencent.kuikly.compose.foundation.lazy.items
import com.tencent.kuikly.compose.foundation.lazy.rememberLazyListState
import com.tencent.kuikly.compose.material3.Text
import com.tencent.kuikly.compose.setContent
import com.tencent.kuikly.compose.ui.Alignment
import com.tencent.kuikly.compose.ui.Modifier
import com.tencent.kuikly.compose.ui.graphics.Color
import com.tencent.kuikly.compose.ui.text.font.FontWeight
import com.tencent.kuikly.compose.ui.unit.dp
import com.tencent.kuikly.compose.ui.unit.sp
import com.tencent.kuikly.core.annotations.Page
import com.tencent.kuikly.demo.pages.compose.ComposeNavigationBar
import kotlinx.coroutines.launch

/** 列表初始的行数和点按钮之后剩下的行数 */
private const val FullRows = 30
private const val FewRows = 3

/**
 * 业务反馈的复现页：LazyColumn 的列表项变少、内容变矮之后，手指按住上滑会跳一下。
 *
 * 复现：
 * 1. 列表初始 30 行，向上滑一段
 * 2. 点「3 行(回顶)」或「3 行(不回顶)」
 * 3. 手指按住快速上滑，内容会往上跳一下再弹回
 */
@Page("LazyListShrinkJumpDemo")
internal class LazyListShrinkJumpDemo : ComposeContainer() {
    override fun willInit() {
        super.willInit()
        setContent {
            ComposeNavigationBar("LazyList 缩行跳动复现") {
                Demo()
            }
        }
    }
}

@Composable
private fun Demo() {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var rows by remember { mutableStateOf(FullRows) }
    var info by remember { mutableStateOf("点列表里的任意一行，这里显示 Compose 侧的滚动位置") }

    Column(modifier = Modifier.fillMaxSize()) {
        Row(modifier = Modifier.fillMaxWidth()) {
            ActionButton("$FullRows 行", Modifier.weight(1f)) { rows = FullRows }
            ActionButton("$FewRows 行(回顶)", Modifier.weight(1f)) {
                rows = FewRows
                scope.launch { listState.scrollToItem(0) }
            }
            ActionButton("$FewRows 行(不回顶)", Modifier.weight(1f)) { rows = FewRows }
            ActionButton("0 行", Modifier.weight(1f)) { rows = 0 }
        }
        Text(
            text = info,
            color = Color(0xFF666666),
            fontSize = 12.sp,
            modifier = Modifier.fillMaxWidth().defaultMinSize(minHeight = 32.dp).padding(horizontal = 12.dp, vertical = 6.dp),
        )
        LazyColumn(
            modifier = Modifier.fillMaxWidth().weight(1f),
            state = listState,
        ) {
            items(rows, key = { it }) { index ->
                Box(
                    modifier = Modifier.fillMaxWidth().height(100.dp)
                        .clickable {
                            info = "firstIndex=${listState.firstVisibleItemIndex} " +
                                "offset=${listState.firstVisibleItemScrollOffset}"
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(text = "第 $index 行", color = Color.Black)
                }
            }
        }
    }
}

/**
 * demo 页顶部的一个按钮
 *
 * @param label 按钮上的文字
 * @param modifier 加在按钮上的修饰，在这里传入所在行的占宽
 * @param onClick 点击时的回调
 */
@Composable
private fun ActionButton(label: String, modifier: Modifier, onClick: () -> Unit) {
    Box(modifier = modifier.height(60.dp).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(text = label, color = Color.Black, fontWeight = FontWeight.Bold)
    }
}
