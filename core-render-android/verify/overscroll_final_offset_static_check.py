#!/usr/bin/env python3
"""Static source-shape check for OverScrollHandler.getFinalOffset().

This is not a JVM unit test, is not wired into Gradle or CI, and does not
execute the Kotlin implementation. It only guards the reviewed branch shape.
"""

from pathlib import Path
import sys

REPO_ROOT = Path(__file__).resolve().parents[2]
LIST_DIR = REPO_ROOT / "core-render-android/src/main/java/com/tencent/kuikly/core/render/android/expand/component/list"
HANDLER = LIST_DIR / "OverScrollHandler.kt"
RECYCLER = LIST_DIR / "KRRecyclerView.kt"

handler = HANDLER.read_text(encoding="utf-8")
recycler = RECYCLER.read_text(encoding="utf-8")
start = handler.index("    private fun getFinalOffset(")
end = handler.index("    private fun setFinalTranslation(", start)
body = handler[start:end]

static_checks = [
    (
        "explicit_inset_keeps_fixed_start_offset",
        "if (viewContentInset != null) return startOffset.roundToInt().toFloat()" in body,
    ),
    (
        "end_drag_falls_back_to_contentInsetWhenEndDrag",
        "viewContentInset ?: contentInsetWhenEndDrag ?: return 0f" in body,
    ),
    (
        "short_list_uses_translation_sign",
        "if (inStart && isInEnd()) getTranslation() >= 0f else inStart" in body,
    ),
    (
        "end_edge_uses_bottom_or_right",
        "-contentInset.bottom" in body and "-contentInset.right" in body,
    ),
    (
        "explicit_offset_call_chain_preserved",
        "top = -offsetY.toFloat()" in recycler
        and "overScrollHandler?.bounceWithContentInset(contentInset)" in recycler,
    ),
]


def final_offset(case):
    """Decision table transcribed from the verified getFinalOffset() branches."""
    start = case["top"] if case["vertical"] else case["left"]
    if case["explicit"]:
        return start
    in_start = case["in_start"]
    at_start = (
        case["translation"] >= 0 if in_start and case["in_end"] else in_start
    )
    if at_start:
        return start
    return -case["bottom"] if case["vertical"] else -case["right"]


cases = [
    ("explicit_vertical_end_edge", dict(vertical=True, explicit=True, in_start=False, in_end=True, translation=-40, top=56, left=0, bottom=0, right=0), 56),
    ("explicit_horizontal_end_edge", dict(vertical=False, explicit=True, in_start=False, in_end=True, translation=-40, top=0, left=24, bottom=0, right=0), 24),
    ("explicit_vertical_short_list_end", dict(vertical=True, explicit=True, in_start=True, in_end=True, translation=-40, top=56, left=0, bottom=0, right=0), 56),
    ("end_drag_vertical_start_edge", dict(vertical=True, explicit=False, in_start=True, in_end=False, translation=40, top=56, left=0, bottom=8, right=0), 56),
    ("end_drag_vertical_end_edge", dict(vertical=True, explicit=False, in_start=False, in_end=True, translation=-40, top=56, left=0, bottom=8, right=0), -8),
    ("end_drag_short_vertical_start_edge", dict(vertical=True, explicit=False, in_start=True, in_end=True, translation=40, top=56, left=0, bottom=8, right=0), 56),
    ("end_drag_short_vertical_end_edge", dict(vertical=True, explicit=False, in_start=True, in_end=True, translation=-40, top=56, left=0, bottom=8, right=0), -8),
    ("end_drag_short_horizontal_end_edge", dict(vertical=False, explicit=False, in_start=True, in_end=True, translation=-40, top=0, left=24, bottom=0, right=4), -4),
]

failed = 0
for name, ok in static_checks:
    print(f"STATIC_ASSERT {name}: {'PASS' if ok else 'FAIL'}")
    failed += 0 if ok else 1
for name, case, expected in cases:
    actual = final_offset(case)
    ok = actual == expected
    print(f"CASE {name}: expected={expected} actual={actual} {'PASS' if ok else 'FAIL'}")
    failed += 0 if ok else 1
print(f"RESULT {len(static_checks) + len(cases) - failed}/{len(static_checks) + len(cases)} PASS")
sys.exit(1 if failed else 0)
