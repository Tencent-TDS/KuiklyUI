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

package com.tencent.kuikly.demo.pages.debug

import com.tencent.kuikly.core.annotations.Page
import com.tencent.kuikly.core.base.Color
import com.tencent.kuikly.core.base.ColorStop
import com.tencent.kuikly.core.base.Direction
import com.tencent.kuikly.core.base.ViewBuilder
import com.tencent.kuikly.core.base.ViewContainer
import com.tencent.kuikly.core.views.Canvas
import com.tencent.kuikly.core.views.List
import com.tencent.kuikly.core.views.Text
import com.tencent.kuikly.core.views.View
import com.tencent.kuikly.demo.pages.base.BasePager
import com.tencent.kuikly.demo.pages.demo.base.NavBar

/**
 * 自研 DSL 全量渐变色回归测试页：
 * 覆盖 Transparent / TransparentX / 全透明 / 半透明非零边界 / 多色标拆分 /
 * 非 0..1 stop / 全部 8 个 Direction / 常见底色 / 文字渐变 / Canvas 线性渐变。
 */
@Page("BugReproTransparentGradientPage", supportInLocal = true)
internal class BugReproTransparentGradientPage : BasePager() {

    private val bgRed = Color(0xFFFF1A00L)
    private val bgGreen = Color(0xFF00C853L)
    private val bgBlue = Color(0xFF2979FFL)
    private val bgYellow = Color(0xFFFFD600L)
    private val bgMagenta = Color(0xFFD500F9L)
    private val bgCyan = Color(0xFF00E5FFL)
    private val bgGray = Color(0xFF888888L)

    private val tBlack = Color.TRANSPARENT              // 0x00000000
    private val tWhite = Color.TRANSPARENT_WHITE        // 0x00FFFFFF
    private val tRed = Color(0x00FF0000L)
    private val tGreen = Color(0x0000FF00L)
    private val tBlue = Color(0x000000FFL)

    private val w10 = Color(255, 255, 255, 0.1f)
    private val w50 = Color(255, 255, 255, 0.5f)
    private val w80 = Color(255, 255, 255, 0.8f)

    private val k01 = Color(0x01000000L)
    private val k05 = Color(0x05000000L)
    private val k20 = Color(0x20000000L)
    private val k50 = Color(0x80000000L)
    private val r20 = Color(0x33FF0000L)
    private val r50 = Color(0x80FF0000L)
    private val g12 = Color(0x2000FF00L)

