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

#ifndef CORE_RENDER_OHOS_KRCONVERTUTIL_H
#define CORE_RENDER_OHOS_KRCONVERTUTIL_H

#include <arkui/native_type.h>
#include <native_drawing/drawing_text_typography.h>
#include <cstddef>
#include <cstdint>
#include <string>
#include <vector>
#include "libohos_render/foundation/KRBorderRadiuses.h"
#include "libohos_render/foundation/KRSize.h"
#include "libohos_render/foundation/type/KRRenderValue.h"

namespace kuikly {
namespace util {

ArkUI_EnterKeyType ConvertToEnterKeyType(const std::string &enter_key_type);

const std::u16string ConvertEnterKeyTypeToString(ArkUI_EnterKeyType enter_key_type);

ArkUI_TextInputType ConvertToInputType(const std::string &input_type);

std::u32string ConvertToU32String(const std::string &input);

std::string ConvertToNormalString(const std::u32string &input);

ArkUI_TextAlignment ConvertToArkUITextAlign(const std::string &textAlign);

OH_Drawing_TextAlign ConvertToTextAlign(const std::string &textAlign);

OH_Drawing_TextVerticalAlignment ConvertToTextVerticalAlignment(const std::string &verticalAlign);

OH_Drawing_TextDecoration ConvertToTextDecoration(const std::string &textDecoration);

OH_Drawing_EllipsisModal ConvertToTextBreakMode(const std::string &breakeMode);

OH_Drawing_FontStyle ConvertToFontStyle(const std::string &fontStyle);

uint32_t ConvertToHexColor(const std::string &colorStr);

// 归一化线性渐变中的全透明色标（alpha == 0），使鸿蒙非预乘 Alpha 插值效果与 Android/Web 的预乘插值对齐。
// 目的：消除透明黑（如 0x00000000）向可见色过渡时因 RGB(0,0,0) 参与线性插值造成的发暗/灰黑带；
//       放在 KRConvertUtil 与 ConvertToHexColor 同处，便于 View/Text/Canvas 复用并覆盖宿主颜色 token，且不改动 core/。
// 思路：分段线性插值中每个区间 [n, n+1] 仅依赖相邻两端点，故仅检查紧邻色标（i - 1 / i + 1）：
// - 单侧可见（alpha > 0）：将当前全透明色标 RGB 替换为该侧 RGB（不向更远处扫描，连续全透明段恒不可见）；
// - 两侧可见且 RGB 相同：原地替换为该 RGB（不拆分）；
// - 两侧可见且 RGB 不同：在同一 location 拆分为两个透明色标，分别继承左右可见色 RGB。
// 已知边界：区间两端均为可见色（alpha > 0）、RGB 不同且 alpha 不相同时，仍受平台预乘/非预乘插值策略影响，归一化不覆盖。
void NormalizeTransparentColorStops(std::vector<uint32_t> &colors, std::vector<float> &locations);

ArkUI_BorderStyle ConverToBorderStyle(const std::string &string);

float ConvertToFloat(const std::string &string);

std::tuple<float, float, float, float> ToArgb(const std::string &color_str);

std::string ConvertDoubleToString(double value);

std::vector<std::string> ConvertSplit(const std::string &str, const std::string &delimiters);

OH_Drawing_FontWeight ConvertFontWeight(int fontWeight, float scale);

ArkUI_FontWeight ConvertArkUIFontWeight(int fontWeight, float scale);

std::u16string AsciiToUTF16(const char *s, size_t n);
std::u16string AsciiToUTF16(const std::string &s);

std::u16string UTF8ToUTF16(const std::string &s);
std::u16string UTF8ToUTF16(const char *s, size_t n);
std::string UTF16ToUTF8(const std::u16string &s);

std::u16string ConvertSizeToString(const KRSize &size);

KRBorderRadiuses ConverToBorderRadiuses(const std::string &borderRadiusString);

std::string ConvertToPathCommand(const std::string &pathProp);

}  // namespace util
}  // namespace kuikly

#endif  // CORE_RENDER_OHOS_KRCONVERTUTIL_H
