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
import com.tencent.kuikly.compose.ComposeContainer
import com.tencent.kuikly.compose.foundation.Canvas
import com.tencent.kuikly.compose.foundation.background
import com.tencent.kuikly.compose.foundation.layout.Arrangement
import com.tencent.kuikly.compose.foundation.layout.Box
import com.tencent.kuikly.compose.foundation.layout.Column
import com.tencent.kuikly.compose.foundation.layout.Row
import com.tencent.kuikly.compose.foundation.layout.Spacer
import com.tencent.kuikly.compose.foundation.layout.fillMaxSize
import com.tencent.kuikly.compose.foundation.layout.fillMaxWidth
import com.tencent.kuikly.compose.foundation.layout.height
import com.tencent.kuikly.compose.foundation.layout.padding
import com.tencent.kuikly.compose.foundation.lazy.LazyColumn
import com.tencent.kuikly.compose.foundation.shape.RoundedCornerShape
import com.tencent.kuikly.compose.material3.Text
import com.tencent.kuikly.compose.setContent
import com.tencent.kuikly.compose.ui.Alignment
import com.tencent.kuikly.compose.ui.Modifier
import com.tencent.kuikly.compose.ui.draw.clip
import com.tencent.kuikly.compose.ui.geometry.Offset
import com.tencent.kuikly.compose.ui.graphics.Brush
import com.tencent.kuikly.compose.ui.graphics.Color
import com.tencent.kuikly.compose.ui.text.SpanStyle
import com.tencent.kuikly.compose.ui.text.buildAnnotatedString
import com.tencent.kuikly.compose.ui.text.font.FontWeight
import com.tencent.kuikly.compose.ui.text.withStyle
import com.tencent.kuikly.compose.ui.unit.Dp
import com.tencent.kuikly.compose.ui.unit.LayoutDirection
import com.tencent.kuikly.compose.ui.unit.dp
import com.tencent.kuikly.compose.ui.unit.sp
import com.tencent.kuikly.core.annotations.Page

/**
 * Compose DSL 全量渐变色回归测试页：
 * 覆盖 Transparent / TransparentX / 全透明 / 半透明非零边界 / 多色标拆分 /
 * 非 0..1 stop / 全部 8 个方向 / 常见底色 / 文字渐变 / Canvas 线性渐变。
 */
@Page("GradientTransparentReproDemo", supportInLocal = true)
internal class GradientTransparentReproDemo : ComposeContainer() {
    override fun willInit() {
        super.willInit()
        layoutDirection = LayoutDirection.Ltr
        setContent {
            ComposeNavigationBar("渐变全组合测试 (Compose)") {
                GradientTransparentReproContent()
            }
        }
    }
}

private val BgRed = Color(0xFFFF1A00)
private val BgGreen = Color(0xFF00C853)
private val BgBlue = Color(0xFF2979FF)
private val BgYellow = Color(0xFFFFD600)
private val BgMagenta = Color(0xFFD500F9)
private val BgCyan = Color(0xFF00E5FF)
private val BgGray = Color(0xFF888888)

private val TBlack = Color.Transparent                  // 0x00000000
private val TWhite = Color.White.copy(alpha = 0f)       // 0x00FFFFFF
private val TRed = Color.Red.copy(alpha = 0f)           // 0x00FF0000
private val TBlue = Color.Blue.copy(alpha = 0f)         // 0x000000FF

private val W10 = Color.White.copy(alpha = 0.1f)
private val W50 = Color.White.copy(alpha = 0.5f)
private val W80 = Color.White.copy(alpha = 0.8f)

private val K01 = Color(0x01000000)
private val K05 = Color(0x05000000)
private val K20 = Color(0x20000000)
private val K50 = Color(0x80000000)
private val R20 = Color(0x33FF0000)
private val R50 = Color(0x80FF0000)
private val G12 = Color(0x2000FF00)