    override fun body(): ViewBuilder {
        val ctx = this
        return {
            attr {
                flexDirectionColumn()
                backgroundColor(Color(0xFFF2F2F2L))
            }
            NavBar {
                attr {
                    title = "渐变全组合测试 (自研DSL)"
                }
            }
            List {
                attr { flex(1f) }

                // A. 核心：Alpha=0 与可见色标
                ctx.sectionCard(
                    this,
                    title = "A. 核心修复区：Alpha=0 ↔ 可见色标",
                    subtitle = "所有全透明端点都会归一化为相邻可见色 RGB，三端应与 Android 预乘效果完全一致。",
                ) {
                    ctx.gradientSample(this, "A1. 红底: TRANSPARENT → WHITE（原问题）", ctx.bgRed, Direction.TO_RIGHT,
                        arrayOf(ColorStop(ctx.tBlack, 0f), ColorStop(Color.WHITE, 1f)), 64f, "你好，今天想练什么？")
                    ctx.gradientSample(this, "A2. 红底: TRANSPARENT_WHITE → WHITE（对照）", ctx.bgRed, Direction.TO_RIGHT,
                        arrayOf(ColorStop(ctx.tWhite, 0f), ColorStop(Color.WHITE, 1f)), 64f, "你好，今天想练什么？")
                    ctx.gradientSample(this, "A3. 红底: WHITE → TRANSPARENT（反向）", ctx.bgRed, Direction.TO_RIGHT,
                        arrayOf(ColorStop(Color.WHITE, 0f), ColorStop(ctx.tBlack, 1f)), 36f)
                    ctx.gradientSample(this, "A4. 红底: WHITE → TRANSPARENT_WHITE（反向对照）", ctx.bgRed, Direction.TO_RIGHT,
                        arrayOf(ColorStop(Color.WHITE, 0f), ColorStop(ctx.tWhite, 1f)), 36f)
                    ctx.gradientSample(this, "A5. 红底: TRANSPARENT → White(10%)", ctx.bgRed, Direction.TO_RIGHT,
                        arrayOf(ColorStop(ctx.tBlack, 0f), ColorStop(ctx.w10, 1f)), 30f)
                    ctx.gradientSample(this, "A6. 红底: TRANSPARENT → White(50%)", ctx.bgRed, Direction.TO_RIGHT,
                        arrayOf(ColorStop(ctx.tBlack, 0f), ColorStop(ctx.w50, 1f)), 30f)
                    ctx.gradientSample(this, "A7. 红底: TRANSPARENT → White(80%)", ctx.bgRed, Direction.TO_RIGHT,
                        arrayOf(ColorStop(ctx.tBlack, 0f), ColorStop(ctx.w80, 1f)), 30f)
                    ctx.gradientSample(this, "A8. 红底: TRANSPARENT_WHITE → RED（应无白雾）", ctx.bgRed, Direction.TO_RIGHT,
                        arrayOf(ColorStop(ctx.tWhite, 0f), ColorStop(Color.RED, 1f)), 32f)
                    ctx.gradientSample(this, "A9. 绿底: TRANSPARENT_WHITE → GREEN（应无白雾）", ctx.bgGreen, Direction.TO_RIGHT,
                        arrayOf(ColorStop(ctx.tWhite, 0f), ColorStop(Color.GREEN, 1f)), 32f)
                    ctx.gradientSample(this, "A10. 蓝底: TRANSPARENT_WHITE → BLUE（应无白雾）", ctx.bgBlue, Direction.TO_RIGHT,
                        arrayOf(ColorStop(ctx.tWhite, 0f), ColorStop(Color.BLUE, 1f)), 32f)
                    ctx.gradientSample(this, "A11. 白底: TRANSPARENT_WHITE → BLACK（应无白雾，与 T→BLACK 一致）", Color.WHITE, Direction.TO_RIGHT,
                        arrayOf(ColorStop(ctx.tWhite, 0f), ColorStop(Color.BLACK, 1f)), 32f)
                    ctx.gradientSample(this, "A12. 白底: TRANSPARENT → BLACK（同 RGB=0x000000）", Color.WHITE, Direction.TO_RIGHT,
                        arrayOf(ColorStop(ctx.tBlack, 0f), ColorStop(Color.BLACK, 1f)), 32f)
                    ctx.gradientSample(this, "A13. 白底: TRANSPARENT_RED → BLUE（应直接淡蓝，不混红）", Color.WHITE, Direction.TO_RIGHT,
                        arrayOf(ColorStop(ctx.tRed, 0f), ColorStop(Color.BLUE, 1f)), 32f)
                    ctx.gradientSample(this, "A14. 白底: TRANSPARENT_BLUE → YELLOW（应直接淡黄，不混蓝）", Color.WHITE, Direction.TO_RIGHT,
                        arrayOf(ColorStop(ctx.tBlue, 0f), ColorStop(ctx.bgYellow, 1f)), 32f)
                    ctx.gradientSample(this, "A15. 白底: TRANSPARENT_RED → RED（同 RGB 不同 Alpha）", Color.WHITE, Direction.TO_RIGHT,
                        arrayOf(ColorStop(ctx.tRed, 0f), ColorStop(Color.RED, 1f)), 30f)
                    ctx.gradientSample(this, "A16. 白底: RED → TRANSPARENT_RED（同 RGB 反向）", Color.WHITE, Direction.TO_RIGHT,
                        arrayOf(ColorStop(Color.RED, 0f), ColorStop(ctx.tRed, 1f)), 30f)
                }

                // B. 常见底色矩阵
                ctx.sectionCard(
                    this,
                    title = "B. 常见底色矩阵（TRANSPARENT → WHITE）",
                    subtitle = "覆盖红/绿/蓝/黄/品红/青/灰/黑/白 9 种底色，确保均无暗带。",
                ) {
                    ctx.gradientSample(this, "红底", ctx.bgRed, Direction.TO_RIGHT,
                        arrayOf(ColorStop(ctx.tBlack, 0f), ColorStop(Color.WHITE, 1f)), 28f)
                    ctx.gradientSample(this, "绿底", ctx.bgGreen, Direction.TO_RIGHT,
                        arrayOf(ColorStop(ctx.tBlack, 0f), ColorStop(Color.WHITE, 1f)), 28f)
                    ctx.gradientSample(this, "蓝底", ctx.bgBlue, Direction.TO_RIGHT,
                        arrayOf(ColorStop(ctx.tBlack, 0f), ColorStop(Color.WHITE, 1f)), 28f)
                    ctx.gradientSample(this, "黄底", ctx.bgYellow, Direction.TO_RIGHT,
                        arrayOf(ColorStop(ctx.tBlack, 0f), ColorStop(Color.WHITE, 1f)), 28f)
                    ctx.gradientSample(this, "品红底", ctx.bgMagenta, Direction.TO_RIGHT,
                        arrayOf(ColorStop(ctx.tBlack, 0f), ColorStop(Color.WHITE, 1f)), 28f)
                    ctx.gradientSample(this, "青底", ctx.bgCyan, Direction.TO_RIGHT,
                        arrayOf(ColorStop(ctx.tBlack, 0f), ColorStop(Color.WHITE, 1f)), 28f)
                    ctx.gradientSample(this, "灰底", ctx.bgGray, Direction.TO_RIGHT,
                        arrayOf(ColorStop(ctx.tBlack, 0f), ColorStop(Color.WHITE, 1f)), 28f)
                    ctx.gradientSample(this, "黑底", Color.BLACK, Direction.TO_RIGHT,
                        arrayOf(ColorStop(ctx.tBlack, 0f), ColorStop(Color.WHITE, 1f)), 28f)
                    ctx.gradientSample(this, "白底（应纯白）", Color.WHITE, Direction.TO_RIGHT,
                        arrayOf(ColorStop(ctx.tBlack, 0f), ColorStop(Color.WHITE, 1f)), 28f)
                }

                // C. 全透明组合
                ctx.sectionCard(
                    this,
                    title = "C. 全透明组合（预期：100% 透出底色，无黑无白）",
                    subtitle = "所有色标 alpha==0 时，不做改写且插值 alpha 恒为 0。",
                ) {
                    ctx.gradientSample(this, "C1. 红底: TRANSPARENT(0x00000000) → TRANSPARENT_WHITE(0x00FFFFFF)", ctx.bgRed, Direction.TO_RIGHT,
                        arrayOf(ColorStop(ctx.tBlack, 0f), ColorStop(ctx.tWhite, 1f)), 32f)
                    ctx.gradientSample(this, "C2. 白底: TRANSPARENT(0x00000000) → TRANSPARENT_WHITE(0x00FFFFFF)", Color.WHITE, Direction.TO_RIGHT,
                        arrayOf(ColorStop(ctx.tBlack, 0f), ColorStop(ctx.tWhite, 1f)), 32f)
                    ctx.gradientSample(this, "C3. 红底: TRANSPARENT_RED → TRANSPARENT_BLUE", ctx.bgRed, Direction.TO_RIGHT,
                        arrayOf(ColorStop(ctx.tRed, 0f), ColorStop(ctx.tBlue, 1f)), 32f)
                    ctx.gradientSample(this, "C4. 绿底: TRANSPARENT → TRANSPARENT", ctx.bgGreen, Direction.TO_RIGHT,
                        arrayOf(ColorStop(ctx.tBlack, 0f), ColorStop(ctx.tBlack, 1f)), 32f)
                    ctx.gradientSample(this, "C5. 蓝底: 3色标全透明 [T(0), TR(0.5), TW(1)]", ctx.bgBlue, Direction.TO_RIGHT,
                        arrayOf(ColorStop(ctx.tBlack, 0f), ColorStop(ctx.tRed, 0.5f), ColorStop(ctx.tWhite, 1f)), 32f)
                }

                // D. 多色标与边界位置
                ctx.sectionCard(
                    this,
                    title = "D. 多色标拆分与 stop 位置边界",
                    subtitle = "验证同位置拆分、连续透明、重合 stop 及非 0..1 范围。",
                ) {
                    ctx.gradientSample(this, "D1. 自动拆分: RED(0) → T(0.5) → BLUE(1)（白底）", Color.WHITE, Direction.TO_RIGHT,
                        arrayOf(ColorStop(Color.RED, 0f), ColorStop(ctx.tBlack, 0.5f), ColorStop(Color.BLUE, 1f)), 34f)
                    ctx.gradientSample(this, "D2. 手动对照: RED(0) → TR(0.5) → TB(0.5) → BLUE(1)", Color.WHITE, Direction.TO_RIGHT,
                        arrayOf(ColorStop(Color.RED, 0f), ColorStop(ctx.tRed, 0.5f), ColorStop(ctx.tBlue, 0.5f), ColorStop(Color.BLUE, 1f)), 34f)
                    ctx.gradientSample(this, "D3. 两侧同RGB不拆分: RED(0) → T(0.5) → RED(1)", Color.WHITE, Direction.TO_RIGHT,
                        arrayOf(ColorStop(Color.RED, 0f), ColorStop(ctx.tBlack, 0.5f), ColorStop(Color.RED, 1f)), 32f)
                    ctx.gradientSample(this, "D4. 连续双透明: RED(0) → T(0.3) → T(0.7) → BLUE(1)", Color.WHITE, Direction.TO_RIGHT,
                        arrayOf(ColorStop(Color.RED, 0f), ColorStop(ctx.tBlack, 0.3f), ColorStop(ctx.tBlack, 0.7f), ColorStop(Color.BLUE, 1f)), 32f)
                    ctx.gradientSample(this, "D5. 首端连续双透明: T(0) → T(0.3) → WHITE(1)（红底）", ctx.bgRed, Direction.TO_RIGHT,
                        arrayOf(ColorStop(ctx.tBlack, 0f), ColorStop(ctx.tBlack, 0.3f), ColorStop(Color.WHITE, 1f)), 32f)
                    ctx.gradientSample(this, "D6. 尾端连续双透明: WHITE(0) → T(0.7) → T(1)（红底）", ctx.bgRed, Direction.TO_RIGHT,
                        arrayOf(ColorStop(Color.WHITE, 0f), ColorStop(ctx.tBlack, 0.7f), ColorStop(ctx.tBlack, 1f)), 32f)
                    ctx.gradientSample(this, "D7. 5色标交替: RED(0)→T(.25)→GREEN(.5)→T(.75)→BLUE(1)", Color.WHITE, Direction.TO_RIGHT,
                        arrayOf(
                            ColorStop(Color.RED, 0f),
                            ColorStop(ctx.tBlack, 0.25f),
                            ColorStop(Color.GREEN, 0.5f),
                            ColorStop(ctx.tBlack, 0.75f),
                            ColorStop(Color.BLUE, 1f),
                        ), 34f)
                    ctx.gradientSample(this, "D8. 重合起点: RED(0) → T(0) → BLUE(1)（应纯蓝渐显）", Color.WHITE, Direction.TO_RIGHT,
                        arrayOf(ColorStop(Color.RED, 0f), ColorStop(ctx.tBlack, 0f), ColorStop(Color.BLUE, 1f)), 32f)
                    ctx.gradientSample(this, "D9. 重合终点: RED(0) → T(1) → BLUE(1)（应纯红渐隐）", Color.WHITE, Direction.TO_RIGHT,
                        arrayOf(ColorStop(Color.RED, 0f), ColorStop(ctx.tBlack, 1f), ColorStop(Color.BLUE, 1f)), 32f)
                    ctx.gradientSample(this, "D10. 非0..1区间: T(0.2) → WHITE(0.8)（观察鸿蒙末stop=1.0差异）", ctx.bgRed, Direction.TO_RIGHT,
                        arrayOf(ColorStop(ctx.tBlack, 0.2f), ColorStop(Color.WHITE, 0.8f)), 32f)
                    ctx.gradientSample(this, "D11. 非0..1纯色标: RED(0.2) → BLUE(0.8)（对比鸿蒙）", Color.WHITE, Direction.TO_RIGHT,
                        arrayOf(ColorStop(Color.RED, 0.2f), ColorStop(Color.BLUE, 0.8f)), 32f)
                    ctx.gradientSample(this, "D12. 同色退化: RED(0) → RED(1)", Color.WHITE, Direction.TO_RIGHT,
                        arrayOf(ColorStop(Color.RED, 0f), ColorStop(Color.RED, 1f)), 28f)
                }

                // E. 半透明非零边界（已知超出 alpha==0 归一化范围）
                ctx.sectionCard(
                    this,
                    title = "E. 已知边界：0 < alpha < 1 非零半透明组合",
                    subtitle = "这些组合不会触发 alpha==0 归一化，用于在三端观察预乘 vs 非预乘的残余边界差异。",
                ) {
                    ctx.gradientSample(this, "E1. 红底: 0x01000000(α≈0.4%黑) → WHITE", ctx.bgRed, Direction.TO_RIGHT,
                        arrayOf(ColorStop(ctx.k01, 0f), ColorStop(Color.WHITE, 1f)), 32f)
                    ctx.gradientSample(this, "E2. 红底: 0x05000000(α≈2%黑) → WHITE", ctx.bgRed, Direction.TO_RIGHT,
                        arrayOf(ColorStop(ctx.k05, 0f), ColorStop(Color.WHITE, 1f)), 32f)
                    ctx.gradientSample(this, "E3. 红底: 0x20000000(α≈12.5%黑) → WHITE", ctx.bgRed, Direction.TO_RIGHT,
                        arrayOf(ColorStop(ctx.k20, 0f), ColorStop(Color.WHITE, 1f)), 32f)
                    ctx.gradientSample(this, "E4. 红底: 0x80000000(α=50%黑) → WHITE", ctx.bgRed, Direction.TO_RIGHT,
                        arrayOf(ColorStop(ctx.k50, 0f), ColorStop(Color.WHITE, 1f)), 32f)
                    ctx.gradientSample(this, "E5. 白底: 0x33FF0000(20%红) → 0xFF0000FF(蓝)", Color.WHITE, Direction.TO_RIGHT,
                        arrayOf(ColorStop(ctx.r20, 0f), ColorStop(Color.BLUE, 1f)), 32f)
                    ctx.gradientSample(this, "E6. 白底: 0x80FF0000(50%红) → 0x2000FF00(12.5%绿)", Color.WHITE, Direction.TO_RIGHT,
                        arrayOf(ColorStop(ctx.r50, 0f), ColorStop(ctx.g12, 1f)), 32f)
                    ctx.gradientSample(this, "E7. 红底: 0x80FFFFFF(50%白) → 0xFFFF0000(红)", ctx.bgRed, Direction.TO_RIGHT,
                        arrayOf(ColorStop(ctx.w50, 0f), ColorStop(Color.RED, 1f)), 32f)
                    ctx.gradientSample(this, "E8. 不透明基准: BLACK → WHITE", Color.WHITE, Direction.TO_RIGHT,
                        arrayOf(ColorStop(Color.BLACK, 0f), ColorStop(Color.WHITE, 1f)), 28f)
                    ctx.gradientSample(this, "E9. 不透明彩虹: RED → GREEN → BLUE", Color.WHITE, Direction.TO_RIGHT,
                        arrayOf(ColorStop(Color.RED, 0f), ColorStop(Color.GREEN, 0.5f), ColorStop(Color.BLUE, 1f)), 28f)
                }

                // F. 全部 8 个 Direction 枚举
                ctx.sectionCard(
                    this,
                    title = "F. 全部 8 个 Direction 枚举（红底 TRANSPARENT → WHITE）",
                    subtitle = "覆盖 Direction.values() 全集（0..7）。",
                ) {
                    val dirs = Direction.values()
                    var idx = 0
                    while (idx < dirs.size) {
                        val d1 = dirs[idx]
                        val d2 = if (idx + 1 < dirs.size) dirs[idx + 1] else null
                        View {
                            attr {
                                flexDirectionRow()
                                marginBottom(8f)
                            }
                            ctx.directionTile(this, d1)
                            View { attr { width(10f) } }
                            if (d2 != null) {
                                ctx.directionTile(this, d2)
                            } else {
                                View { attr { flex(1f) } }
                            }
                        }
                        idx += 2
                    }
                }

                // G. 文字渐变 & Canvas 线性渐变全组合
                ctx.sectionCard(
                    this,
                    title = "G. 文字渐变 & Canvas 线性渐变",
                    subtitle = "验证 TextAttr 与 CanvasLinearGradient 均走同一归一化逻辑。",
                ) {
                    View {
                        attr {
                            backgroundColor(ctx.bgRed)
                            padding(all = 8f)
                            borderRadius(4f)
                            marginBottom(6f)
                        }
                        Text {
                            attr {
                                text("文字: TRANSPARENT → WHITE")
                                fontSize(18f)
                                fontWeight600()
                                backgroundLinearGradient(
                                    Direction.TO_RIGHT,
                                    ColorStop(ctx.tBlack, 0f),
                                    ColorStop(Color.WHITE, 1f),
                                )
                            }
                        }
                    }
                    View {
                        attr {
                            backgroundColor(Color.WHITE)
                            padding(all = 8f)
                            borderRadius(4f)
                            marginBottom(8f)
                        }
                        Text {
                            attr {
                                text("文字: RED → T(0.5) → BLUE")
                                fontSize(18f)
                                fontWeight600()
                                backgroundLinearGradient(
                                    Direction.TO_RIGHT,
                                    ColorStop(Color.RED, 0f),
                                    ColorStop(ctx.tBlack, 0.5f),
                                    ColorStop(Color.BLUE, 1f),
                                )
                            }
                        }
                    }
                    ctx.canvasSample(this, "Canvas1. 红底: TRANSPARENT → WHITE", ctx.bgRed,
                        arrayOf(ColorStop(ctx.tBlack, 0f), ColorStop(Color.WHITE, 1f)))
                    ctx.canvasSample(this, "Canvas2. 红底: TRANSPARENT_WHITE → WHITE", ctx.bgRed,
                        arrayOf(ColorStop(ctx.tWhite, 0f), ColorStop(Color.WHITE, 1f)))
                    ctx.canvasSample(this, "Canvas3. 白底: RED(0) → T(0.5) → BLUE(1)", Color.WHITE,
                        arrayOf(ColorStop(Color.RED, 0f), ColorStop(ctx.tBlack, 0.5f), ColorStop(Color.BLUE, 1f)))
                    ctx.canvasSample(this, "Canvas4. 红底: TRANSPARENT → TRANSPARENT_WHITE（全透）", ctx.bgRed,
                        arrayOf(ColorStop(ctx.tBlack, 0f), ColorStop(ctx.tWhite, 1f)))
                    ctx.canvasSample(this, "Canvas5. 红底: 0x20000000 → WHITE（非零半透边界）", ctx.bgRed,
                        arrayOf(ColorStop(ctx.k20, 0f), ColorStop(Color.WHITE, 1f)))
                }

                // H. 多过渡区间（含全透明混合拆分与不拆分）
                ctx.sectionCard(
                    this,
                    title = "H. 多过渡区间（含全透明）",
                    subtitle = "覆盖同RGB不拆分 + 异RGB拆分 + 连续透明 + 多段交替；H1~H4 理论三端一致，H5 末段为已知边界对照。",
                ) {
                    ctx.gradientSample(this, "H1. 6色标混合: RED(0)→T(.2)→RED(.4)→T(.6)→BLUE(.8)→T(1)（白底）", Color.WHITE, Direction.TO_RIGHT,
                        arrayOf(
                            ColorStop(Color.RED, 0f),
                            ColorStop(ctx.tBlack, 0.2f),
                            ColorStop(Color.RED, 0.4f),
                            ColorStop(ctx.tBlack, 0.6f),
                            ColorStop(Color.BLUE, 0.8f),
                            ColorStop(ctx.tBlack, 1f),
                        ), 36f)
                    ctx.gradientSample(this, "H2. 5色标可见+透明: RED(0)→GREEN(.25)→T(.5)→BLUE(.75)→YELLOW(1)", Color.WHITE, Direction.TO_RIGHT,
                        arrayOf(
                            ColorStop(Color.RED, 0f),
                            ColorStop(Color.GREEN, 0.25f),
                            ColorStop(ctx.tBlack, 0.5f),
                            ColorStop(Color.BLUE, 0.75f),
                            ColorStop(Color.YELLOW, 1f),
                        ), 36f)
                    ctx.gradientSample(this, "H3. 脉冲波纹: T(0)→WHITE(.25)→T(.5)→WHITE(.75)→T(1)（红底）", ctx.bgRed, Direction.TO_RIGHT,
                        arrayOf(
                            ColorStop(ctx.tBlack, 0f),
                            ColorStop(Color.WHITE, 0.25f),
                            ColorStop(ctx.tBlack, 0.5f),
                            ColorStop(Color.WHITE, 0.75f),
                            ColorStop(ctx.tBlack, 1f),
                        ), 36f)
                    ctx.gradientSample(this, "H4. 连续+间隔混合: RED(0)→T(.2)→T(.4)→GREEN(.6)→T(.8)→BLUE(1)", Color.WHITE, Direction.TO_RIGHT,
                        arrayOf(
                            ColorStop(Color.RED, 0f),
                            ColorStop(ctx.tBlack, 0.2f),
                            ColorStop(ctx.tBlack, 0.4f),
                            ColorStop(Color.GREEN, 0.6f),
                            ColorStop(ctx.tBlack, 0.8f),
                            ColorStop(Color.BLUE, 1f),
                        ), 36f)
                    ctx.gradientSample(this, "H5. 同RGB异Alpha夹透明（末段30%RED→WHITE为已知边界）", Color.WHITE, Direction.TO_RIGHT,
                        arrayOf(
                            ColorStop(Color.RED, 0f),
                            ColorStop(ctx.tBlack, 0.3f),
                            ColorStop(Color(0x4DFF0000L), 0.6f),
                            ColorStop(Color.WHITE, 1f),
                        ), 36f)
                }

                // I. 无全透明色标（全部 alpha > 0）
                ctx.sectionCard(
                    this,
                    title = "I. 无全透明色标对照（全部 alpha > 0）",
                    subtitle = "均不触发 alpha==0 归一化：I1/I2 理论三端一致，I3~I5 用于观察非零异 α 固有差异。",
                ) {
                    ctx.gradientSample(this, "I1. 全不透明4段: RED(0)→GREEN(.33)→BLUE(.66)→WHITE(1)", Color.WHITE, Direction.TO_RIGHT,
                        arrayOf(
                            ColorStop(Color.RED, 0f),
                            ColorStop(Color.GREEN, 0.33f),
                            ColorStop(Color.BLUE, 0.66f),
                            ColorStop(Color.WHITE, 1f),
                        ), 34f)
                    ctx.gradientSample(this, "I2. 等Alpha(50%)多段: 50%RED→50%GREEN→50%BLUE（理论一致）", Color.WHITE, Direction.TO_RIGHT,
                        arrayOf(
                            ColorStop(Color(0x80FF0000L), 0f),
                            ColorStop(Color(0x8000FF00L), 0.5f),
                            ColorStop(Color(0x800000FFL), 1f),
                        ), 34f)
                    ctx.gradientSample(this, "I3. 异Alpha多段: 20%RED(0)→GREEN(.33)→20%BLUE(.66)→WHITE(1)", Color.WHITE, Direction.TO_RIGHT,
                        arrayOf(
                            ColorStop(ctx.r20, 0f),
                            ColorStop(Color.GREEN, 0.33f),
                            ColorStop(Color(0x330000FFL), 0.66f),
                            ColorStop(Color.WHITE, 1f),
                        ), 36f)
                    ctx.gradientSample(this, "I4. 极低非零Alpha: 0x02000000(0)→WHITE(.5)→0x02000000(1)（红底）", ctx.bgRed, Direction.TO_RIGHT,
                        arrayOf(
                            ColorStop(Color(0x02000000L), 0f),
                            ColorStop(Color.WHITE, 0.5f),
                            ColorStop(Color(0x02000000L), 1f),
                        ), 34f)
                    ctx.gradientSample(this, "I5. 半透白↔黑: 40%WHITE(0)→BLACK(.5)→40%WHITE(1)（红底）", ctx.bgRed, Direction.TO_RIGHT,
                        arrayOf(
                            ColorStop(Color(0x66FFFFFFL), 0f),
                            ColorStop(Color.BLACK, 0.5f),
                            ColorStop(Color(0x66FFFFFFL), 1f),
                        ), 34f)
                }

                // J. 强对比底色对照（底层纯色与渐变色色相严格区分，方便肉眼捕捉暗带或串色）
                val bgOrange = Color(0xFFFF6D00L)
                ctx.sectionCard(
                    this,
                    title = "J. 强对比底色对照（底色与渐变色严格区分）",
                    subtitle = "外层底色与内层渐变色选用互补/异色相；J1~J9、J11 理论三端一致，J10 为已知边界对照。",
                ) {
                    ctx.gradientSample(this, "J1. 亮黄底: T(0) → BLUE(1)（互补色）", ctx.bgYellow, Direction.TO_RIGHT,
                        arrayOf(ColorStop(ctx.tBlack, 0f), ColorStop(Color.BLUE, 1f)), 36f)
                    ctx.gradientSample(this, "J2. 亮黄底: TW(0) → BLUE(1)（J1 对照）", ctx.bgYellow, Direction.TO_RIGHT,
                        arrayOf(ColorStop(ctx.tWhite, 0f), ColorStop(Color.BLUE, 1f)), 36f)
                    ctx.gradientSample(this, "J3. 青底: T(0) → RED(1)（互补色）", ctx.bgCyan, Direction.TO_RIGHT,
                        arrayOf(ColorStop(ctx.tBlack, 0f), ColorStop(Color.RED, 1f)), 36f)
                    ctx.gradientSample(this, "J4. 青底: TR(0) → RED(1)（J3 对照）", ctx.bgCyan, Direction.TO_RIGHT,
                        arrayOf(ColorStop(ctx.tRed, 0f), ColorStop(Color.RED, 1f)), 36f)
                    ctx.gradientSample(this, "J5. 品红底: T(0) → GREEN(1)（互补色）", ctx.bgMagenta, Direction.TO_RIGHT,
                        arrayOf(ColorStop(ctx.tBlack, 0f), ColorStop(Color.GREEN, 1f)), 36f)
                    ctx.gradientSample(this, "J6. 亮绿底: RED(0) → T(.5) → BLUE(1)（中点应纯透绿底）", ctx.bgGreen, Direction.TO_RIGHT,
                        arrayOf(ColorStop(Color.RED, 0f), ColorStop(ctx.tBlack, 0.5f), ColorStop(Color.BLUE, 1f)), 38f)
                    ctx.gradientSample(this, "J7. 青底: RED(0) → T(.5) → RED(1)（中点应纯透青底）", ctx.bgCyan, Direction.TO_RIGHT,
                        arrayOf(ColorStop(Color.RED, 0f), ColorStop(ctx.tBlack, 0.5f), ColorStop(Color.RED, 1f)), 36f)
                    ctx.gradientSample(this, "J8. 橙底: T(0)→BLUE(.33)→T(.66)→WHITE(1)（多段异色底）", bgOrange, Direction.TO_RIGHT,
                        arrayOf(
                            ColorStop(ctx.tBlack, 0f),
                            ColorStop(Color.BLUE, 0.33f),
                            ColorStop(ctx.tBlack, 0.66f),
                            ColorStop(Color.WHITE, 1f),
                        ), 38f)
                    ctx.gradientSample(this, "J9. 品红底: T(0) → TW(1)（全透明，应纯品红）", ctx.bgMagenta, Direction.TO_RIGHT,
                        arrayOf(ColorStop(ctx.tBlack, 0f), ColorStop(ctx.tWhite, 1f)), 32f)
                    ctx.gradientSample(this, "J10. 亮黄底: 20%黑(0x33000000) → BLUE(1)（已知边界对照）", ctx.bgYellow, Direction.TO_RIGHT,
                        arrayOf(ColorStop(Color(0x33000000L), 0f), ColorStop(Color.BLUE, 1f)), 36f)
                    ctx.gradientSample(this, "J11. 亮绿底: 50%RED(0) → 50%BLUE(1)（等α，理论一致）", ctx.bgGreen, Direction.TO_RIGHT,
                        arrayOf(ColorStop(Color(0x80FF0000L), 0f), ColorStop(Color(0x800000FFL), 1f)), 36f)
                }

                View { attr { height(28f) } }
            }
        }
    }

