#!/usr/bin/env python3
"""Generates ui-kit/.../kit/Lucide.kt from Lucide's SVG files (ISC licence, docs/icons).

    npm pack lucide-static && tar xzf lucide-static-*.tgz
    python3 scripts/lucide-icons.py package/icons

To add an icon, add its Lucide name below and run it again. A * marks an icon
mirrored in right-to-left layouts, a + one that is filled.
"""
import re
import sys
import xml.etree.ElementTree as ET
from pathlib import Path

ICONS = """
activity arrow-down arrow-left* arrow-up arrow-up-down audio-lines chart-no-axes-column check chevron-down
chevron-right* chevron-up chevrons-up-down circle-alert circle-arrow-down circle-check cloud-off compass copy dices disc-3
download ellipsis-vertical eye eye-off grip-vertical headphones history info list* list-music* list-plus* list-start*
lock log-out* mic-vocal minus monitor-smartphone palette pause+ play+ radio refresh-cw repeat repeat-1 search search-x server settings share-2
shuffle skip-back+ skip-forward+ smartphone speaker star star+ star-half+ tags trash-2 trending-up* user users
volume-2 x
""".split()

OUT = Path(__file__).parent.parent / "ui-kit/src/main/kotlin/ovh/battistella/sillon/ui/kit/Lucide.kt"


def number(value):
    return f"{float(value):g}"


def path_of(node):
    tag = node.tag.split("}")[-1]
    a = node.attrib
    n = lambda key, default=0: float(a.get(key, default))
    if tag == "path":
        return a["d"]
    if tag == "line":
        return f"M{a['x1']} {a['y1']}L{a['x2']} {a['y2']}"
    if tag in ("polyline", "polygon"):
        points = re.findall(r"-?[\d.]+", a["points"])
        pairs = [f"{x} {y}" for x, y in zip(points[::2], points[1::2])]
        return "M" + "L".join(pairs) + ("Z" if tag == "polygon" else "")
    if tag in ("circle", "ellipse"):
        rx, ry = (n("r"), n("r")) if tag == "circle" else (n("rx"), n("ry"))
        r, d = f"{number(rx)} {number(ry)}", number(2 * rx)
        return f"M{number(n('cx') - rx)} {number(n('cy'))}a{r} 0 1 0 {d} 0a{r} 0 1 0 -{d} 0Z"
    if tag == "rect":
        x, y, w, h = n("x"), n("y"), n("width"), n("height")
        r = n("rx", a.get("ry", 0))
        arc = lambda dx, dy: f"a{number(r)} {number(r)} 0 0 1 {number(dx)} {number(dy)}" if r else ""
        return (
            f"M{number(x + r)} {number(y)}h{number(w - 2 * r)}{arc(r, r)}v{number(h - 2 * r)}{arc(-r, r)}"
            f"h{number(2 * r - w)}{arc(-r, -r)}v{number(2 * r - h)}{arc(r, -r)}Z"
        )
    raise SystemExit(f"unsupported element <{tag}>")


def main(folder):
    lines = []
    for entry in ICONS:
        name = entry.rstrip("*+")
        filled = entry.endswith("+")
        kotlin = "".join(part.capitalize() for part in name.split("-"))
        if filled and name == "star":
            kotlin += "Filled"
        svg = ET.parse(Path(folder) / f"{name}.svg").getroot()
        paths = ", ".join(f'"{path_of(node)}"' for node in svg)
        flags = (", mirrored = true" if entry.endswith("*") else "") + (", filled = true" if filled else "")
        lines.append(f'    val {kotlin}: ImageVector by lucide("{name}", {paths}{flags})')
    OUT.write_text(HEADER + "\n".join(lines) + "\n}\n" + FOOTER)


HEADER = """package ovh.battistella.sillon.ui.kit

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.addPathNodes
import androidx.compose.ui.unit.dp

/** The icons of shadcn/ui: 24 units wide, drawn with a 2-unit round stroke, 20 dp unless sized. */
@Suppress("MaxLineLength")
object Lucide {
"""

FOOTER = """
private fun lucide(name: String, vararg paths: String, mirrored: Boolean = false, filled: Boolean = false): Lazy<ImageVector> = lazy {
    val ink = SolidColor(Color.Black)
    ImageVector.Builder(name, 20.dp, 20.dp, 24f, 24f, autoMirror = mirrored).apply {
        paths.forEach {
            addPath(
                addPathNodes(it),
                fill = if (filled) ink else null,
                stroke = ink,
                strokeLineWidth = 2f,
                strokeLineCap = StrokeCap.Round,
                strokeLineJoin = StrokeJoin.Round,
            )
        }
    }.build()
}
"""

if __name__ == "__main__":
    main(sys.argv[1])