@Composable
private fun GradientTransparentReproContent() {
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF2F2F2))
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item {
            SectionCard(
                title = "A. 核心修复区：Alpha=0 ↔ 可见色标",
                subtitle = "所有全透明端点都会经 iOS/鸿蒙 Render 层归一化为紧邻可见色 RGB，三端应与 Android 预乘效果一致。",
            ) {
                GradientSample("A1. 红底: Transparent → White（原问题）", BgRed,
                    Brush.horizontalGradient(listOf(TBlack, Color.White)), 64.dp, "你好，今天想练什么？")
                GradientSample("A2. 红底: White(0f) → White（对照）", BgRed,
                    Brush.horizontalGradient(listOf(TWhite, Color.White)), 64.dp, "你好，今天想练什么？")
                GradientSample("A3. 红底: White → Transparent（反向）", BgRed,
                    Brush.horizontalGradient(listOf(Color.White, TBlack)), 36.dp)
                GradientSample("A4. 红底: White → White(0f)（反向对照）", BgRed,
                    Brush.horizontalGradient(listOf(Color.White, TWhite)), 36.dp)
                GradientSample("A5. 红底: Transparent → White(10%)", BgRed,
                    Brush.horizontalGradient(listOf(TBlack, W10)), 30.dp)
                GradientSample("A6. 红底: Transparent → White(50%)", BgRed,
                    Brush.horizontalGradient(listOf(TBlack, W50)), 30.dp)
                GradientSample("A7. 红底: Transparent → White(80%)", BgRed,
                    Brush.horizontalGradient(listOf(TBlack, W80)), 30.dp)
                GradientSample("A8. 红底: White(0f) → Red（应无白雾）", BgRed,
                    Brush.horizontalGradient(listOf(TWhite, Color.Red)), 32.dp)
                GradientSample("A9. 绿底: White(0f) → Green（应无白雾）", BgGreen,
                    Brush.horizontalGradient(listOf(TWhite, Color.Green)), 32.dp)
                GradientSample("A10. 蓝底: White(0f) → Blue（应无白雾）", BgBlue,
                    Brush.horizontalGradient(listOf(TWhite, Color.Blue)), 32.dp)
                GradientSample("A11. 白底: White(0f) → Black（与 T→Black 一致）", Color.White,
                    Brush.horizontalGradient(listOf(TWhite, Color.Black)), 32.dp)
                GradientSample("A12. 白底: Transparent → Black（同 RGB=0）", Color.White,
                    Brush.horizontalGradient(listOf(TBlack, Color.Black)), 32.dp)
                GradientSample("A13. 白底: Red(0f) → Blue（直接淡蓝，不混红）", Color.White,
                    Brush.horizontalGradient(listOf(TRed, Color.Blue)), 32.dp)
                GradientSample("A14. 白底: Blue(0f) → Yellow（直接淡黄，不混蓝）", Color.White,
                    Brush.horizontalGradient(listOf(TBlue, BgYellow)), 32.dp)
                GradientSample("A15. 白底: Red(0f) → Red（同 RGB 不同 Alpha）", Color.White,
                    Brush.horizontalGradient(listOf(TRed, Color.Red)), 30.dp)
                GradientSample("A16. 白底: Red → Red(0f)（同 RGB 反向）", Color.White,
                    Brush.horizontalGradient(listOf(Color.Red, TRed)), 30.dp)
            }
        }

        item {
            SectionCard(
                title = "B. 常见底色矩阵（Transparent → White）",
                subtitle = "覆盖红/绿/蓝/黄/品红/青/灰/黑/白 9 种底色。",
            ) {
                val b = Brush.horizontalGradient(listOf(TBlack, Color.White))
                GradientSample("红底", BgRed, b, 28.dp)
                GradientSample("绿底", BgGreen, b, 28.dp)
                GradientSample("蓝底", BgBlue, b, 28.dp)
                GradientSample("黄底", BgYellow, b, 28.dp)
                GradientSample("品红底", BgMagenta, b, 28.dp)
                GradientSample("青底", BgCyan, b, 28.dp)
                GradientSample("灰底", BgGray, b, 28.dp)
                GradientSample("黑底", Color.Black, b, 28.dp)
                GradientSample("白底（应纯白）", Color.White, b, 28.dp)
            }
        }

        item {
            SectionCard(
                title = "C. 全透明组合（预期：100% 透出底色，无黑无白）",
                subtitle = "所有色标 alpha==0 时，插值 alpha 恒为 0，任意底色均无痕迹。",
            ) {
                GradientSample("C1. 红底: Transparent → White(0f)", BgRed,
                    Brush.horizontalGradient(listOf(TBlack, TWhite)), 32.dp)
                GradientSample("C2. 白底: Transparent → White(0f)", Color.White,
                    Brush.horizontalGradient(listOf(TBlack, TWhite)), 32.dp)
                GradientSample("C3. 红底: Red(0f) → Blue(0f)", BgRed,
                    Brush.horizontalGradient(listOf(TRed, TBlue)), 32.dp)
                GradientSample("C4. 绿底: Transparent → Transparent", BgGreen,
                    Brush.horizontalGradient(listOf(TBlack, TBlack)), 32.dp)
                GradientSample("C5. 蓝底: 3色标全透明 [T, TR, TW]", BgBlue,
                    Brush.horizontalGradient(listOf(TBlack, TRed, TWhite)), 32.dp)
            }
        }

        item {
            SectionCard(
                title = "D. 多色标拆分与 stop 位置边界",
                subtitle = "验证同位置拆分、连续透明、重合 stop 及非 0..1 范围。",
            ) {
                GradientSample("D1. 自动拆分: Red(0) → T(0.5) → Blue(1)", Color.White,
                    Brush.horizontalGradient(0f to Color.Red, 0.5f to TBlack, 1f to Color.Blue), 34.dp)
                GradientSample("D2. 手动对照: Red(0) → TR(0.5) → TB(0.5) → Blue(1)", Color.White,
                    Brush.horizontalGradient(0f to Color.Red, 0.5f to TRed, 0.5f to TBlue, 1f to Color.Blue), 34.dp)
                GradientSample("D3. 两侧同RGB不拆分: Red(0) → T(0.5) → Red(1)", Color.White,
                    Brush.horizontalGradient(0f to Color.Red, 0.5f to TBlack, 1f to Color.Red), 32.dp)
                GradientSample("D4. 连续双透明: Red(0) → T(0.3) → T(0.7) → Blue(1)", Color.White,
                    Brush.horizontalGradient(0f to Color.Red, 0.3f to TBlack, 0.7f to TBlack, 1f to Color.Blue), 32.dp)
                GradientSample("D5. 首端连续双透明: T(0) → T(0.3) → White(1)", BgRed,
                    Brush.horizontalGradient(0f to TBlack, 0.3f to TBlack, 1f to Color.White), 32.dp)
                GradientSample("D6. 尾端连续双透明: White(0) → T(0.7) → T(1)", BgRed,
                    Brush.horizontalGradient(0f to Color.White, 0.7f to TBlack, 1f to TBlack), 32.dp)
                GradientSample("D7. 5色标交替: Red→T→Green→T→Blue", Color.White,
                    Brush.horizontalGradient(listOf(Color.Red, TBlack, Color.Green, TBlack, Color.Blue)), 34.dp)
                GradientSample("D8. 重合起点: Red(0) → T(0) → Blue(1)", Color.White,
                    Brush.horizontalGradient(0f to Color.Red, 0f to TBlack, 1f to Color.Blue), 32.dp)
                GradientSample("D9. 重合终点: Red(0) → T(1) → Blue(1)", Color.White,
                    Brush.horizontalGradient(0f to Color.Red, 1f to TBlack, 1f to Color.Blue), 32.dp)
                GradientSample("D10. 非0..1区间: T(0.2) → White(0.8)（观察鸿蒙末stop=1.0）", BgRed,
                    Brush.horizontalGradient(0.2f to TBlack, 0.8f to Color.White), 32.dp)
                GradientSample("D11. 非0..1纯色标: Red(0.2) → Blue(0.8)", Color.White,
                    Brush.horizontalGradient(0.2f to Color.Red, 0.8f to Color.Blue), 32.dp)
                GradientSample("D12. 同色退化: Red → Red", Color.White,
                    Brush.horizontalGradient(listOf(Color.Red, Color.Red)), 28.dp)
            }
        }

        item {
            SectionCard(
                title = "E. 已知边界：0 < alpha < 1 非零半透明组合",
                subtitle = "不触发 alpha==0 归一化，用于三端观察预乘 vs 非预乘的残余边界差异。",
            ) {
                GradientSample("E1. 红底: 0x01000000(α≈0.4%黑) → White", BgRed,
                    Brush.horizontalGradient(listOf(K01, Color.White)), 32.dp)
                GradientSample("E2. 红底: 0x05000000(α≈2%黑) → White", BgRed,
                    Brush.horizontalGradient(listOf(K05, Color.White)), 32.dp)
                GradientSample("E3. 红底: 0x20000000(α≈12.5%黑) → White", BgRed,
                    Brush.horizontalGradient(listOf(K20, Color.White)), 32.dp)
                GradientSample("E4. 红底: 0x80000000(α=50%黑) → White", BgRed,
                    Brush.horizontalGradient(listOf(K50, Color.White)), 32.dp)
                GradientSample("E5. 白底: 0x33FF0000(20%红) → Blue", Color.White,
                    Brush.horizontalGradient(listOf(R20, Color.Blue)), 32.dp)
                GradientSample("E6. 白底: 0x80FF0000(50%红) → 0x2000FF00(12.5%绿)", Color.White,
                    Brush.horizontalGradient(listOf(R50, G12)), 32.dp)
                GradientSample("E7. 红底: 0x80FFFFFF(50%白) → Red", BgRed,
                    Brush.horizontalGradient(listOf(W50, Color.Red)), 32.dp)
                GradientSample("E8. 不透明基准: Black → White", Color.White,
                    Brush.horizontalGradient(listOf(Color.Black, Color.White)), 28.dp)
                GradientSample("E9. 不透明彩虹: Red → Green → Blue", Color.White,
                    Brush.horizontalGradient(listOf(Color.Red, Color.Green, Color.Blue)), 28.dp)
            }
        }

        item {
            SectionCard(
                title = "F. 全部 8 个方向（红底 Transparent → White）",
                subtitle = "覆盖 horizontal / vertical 及 6 个对角线/反向 linearGradient。",
            ) {
                DirectionRow(
                    "0: TO_TOP", Brush.linearGradient(listOf(TBlack, Color.White), start = Offset(0f, Float.POSITIVE_INFINITY), end = Offset(0f, 0f)),
                    "1: TO_BOTTOM", Brush.verticalGradient(listOf(TBlack, Color.White)),
                )
                DirectionRow(
                    "2: TO_LEFT", Brush.linearGradient(listOf(TBlack, Color.White), start = Offset(Float.POSITIVE_INFINITY, 0f), end = Offset(0f, 0f)),
                    "3: TO_RIGHT", Brush.horizontalGradient(listOf(TBlack, Color.White)),
                )
                DirectionRow(
                    "4: TO_TOP_LEFT", Brush.linearGradient(listOf(TBlack, Color.White), start = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY), end = Offset(0f, 0f)),
                    "5: TO_TOP_RIGHT", Brush.linearGradient(listOf(TBlack, Color.White), start = Offset(0f, Float.POSITIVE_INFINITY), end = Offset(Float.POSITIVE_INFINITY, 0f)),
                )
                DirectionRow(
                    "6: TO_BOTTOM_LEFT", Brush.linearGradient(listOf(TBlack, Color.White), start = Offset(Float.POSITIVE_INFINITY, 0f), end = Offset(0f, Float.POSITIVE_INFINITY)),
                    "7: TO_BOTTOM_RIGHT", Brush.linearGradient(listOf(TBlack, Color.White), start = Offset(0f, 0f), end = Offset(Float.POSITIVE_INFINITY, Float.POSITIVE_INFINITY)),
                )
            }
        }

        item {
            SectionCard(
                title = "G. Compose 文字渐变 & Canvas 线性渐变",
                subtitle = "验证 SpanStyle(brush) 与 Canvas.drawRect(brush) 均走 Render 层归一化。",
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(4.dp))
                        .background(BgRed)
                        .padding(8.dp),
                ) {
                    Text(
                        text = buildAnnotatedString {
                            withStyle(
                                SpanStyle(
                                    brush = Brush.horizontalGradient(listOf(TBlack, Color.White)),
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                            ) {
                                append("文字: Transparent → White")
                            }
                        },
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(4.dp))
                        .background(Color.White)
                        .padding(8.dp),
                ) {
                    Text(
                        text = buildAnnotatedString {
                            withStyle(
                                SpanStyle(
                                    brush = Brush.horizontalGradient(listOf(Color.Red, TBlack, Color.Blue)),
                                    fontSize = 18.sp,
                                    fontWeight = FontWeight.SemiBold,
                                ),
                            ) {
                                append("文字: Red → T(0.5) → Blue")
                            }
                        },
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                CanvasSample("Canvas1. 红底: Transparent → White", BgRed,
                    Brush.horizontalGradient(listOf(TBlack, Color.White)))
                CanvasSample("Canvas2. 红底: White(0f) → White", BgRed,
                    Brush.horizontalGradient(listOf(TWhite, Color.White)))
                CanvasSample("Canvas3. 白底: Red → T(0.5) → Blue", Color.White,
                    Brush.horizontalGradient(listOf(Color.Red, TBlack, Color.Blue)))
                CanvasSample("Canvas4. 红底: Transparent → White(0f)（全透）", BgRed,
                    Brush.horizontalGradient(listOf(TBlack, TWhite)))
                CanvasSample("Canvas5. 红底: 0x20000000 → White（非零半透边界）", BgRed,
                    Brush.horizontalGradient(listOf(K20, Color.White)))
            }
        }

        item {
            SectionCard(
                title = "H. 多过渡区间（含全透明）",
                subtitle = "覆盖同RGB不拆分 + 异RGB拆分 + 连续透明 + 多段交替；H1~H4 理论三端一致，H5 末段为已知边界对照。",
            ) {
                GradientSample("H1. 6色标混合: Red(0)→T(.2)→Red(.4)→T(.6)→Blue(.8)→T(1)", Color.White,
                    Brush.horizontalGradient(
                        0f to Color.Red,
                        0.2f to TBlack,
                        0.4f to Color.Red,
                        0.6f to TBlack,
                        0.8f to Color.Blue,
                        1f to TBlack,
                    ), 36.dp)
                GradientSample("H2. 5色标可见+透明: Red(0)→Green(.25)→T(.5)→Blue(.75)→Yellow(1)", Color.White,
                    Brush.horizontalGradient(
                        0f to Color.Red,
                        0.25f to Color.Green,
                        0.5f to TBlack,
                        0.75f to Color.Blue,
                        1f to Color.Yellow,
                    ), 36.dp)
                GradientSample("H3. 脉冲波纹: T(0)→White(.25)→T(.5)→White(.75)→T(1)（红底）", BgRed,
                    Brush.horizontalGradient(
                        0f to TBlack,
                        0.25f to Color.White,
                        0.5f to TBlack,
                        0.75f to Color.White,
                        1f to TBlack,
                    ), 36.dp)
                GradientSample("H4. 连续+间隔混合: Red(0)→T(.2)→T(.4)→Green(.6)→T(.8)→Blue(1)", Color.White,
                    Brush.horizontalGradient(
                        0f to Color.Red,
                        0.2f to TBlack,
                        0.4f to TBlack,
                        0.6f to Color.Green,
                        0.8f to TBlack,
                        1f to Color.Blue,
                    ), 36.dp)
                GradientSample("H5. 同RGB异Alpha夹透明（末段30%Red→White为已知边界）", Color.White,
                    Brush.horizontalGradient(
                        0f to Color.Red,
                        0.3f to TBlack,
                        0.6f to Color(0x4DFF0000),
                        1f to Color.White,
                    ), 36.dp)
            }
        }

        item {
            SectionCard(
                title = "I. 无全透明色标对照（全部 alpha > 0）",
                subtitle = "均不触发 alpha==0 归一化：I1/I2 理论三端一致，I3~I5 用于观察非零异 α 固有差异。",
            ) {
                GradientSample("I1. 全不透明4段: Red(0)→Green(.33)→Blue(.66)→White(1)", Color.White,
                    Brush.horizontalGradient(
                        0f to Color.Red,
                        0.33f to Color.Green,
                        0.66f to Color.Blue,
                        1f to Color.White,
                    ), 34.dp)
                GradientSample("I2. 等Alpha(50%)多段: 50%Red→50%Green→50%Blue（理论一致）", Color.White,
                    Brush.horizontalGradient(
                        0f to Color(0x80FF0000),
                        0.5f to Color(0x8000FF00),
                        1f to Color(0x800000FF),
                    ), 34.dp)
                GradientSample("I3. 异Alpha多段: 20%Red(0)→Green(.33)→20%Blue(.66)→White(1)", Color.White,
                    Brush.horizontalGradient(
                        0f to R20,
                        0.33f to Color.Green,
                        0.66f to Color(0x330000FF),
                        1f to Color.White,
                    ), 36.dp)
                GradientSample("I4. 极低非零Alpha: 0x02000000(0)→White(.5)→0x02000000(1)（红底）", BgRed,
                    Brush.horizontalGradient(
                        0f to Color(0x02000000),
                        0.5f to Color.White,
                        1f to Color(0x02000000),
                    ), 34.dp)
                GradientSample("I5. 半透白↔黑: 40%White(0)→Black(.5)→40%White(1)（红底）", BgRed,
                    Brush.horizontalGradient(
                        0f to Color(0x66FFFFFF),
                        0.5f to Color.Black,
                        1f to Color(0x66FFFFFF),
                    ), 34.dp)
            }
        }

        item {
            val bgOrange = Color(0xFFFF6D00)
            SectionCard(
                title = "J. 强对比底色对照（底色与渐变色严格区分）",
                subtitle = "外层底色与内层渐变色选用互补/异色相；J1~J9、J11 理论三端一致，J10 为已知边界对照。",
            ) {
                GradientSample("J1. 亮黄底: T(0) → Blue(1)（互补色）", BgYellow,
                    Brush.horizontalGradient(listOf(TBlack, Color.Blue)), 36.dp)
                GradientSample("J2. 亮黄底: TW(0) → Blue(1)（J1 对照）", BgYellow,
                    Brush.horizontalGradient(listOf(TWhite, Color.Blue)), 36.dp)
                GradientSample("J3. 青底: T(0) → Red(1)（互补色）", BgCyan,
                    Brush.horizontalGradient(listOf(TBlack, Color.Red)), 36.dp)
                GradientSample("J4. 青底: TR(0) → Red(1)（J3 对照）", BgCyan,
                    Brush.horizontalGradient(listOf(TRed, Color.Red)), 36.dp)
                GradientSample("J5. 品红底: T(0) → Green(1)（互补色）", BgMagenta,
                    Brush.horizontalGradient(listOf(TBlack, Color.Green)), 36.dp)
                GradientSample("J6. 亮绿底: Red(0) → T(.5) → Blue(1)（中点应纯透绿底）", BgGreen,
                    Brush.horizontalGradient(0f to Color.Red, 0.5f to TBlack, 1f to Color.Blue), 38.dp)
                GradientSample("J7. 青底: Red(0) → T(.5) → Red(1)（中点应纯透青底）", BgCyan,
                    Brush.horizontalGradient(0f to Color.Red, 0.5f to TBlack, 1f to Color.Red), 36.dp)
                GradientSample("J8. 橙底: T(0)→Blue(.33)→T(.66)→White(1)（多段异色底）", bgOrange,
                    Brush.horizontalGradient(
                        0f to TBlack,
                        0.33f to Color.Blue,
                        0.66f to TBlack,
                        1f to Color.White,
                    ), 38.dp)
                GradientSample("J9. 品红底: T(0) → TW(1)（全透明，应纯品红）", BgMagenta,
                    Brush.horizontalGradient(listOf(TBlack, TWhite)), 32.dp)
                GradientSample("J10. 亮黄底: 20%黑(0x33000000) → Blue(1)（已知边界对照）", BgYellow,
                    Brush.horizontalGradient(listOf(Color(0x33000000), Color.Blue)), 36.dp)
                GradientSample("J11. 亮绿底: 50%Red(0) → 50%Blue(1)（等α，理论一致）", BgGreen,
                    Brush.horizontalGradient(listOf(Color(0x80FF0000), Color(0x800000FF))), 36.dp)
            }
        }

        item {
            Spacer(modifier = Modifier.height(24.dp))
        }
    }
}