    private fun sectionCard(
        parent: ViewContainer<*, *>,
        title: String,
        subtitle: String,
        content: ViewContainer<*, *>.() -> Unit,
    ) {
        parent.View {
            attr {
                marginLeft(10f)
                marginRight(10f)
                marginTop(10f)
                padding(all = 10f)
                borderRadius(8f)
                backgroundColor(Color.WHITE)
                flexDirectionColumn()
            }
            Text {
                attr {
                    text(title)
                    fontSize(14f)
                    fontWeight700()
                    color(Color(0xFF222222L))
                }
            }
            Text {
                attr {
                    marginTop(2f)
                    marginBottom(8f)
                    text(subtitle)
                    fontSize(11f)
                    color(Color(0xFF666666L))
                }
            }
            content()
        }
    }

    private fun gradientSample(
        parent: ViewContainer<*, *>,
        label: String,
        baseColor: Color,
        direction: Direction,
        colorStops: Array<ColorStop>,
        barHeight: Float,
        overlayText: String? = null,
    ) {
        parent.View {
            attr {
                flexDirectionColumn()
                marginBottom(6f)
            }
            Text {
                attr {
                    text(label)
                    fontSize(11f)
                    color(Color(0xFF333333L))
                    marginBottom(2f)
                }
            }
            // 外层纯色底，内层渐变，避免 iOS 同时设置 background 与 backgroundLinearGradient 时丢失底色
            View {
                attr {
                    height(barHeight)
                    backgroundColor(baseColor)
                }
                View {
                    attr {
                        flex(1f)
                        justifyContentCenter()
                        backgroundLinearGradient(direction, *colorStops)
                    }
                    if (overlayText != null) {
                        Text {
                            attr {
                                marginLeft(12f)
                                text(overlayText)
                                fontSize(20f)
                                fontWeight500()
                                color(Color(0xFF222222L))
                            }
                        }
                    }
                }
            }
        }
    }

