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

OH_Drawing_TextDecoration ConvertToTextDecoration(const std::string &textDecoration);

OH_Drawing_EllipsisModal ConvertToTextBreakMode(const std::string &breakeMode);

OH_Drawing_FontStyle ConvertToFontStyle(const std::string &fontStyle);

uint32_t ConvertToHexColor(const std::string &colorStr);

// 归一化线性渐变中的全透明色标（alpha == 0），使鸿蒙非预乘 Alpha 插值效果与 Android/Web 对齐：
// - 仅检查紧邻色标（i - 1 / i + 1），单侧可见时继承该侧 RGB；
// - 两侧均为不同 RGB 的紧邻可见色标时，在同一 location 拆分为两个透明色标分别继承左右 RGB。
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