@Composable
private fun SectionCard(
    title: String,
    subtitle: String,
    content: @Composable () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(Color.White)
            .padding(10.dp),
    ) {
        Text(
            text = title,
            fontSize = 14.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF222222),
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = subtitle,
            fontSize = 11.sp,
            color = Color(0xFF666666),
        )
        Spacer(modifier = Modifier.height(8.dp))
        content()
    }
}

@Composable
private fun GradientSample(
    label: String,
    baseColor: Color,
    brush: Brush,
    barHeight: Dp,
    overlayText: String? = null,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
        Text(
            text = label,
            fontSize = 11.sp,
            color = Color(0xFF333333),
        )
        Spacer(modifier = Modifier.height(2.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(barHeight)
                .background(baseColor),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(brush),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (overlayText != null) {
                    Text(
                        text = overlayText,
                        fontSize = 20.sp,
                        fontWeight = FontWeight.Medium,
                        color = Color(0xFF222222),
                        modifier = Modifier.padding(horizontal = 12.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun DirectionRow(
    label1: String,
    brush1: Brush,
    label2: String,
    brush2: Brush,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(bottom = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        DirectionTile(Modifier.weight(1f), label1, brush1)
        DirectionTile(Modifier.weight(1f), label2, brush2)
    }
}

@Composable
private fun DirectionTile(
    modifier: Modifier,
    label: String,
    brush: Brush,
) {
    Column(modifier = modifier) {
        Text(text = label, fontSize = 11.sp, color = Color(0xFF333333))
        Spacer(modifier = Modifier.height(2.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(62.dp)
                .background(BgRed),
        ) {
            Box(modifier = Modifier.fillMaxSize().background(brush))
        }
    }
}

@Composable
private fun CanvasSample(
    label: String,
    baseColor: Color,
    brush: Brush,
) {
    Column(modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
        Text(text = label, fontSize = 11.sp, color = Color(0xFF333333))
        Spacer(modifier = Modifier.height(2.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .background(baseColor),
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                drawRect(brush = brush)
            }
        }
    }
}