    private fun directionTile(parent: ViewContainer<*, *>, direction: Direction) {
        val ctx = this
        parent.View {
            attr {
                flex(1f)
                flexDirectionColumn()
            }
            Text {
                attr {
                    text("${direction.ordinal}: ${direction.name}")
                    fontSize(11f)
                    color(Color(0xFF333333L))
                    marginBottom(2f)
                }
            }
            View {
                attr {
                    height(62f)
                    backgroundColor(ctx.bgRed)
                }
                View {
                    attr {
                        flex(1f)
                        backgroundLinearGradient(
                            direction,
                            ColorStop(ctx.tBlack, 0f),
                            ColorStop(Color.WHITE, 1f),
                        )
                    }
                }
            }
        }
    }

    private fun canvasSample(
        parent: ViewContainer<*, *>,
        label: String,
        baseColor: Color,
        stops: Array<ColorStop>,
    ) {
        parent.View {
            attr {
                flexDirectionColumn()
                marginBottom(6f)
            }
            Text {
                attr {
                    text(label)
                    fontSize(11f)
                    color(Color(0xFF333333L))
                    marginBottom(2f)
                }
            }
            View {
                attr {
                    height(34f)
                    backgroundColor(baseColor)
                }
                Canvas({
                    attr { flex(1f) }
                }) { context, width, height ->
                    val gradient = context.createLinearGradient(0f, 0f, width, 0f)
                    for (s in stops) {
                        gradient.addColorStop(s.stopIn01, s.color)
                    }
                    context.beginPath()
                    context.moveTo(0f, 0f)
                    context.lineTo(width, 0f)
                    context.lineTo(width, height)
                    context.lineTo(0f, height)
                    context.closePath()
                    context.fillStyle(gradient)
                    context.fill()
                }
            }
        }
    }
}
