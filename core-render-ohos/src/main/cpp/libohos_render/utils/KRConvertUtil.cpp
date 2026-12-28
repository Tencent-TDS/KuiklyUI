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

#include "libohos_render/utils/KRConvertUtil.h"
#include "libohos_render/adapter/KRRenderAdapterManager.h"
#include "libohos_render/foundation/KRConfig.h"
#include "libohos_render/utils/KRRenderLoger.h"
#include "libohos_render/utils/json/Box.h"
#include "libohos_render/utils/KRUtfUtil.h"
#include <array>
#include <cstdio>
#include <iostream>
#include <sstream>

namespace kuikly {
namespace util {

ArkUI_EnterKeyType ConvertToEnterKeyType(const std::string &enter_key_type) {
    if (enter_key_type == "search") {
        return ARKUI_ENTER_KEY_TYPE_SEARCH;
    }
    if (enter_key_type == "send") {
        return ARKUI_ENTER_KEY_TYPE_SEND;
    }
    if (enter_key_type == "go") {
        return ARKUI_ENTER_KEY_TYPE_GO;
    }
    if (enter_key_type == "done") {
        return ARKUI_ENTER_KEY_TYPE_DONE;
    }
    if (enter_key_type == "next") {
        return ARKUI_ENTER_KEY_TYPE_NEXT;
    }
    if (enter_key_type == "previous") {
        return ARKUI_ENTER_KEY_TYPE_PREVIOUS;
    }
    if (enter_key_type == "none") {
        return ARKUI_ENTER_KEY_TYPE_NEW_LINE;
    }
    return ARKUI_ENTER_KEY_TYPE_DONE;
}

const std::u16string ConvertEnterKeyTypeToString(ArkUI_EnterKeyType enter_key_type) {
    switch (enter_key_type) {
        case ARKUI_ENTER_KEY_TYPE_SEARCH:
            return u"search";
        case ARKUI_ENTER_KEY_TYPE_SEND:
            return u"send";
        case ARKUI_ENTER_KEY_TYPE_GO:
            return u"go";
        case ARKUI_ENTER_KEY_TYPE_DONE:
            return u"done";
        case ARKUI_ENTER_KEY_TYPE_NEXT:
            return u"next";
        case ARKUI_ENTER_KEY_TYPE_PREVIOUS:
            return u"previous";
        default:
            return u"";
    }
}

ArkUI_TextInputType ConvertToInputType(const std::string &input_type) {
    if (input_type == "number") {
        return ARKUI_TEXTINPUT_TYPE_NUMBER;
    }
    if (input_type == "phone") {
        return ARKUI_TEXTINPUT_TYPE_PHONE_NUMBER;
    }
    if (input_type == "email") {
        return ARKUI_TEXTINPUT_TYPE_EMAIL;
    }
    if (input_type == "password") {
        return ARKUI_TEXTINPUT_TYPE_PASSWORD;
    }
    if (input_type == "numberPassword") {
        return ARKUI_TEXTINPUT_TYPE_NUMBER_PASSWORD;
    }
    if (input_type == "decimal") {
        return ARKUI_TEXTINPUT_TYPE_NUMBER_DECIMAL;
    }
    return ARKUI_TEXTINPUT_TYPE_NORMAL;
}

std::u32string ConvertToU32String(const std::string &input) {
    return utf::ToUTF32(input);
}

std::string ConvertToNormalString(const std::u32string &input) {
    return utf::ToUTF8(input);
}

ArkUI_TextAlignment ConvertToArkUITextAlign(const std::string &textAlign) {
    if (textAlign == "center") {
        return ARKUI_TEXT_ALIGNMENT_CENTER;
    }
    if (textAlign == "left") {
        return ARKUI_TEXT_ALIGNMENT_START;
    }
    if (textAlign == "right") {
        return ARKUI_TEXT_ALIGNMENT_END;
    }
    if (textAlign == "justify") {
        return ARKUI_TEXT_ALIGNMENT_JUSTIFY;
    }
    return ARKUI_TEXT_ALIGNMENT_START;
    // OH_Drawing_SetTextStyleDecoration(OH_Drawing_TextStyle *, int)
}

OH_Drawing_TextAlign ConvertToTextAlign(const std::string &textAlign) {
    if (textAlign == "center") {
        return TEXT_ALIGN_CENTER;
    }
    if (textAlign == "left") {
        return TEXT_ALIGN_LEFT;
    }
    if (textAlign == "right") {
        return TEXT_ALIGN_RIGHT;
    }
    if (textAlign == "justify") {
        return TEXT_ALIGN_JUSTIFY;
    }
    return TEXT_ALIGN_LEFT;
    // OH_Drawing_SetTextStyleDecoration(OH_Drawing_TextStyle *, int)
}

OH_Drawing_TextVerticalAlignment ConvertToTextVerticalAlignment(const std::string &verticalAlign) {
    if (verticalAlign == "baseline") {
        return TEXT_VERTICAL_ALIGNMENT_BASELINE;
    }
    if (verticalAlign == "top") {
        return TEXT_VERTICAL_ALIGNMENT_TOP;
    }
    if (verticalAlign == "bottom") {
        return TEXT_VERTICAL_ALIGNMENT_BOTTOM;
    }
    return TEXT_VERTICAL_ALIGNMENT_CENTER;
}

OH_Drawing_TextDecoration ConvertToTextDecoration(const std::string &textDecoration) {
    if (textDecoration == "underline") {
        return TEXT_DECORATION_UNDERLINE;
    }

    if (textDecoration == "line-through") {
        return TEXT_DECORATION_LINE_THROUGH;
    }
    return TEXT_DECORATION_NONE;
}

OH_Drawing_EllipsisModal ConvertToTextBreakMode(const std::string &breakeMode) {
    if (breakeMode == "middle") {
        return ELLIPSIS_MODAL_MIDDLE;
    }

    if (breakeMode == "head") {
        return ELLIPSIS_MODAL_HEAD;
    }

    return ELLIPSIS_MODAL_TAIL;
}

OH_Drawing_FontStyle ConvertToFontStyle(const std::string &fontStyle) {
    if (fontStyle == "italic") {
        return FONT_STYLE_ITALIC;
    }
    return FONT_STYLE_NORMAL;
}

uint32_t ConvertToHexColor(const std::string &colorStr) {
    try {
        auto color_adapter = KRRenderAdapterManager::GetInstance().GetColorAdapter();
        if (color_adapter) {
            std::int64_t hex = color_adapter->GetHexColor(colorStr);
            if (hex != -1) {
                return hex;
            }
        }
        uint32_t hex = std::stol(colorStr);
        return hex;
    } catch (...) {
    }
    return 0;
}

// 目的：使鸿蒙非预乘 Alpha 插值在存在全透明端点时与 Android/Web 预乘插值保持一致
// 思路：不改动 ArkUI 原生渐变 API，仅利用 alpha == 0 时改写 RGB 对端点本身无副作用的特性，
//       在紧邻区间 [i-1, i] / [i, i+1] 内令透明端点 RGB 与相邻可见端点一致，使两套公式退化为恒等
void NormalizeTransparentColorStops(std::vector<uint32_t> &colors, std::vector<float> &locations) {
    constexpr uint32_t kRgbMask = 0x00FFFFFFu;
    const size_t count = colors.size();
    if (count < 2 || count != locations.size()) {
        return;
    }
    // 颜色格式为 0xAARRGGBB，仅对 alpha == 0 的色标进行归一化
    auto isFullyTransparent = [](uint32_t c) { return ((c >> 24) & 0xFFu) == 0u; };
    auto isVisible = [](uint32_t c) { return ((c >> 24) & 0xFFu) > 0u; };

    // 零分配快路径：仅在首次需要改写时分配结果数组，避免无透明色标或已对齐场景产生额外拷贝
    bool hasResult = false;
    std::vector<uint32_t> resultColors;
    std::vector<float> resultLocations;

    for (size_t i = 0; i < count; ++i) {
        const uint32_t current = colors[i];
        const float stop = locations[i];
        // 非全透明色标携带真实可见颜色，改写 RGB 会破坏业务意图，直接保留
        if (!isFullyTransparent(current)) {
            if (hasResult) {
                resultColors.push_back(current);
                resultLocations.push_back(stop);
            }
            continue;
        }

        // 仅检查紧邻色标（i - 1 / i + 1）：若紧邻也是全透明，对应区间恒透明不可见，无需向外扫描
        const bool hasPrevVisible = (i > 0) && isVisible(colors[i - 1]);
        const bool hasNextVisible = (i + 1 < count) && isVisible(colors[i + 1]);
        const uint32_t prevColor = hasPrevVisible ? colors[i - 1] : 0u;
        const uint32_t nextColor = hasNextVisible ? colors[i + 1] : 0u;

        // 两侧均为可见色且 RGB 不同时，单个透明节点无法同时满足左右两个区间，需在同 location 拆分
        const bool needSplit =
            hasPrevVisible && hasNextVisible && ((prevColor & kRgbMask) != (nextColor & kRgbMask));
        // 仅单侧可见，或两侧可见且 RGB 相同，原地替换为单一目标 RGB 即可
        const bool hasSingleTarget = !needSplit && (hasPrevVisible || hasNextVisible);
        const uint32_t singleTarget = hasPrevVisible ? prevColor : nextColor;

        const bool changed =
            needSplit || (hasSingleTarget && ((current & kRgbMask) != (singleTarget & kRgbMask)));
        if (!changed) {
            if (hasResult) {
                resultColors.push_back(current);
                resultLocations.push_back(stop);
            }
            continue;
        }

        if (!hasResult) {
            hasResult = true;
            resultColors.reserve(count + 1);
            resultLocations.reserve(count + 1);
            for (size_t j = 0; j < i; ++j) {
                resultColors.push_back(colors[j]);
                resultLocations.push_back(locations[j]);
            }
        }

        if (needSplit) {
            resultColors.push_back(prevColor & kRgbMask);
            resultLocations.push_back(stop);
            resultColors.push_back(nextColor & kRgbMask);
            resultLocations.push_back(stop);
        } else {
            resultColors.push_back(singleTarget & kRgbMask);
            resultLocations.push_back(stop);
        }
    }

    if (hasResult) {
        colors.swap(resultColors);
        locations.swap(resultLocations);
    }
}

ArkUI_BorderStyle ConverToBorderStyle(const std::string &string) {
    if (string == "dotted") {
        return ARKUI_BORDER_STYLE_DOTTED;
    }
    if (string == "dashed") {
        return ARKUI_BORDER_STYLE_DASHED;
    }
    return ARKUI_BORDER_STYLE_SOLID;
}

float ConvertToFloat(const std::string &string) {
    if (string.length() == 1 && string == "0") {
        return 0;
    }
    try {
        return std::stof(string);
    } catch (...) {
        return 0;
    }
}

std::tuple<float, float, float, float> ToArgb(const std::string &color_str) {
    auto hex_color = ConvertToHexColor(color_str);
    float ratio = 255;
    auto a = static_cast<float>((hex_color >> 24) & 0xff) / ratio;
    auto r = static_cast<float>((hex_color >> 16) & 0xff) / ratio;
    auto g = static_cast<float>((hex_color >> 8) & 0xff) / ratio;
    auto b = static_cast<float>((hex_color >> 0) & 0xff) / ratio;
    return std::make_tuple(a, r, g, b);
}

std::vector<std::string> ConvertSplit(const std::string &str, const std::string &delimiters) {
    std::vector<std::string> result;
    std::size_t start = 0;
    std::size_t end = str.find_first_of(delimiters);

    while (end != std::string::npos) {
        result.push_back(str.substr(start, end - start));
        start = end + 1;
        end = str.find_first_of(delimiters, start);
    }

    result.push_back(str.substr(start));
    return result;
}

static constexpr int ConvertFontWeightCommon(int fontWeight, float scale){
    if(fontWeight == 0){
        // font weight defaults to `regular` if not specified
        fontWeight = 400;
    }

    if(scale <= 0.00001){
        // scale defaults to 1(no scale) 
        scale = 1;
    }
    // apply scale
    fontWeight = (int)(fontWeight * scale);
    
    int index = (fontWeight + 50) / 100 - 1;
    index = (index < 0) ? 0 : (index > 8 ? 8 : index);
    
    return index;
}

OH_Drawing_FontWeight ConvertFontWeight(int fontWeight, float scale) {
    return (OH_Drawing_FontWeight)ConvertFontWeightCommon(fontWeight, scale);
}

ArkUI_FontWeight ConvertArkUIFontWeight(int fontWeight, float scale) {
    return (ArkUI_FontWeight)ConvertFontWeightCommon(fontWeight, scale);
}

// compile time check
static_assert(FONT_WEIGHT_100 == (int)ARKUI_FONT_WEIGHT_W100);
static_assert(FONT_WEIGHT_100 == 0);
static_assert(FONT_WEIGHT_200 == (int)ARKUI_FONT_WEIGHT_W200);
static_assert(FONT_WEIGHT_200 == 1);
static_assert(FONT_WEIGHT_300 == (int)ARKUI_FONT_WEIGHT_W300);
static_assert(FONT_WEIGHT_300 == 2);
static_assert(FONT_WEIGHT_400 == (int)ARKUI_FONT_WEIGHT_W400);
static_assert(FONT_WEIGHT_400 == 3);
static_assert(FONT_WEIGHT_500 == (int)ARKUI_FONT_WEIGHT_W500);
static_assert(FONT_WEIGHT_500 == 4);
static_assert(FONT_WEIGHT_600 == (int)ARKUI_FONT_WEIGHT_W600);
static_assert(FONT_WEIGHT_600 == 5);
static_assert(FONT_WEIGHT_700 == (int)ARKUI_FONT_WEIGHT_W700);
static_assert(FONT_WEIGHT_700 == 6);
static_assert(FONT_WEIGHT_800 == (int)ARKUI_FONT_WEIGHT_W800);
static_assert(FONT_WEIGHT_800 == 7);
static_assert(FONT_WEIGHT_900 == (int)ARKUI_FONT_WEIGHT_W900);
static_assert(FONT_WEIGHT_900 == 8);
static_assert(ConvertFontWeightCommon(400, 1) == 3);
static_assert(ConvertFontWeightCommon(500, 1) == 4);
static_assert(ConvertFontWeightCommon(600, 1) == 5);
static_assert(ConvertFontWeightCommon(600, 1.5) == 8);

std::u16string AsciiToUTF16(const char *s, size_t n) {
    std::u16string out;
    if (s == nullptr || n == 0) {
        return out;
    }
    out.resize(n);
    for (size_t i = 0; i < n; ++i) {
        out[i] = static_cast<char16_t>(static_cast<unsigned char>(s[i]));
    }
    return out;
}

std::u16string AsciiToUTF16(const std::string &s) {
    return AsciiToUTF16(s.data(), s.size());
}

std::u16string UTF8ToUTF16(const char *s, size_t n) {
    if (s == nullptr || n == 0) {
        return std::u16string();
    }
    return kuikly::util::json::UTF8ToUTF16(s, n);
}

std::u16string UTF8ToUTF16(const std::string &s) {
    return kuikly::util::json::UTF8ToUTF16(s.data(), s.size());
}

std::string UTF16ToUTF8(const std::u16string &s) {
    return kuikly::util::json::UTF16ToUTF8(reinterpret_cast<const uint16_t *>(s.data()), s.size());
}

std::u16string ConvertSizeToString(const KRSize &size) {
    std::array<char, 50> buffer;
    // %.2lf 会四舍五入，第三位小数 <5 时会被舍去（如 10.999 -> 10.99），
    // 导致回传尺寸比真实值偏小，可能引发布局截断。这里给宽高各加 0.005 再格式化，
    // 确保回传尺寸不小于真实尺寸（向上截取保留 2 位小数）。
    const int n = std::snprintf(buffer.data(), buffer.size(), "%.2lf|%.2lf", size.width + 0.005, size.height + 0.005);
    return AsciiToUTF16(buffer.data(), n > 0 ? static_cast<size_t>(n) : 0);
}

KRBorderRadiuses ConverToBorderRadiuses(const std::string &borderRadiusString) {
    auto splits = ConvertSplit(borderRadiusString, ",");
    return KRBorderRadiuses(ConvertToFloat(splits[0]), ConvertToFloat(splits[1]), ConvertToFloat(splits[2]),
                            ConvertToFloat(splits[3]));
}

std::string ConvertToPathCommand(const std::string &pathProp) {
    if (pathProp.empty()) {
        return "";
    }
    auto splits = ConvertSplit(pathProp, " ");
    std::ostringstream oss;
    int index = 0;
    auto dpi = KRConfig::GetDpi();
    try {
        bool indexOutOfBounds = false;
        int size = splits.size();
        while (index < size) {
            const std::string &command = splits[index];
            if (command == "M" || command == "L") {
                if (size < index + 3) {
                    indexOutOfBounds = true;
                    break;
                }
                float x = std::stof(splits[index + 1]) * dpi;
                float y = std::stof(splits[index + 2]) * dpi;
                oss << command << x << ',' << y;
                index += 3;
            } else if (command == "R") {
                if (size < index + 7) {
                    indexOutOfBounds = true;
                    break;
                }
                float cx = std::stof(splits[index + 1]) * dpi;
                float cy = std::stof(splits[index + 2]) * dpi;
                float radius = std::stof(splits[index + 3]) * dpi;
                float startAngle = std::stof(splits[index + 4]) * 180 / M_PI;
                float endAngle = std::stof(splits[index + 5]) * 180 / M_PI;
                bool ccw = splits[index + 6] == "1";
                float sweepAngle = endAngle - startAngle;
                if (ccw) {
                    // Preprocessing for counter-clockwise drawing:
                    // 0. Angles in (-720, 0] require no processing
                    // 1. sweepAngle > 0, startAngle and endAngle represent absolute angles, convert to [-360, 0)
                    // 2. sweepAngle <= -720, drawing exceeds 2 turns, convert to (-720, -360]
                    // Rules 2 and 3 share the same formula; In summary, final sweepAngle is in (-720, 0]
                    if (sweepAngle > 0 || sweepAngle <= -720) {
                        sweepAngle = std::fmod(sweepAngle, 360) - 360;
                    }
                } else {
                    // Preprocessing for clockwise drawing:
                    // 0. Angles in [0, 720) require no processing
                    // 1. sweepAngle < 0, startAngle and endAngle represent absolute angles, convert to (0, 360]
                    // 2. sweepAngle >= 720, drawing exceeds 2 turns, convert to [360, 720)
                    // Rules 2 and 3 share the same formula; In summary, final sweepAngle is in [0, 720)
                    if (sweepAngle < 0 || sweepAngle >= 720) {
                        sweepAngle = std::fmod(sweepAngle, 360) + 360;
                    }
                }
                float startX = cx + radius * std::cos(startAngle * M_PI / 180.0);
                float startY = cy + radius * std::sin(startAngle * M_PI / 180.0);
                float endX = cx + radius * std::cos(endAngle * M_PI / 180.0);
                float endY = cy + radius * std::sin(endAngle * M_PI / 180.0);
                char sweepFlag = ccw ? '0' : '1';
                oss << (index == 0 ? 'M' : 'L') << startX << ',' << startY;
                if (std::fabs(sweepAngle) < 360) {
                    // Deal with arc less than 2π
                    char largeArcFlag = (std::fabs(sweepAngle) < 180) ? '0' : '1';
                    oss << 'A' << radius << ',' << radius << " 0 " << largeArcFlag << ' ' << sweepFlag << ' ' << endX
                        << ',' << endY;
                } else {
                    // Deal with arc greater than or equal to 2π
                    float halfSweepAngle = sweepAngle * 0.5;
                    float midX = cx + radius * std::cos((startAngle + halfSweepAngle) * M_PI / 180.0);
                    float midY = cy + radius * std::sin((startAngle + halfSweepAngle) * M_PI / 180.0);
                    oss << 'A' << radius << ',' << radius << " 0 1 " << sweepFlag << ' ' << midX << ',' << midY;
                    oss << 'A' << radius << ',' << radius << " 0 1 " << sweepFlag << ' ' << endX << ',' << endY;
                }
                index += 7;
            } else if (command == "Z") {
                oss << command;
                index += 1;
            } else if (command == "Q") {
                if (size < index + 5) {
                    indexOutOfBounds = true;
                    break;
                }
                float cx = std::stof(splits[index + 1]) * dpi;
                float cy = std::stof(splits[index + 2]) * dpi;
                float x = std::stof(splits[index + 3]) * dpi;
                float y = std::stof(splits[index + 4]) * dpi;
                oss << command << cx << ',' << cy << ' ' << x << ',' << y;
                index += 5;
            } else if (command == "C") {
                if (size < index + 7) {
                    indexOutOfBounds = true;
                    break;
                }
                float cx1 = std::stof(splits[index + 1]) * dpi;
                float cy1 = std::stof(splits[index + 2]) * dpi;
                float cx2 = std::stof(splits[index + 3]) * dpi;
                float cy2 = std::stof(splits[index + 4]) * dpi;
                float x = std::stof(splits[index + 5]) * dpi;
                float y = std::stof(splits[index + 6]) * dpi;
                oss << command << cx1 << ',' << cy1 << ' ' << cx2 << ',' << cy2 << ' ' << x << ',' << y;
                index += 7;
            } else {
                KR_LOG_ERROR_WITH_TAG("ClipPath") << "Unknown path command: " << command;
                return "";
            }
        }
        if (indexOutOfBounds) {
            KR_LOG_ERROR_WITH_TAG("ClipPath")
                << "Invalid param length command: " << splits[index] << " size: " << (size - index);
            return "";
        }
        return oss.str();
    } catch (...) {
        KR_LOG_ERROR_WITH_TAG("ClipPath") << "Invalid param type";
        return "";
    }
}

}  // namespace util
}  // namespace kuikly
