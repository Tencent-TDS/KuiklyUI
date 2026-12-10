/*
 * Tencent is pleased to support the open source community by making KuiklyUI
 * available.
 * Copyright (C) 2025 Tencent. All rights reserved.
 * Licensed under the License of KuiklyUI;
 * https://github.com/Tencent-TDS/KuiklyUI/blob/main/LICENSE
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.tencent.kuikly.demo.pages.demo

import com.tencent.kuikly.core.annotations.Page
import com.tencent.kuikly.core.base.Color
import com.tencent.kuikly.core.base.ViewBuilder
import com.tencent.kuikly.core.base.ViewContainer
import com.tencent.kuikly.core.base.attr.ImageUri
import com.tencent.kuikly.core.views.Image
import com.tencent.kuikly.core.views.ImageSpan
import com.tencent.kuikly.core.views.RichText
import com.tencent.kuikly.core.views.Scroller
import com.tencent.kuikly.core.views.Span
import com.tencent.kuikly.core.views.Text
import com.tencent.kuikly.core.views.View
import com.tencent.kuikly.demo.pages.base.BasePager
import com.tencent.kuikly.demo.pages.demo.base.NavBar

/**
 * RichText ImageSpan：图标高度与行高接近时，图标仍应显示。
 *
 * 图标叠在排版引擎返回的占位区上，占位区坐标经取整后回传。行高只有十几像素时，
 * 取整会把"占位区纵坐标 + 高度"放大到略大于 RichText 高度（例如 1 + 18 > 18.91），
 * 此时不能据此判定占位区超出 RichText 而隐藏图标。
 *
 * 每个用例都写明了预期效果，方便在 Android、iOS 和 OHOS 上对比。
 */
@Page("RichTextImageSpanRepro")
internal class RichTextImageSpanReproPage : BasePager() {

    override fun body(): ViewBuilder {
        return {
            NavBar {
                attr {
                    title = "RichText ImageSpan"
                }
            }
            Scroller {
                attr {
                    flex(1f)
                    backgroundColor(Color.WHITE)
                    padding(all = 16f)
                }

                caption(
                    "1. 18 icon + 16 text, auto height. Expected: the icon is shown on the left " +
                        "of the text and vertically centered with it."
                )
                RichText {
                    attr {
                        fontSize(16f)
                    }
                    ImageSpan {
                        size(ICON_SIZE, ICON_SIZE)
                        marginRight(6f)
                        src(ImageUri.pageAssets("error.png"))
                    }
                    Span {
                        text("Something went wrong, ")
                    }
                    Span {
                        text("retry")
                        color(Color(0xFF1E88E5))
                    }
                }

                caption(
                    "2. Control: a plain Image next to the same text. Expected: identical to case 1."
                )
                View {
                    attr {
                        flexDirectionRow()
                        alignItemsCenter()
                    }
                    Image {
                        attr {
                            size(ICON_SIZE, ICON_SIZE)
                            marginRight(6f)
                            src(ImageUri.pageAssets("error.png"))
                        }
                    }
                    Text {
                        attr {
                            fontSize(16f)
                            text("Something went wrong, retry")
                        }
                    }
                }

                caption(
                    "3. 18 icon + 18 text, auto height. Expected: the icon is shown; the line is " +
                        "taller than the icon here."
                )
                RichText {
                    attr {
                        fontSize(18f)
                    }
                    ImageSpan {
                        size(ICON_SIZE, ICON_SIZE)
                        marginRight(6f)
                        src(ImageUri.pageAssets("error.png"))
                    }
                    Span {
                        text("Something went wrong, ")
                    }
                    Span {
                        text("retry")
                        color(Color(0xFF1E88E5))
                    }
                }
            }
        }
    }

}

private const val ICON_SIZE = 18f

/** Grey caption above each case describing the expected rendering. */
private fun ViewContainer<*, *>.caption(expected: String) {
    Text {
        attr {
            fontSize(12f)
            color(Color(0xFF616161))
            text(expected)
            marginTop(16f)
            marginBottom(6f)
        }
    }
}
