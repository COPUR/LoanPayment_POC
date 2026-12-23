#!/usr/bin/env python3
"""Compute unfiltered JaCoCo LINE coverage and render/verify .github/badges/coverage.svg."""
from __future__ import annotations

import argparse
import pathlib
import re
import sys
import xml.etree.ElementTree as ET

def discover_modules(repo: pathlib.Path) -> tuple[str, ...]:
    return tuple(
        sorted(
            d.name
            for d in repo.iterdir()
            if d.is_dir() and d.name != "loan-management-system" and (d / "build.gradle").is_file()
        )
    )


def measure_jacoco(repo: pathlib.Path, minimum: float) -> tuple[float, list[tuple[str, int, int, float]]]:
    rows: list[tuple[str, int, int, float]] = []
    tot_cov = tot_miss = 0
    for module in discover_modules(repo):
        xml_path = repo / module / "build" / "reports" / "jacoco" / "test" / "jacocoTestReport.xml"
        if not xml_path.is_file():
            raise FileNotFoundError(f"Missing JaCoCo XML: {xml_path}")
        root = ET.parse(xml_path).getroot()
        line_counter = next((c for c in root.findall("counter") if c.attrib.get("type") == "LINE"), None)
        if line_counter is None:
            raise ValueError(f"No LINE counter in {xml_path}")
        cov = int(line_counter.attrib["covered"])
        miss = int(line_counter.attrib["missed"])
        ratio = cov / (cov + miss)
        rows.append((module, cov, miss, ratio))
        tot_cov += cov
        tot_miss += miss
        if ratio < minimum:
            raise ValueError(f"Module {module} LINE coverage {ratio:.4f} < {minimum:.2f}")
    bundle_ratio = tot_cov / (tot_cov + tot_miss)
    if bundle_ratio < minimum:
        raise ValueError(f"Bundle LINE coverage {bundle_ratio:.4f} < {minimum:.2f}")
    return bundle_ratio * 100.0, rows


def render_svg(pct_text: str, ratio: float) -> str:
    color = "#4c1" if ratio >= 90.0 else ("#97ca00" if ratio >= 85.0 else "#e05d44")
    return f"""<svg xmlns="http://www.w3.org/2000/svg" width="136" height="20" role="img" aria-label="coverage: {pct_text}">
  <title>coverage: {pct_text}</title>
  <linearGradient id="s" x2="0" y2="100%">
    <stop offset="0" stop-color="#bbb" stop-opacity=".1"/>
    <stop offset="1" stop-opacity=".1"/>
  </linearGradient>
  <clipPath id="r">
    <rect width="136" height="20" rx="3" fill="#fff"/>
  </clipPath>
  <g clip-path="url(#r)">
    <rect width="68" height="20" fill="#555"/>
    <rect x="68" width="68" height="20" fill="{color}"/>
    <rect width="136" height="20" fill="url(#s)"/>
  </g>
  <g fill="#fff" text-anchor="middle" font-family="Verdana,Geneva,DejaVu Sans,sans-serif" text-rendering="geometricPrecision" font-size="110">
    <text x="350" y="140" transform="scale(.1)" fill="#fff" textLength="540">coverage</text>
    <text x="1010" y="140" transform="scale(.1)" fill="#fff" textLength="520">{pct_text}</text>
  </g>
</svg>
"""


def main() -> int:
    parser = argparse.ArgumentParser()
    parser.add_argument("--repo", default=".")
    parser.add_argument("--badge", default=".github/badges/coverage.svg")
    parser.add_argument("--minimum", type=float, default=0.85)
    mode = parser.add_mutually_exclusive_group(required=True)
    mode.add_argument("--write", action="store_true")
    mode.add_argument("--check", action="store_true")
    args = parser.parse_args()

    repo = pathlib.Path(args.repo).resolve()
    badge_path = repo / args.badge

    try:
        pct, rows = measure_jacoco(repo, args.minimum)
    except Exception as exc:
        print(f"ERROR: {exc}", file=sys.stderr)
        return 1

    for mod, cov, miss, ratio in rows:
        print(f"{mod}: LINE {cov}/{cov + miss} ({ratio * 100:.2f}%)")
    pct_text = f"{pct:.2f}%"
    tot_cov = sum(r[1] for r in rows)
    tot_all = sum(r[1] + r[2] for r in rows)
    print(f"BUNDLE-WIDE: LINE {tot_cov}/{tot_all} ({pct_text})")

    if args.write:
        badge_path.parent.mkdir(parents=True, exist_ok=True)
        badge_path.write_text(render_svg(pct_text, pct), encoding="utf-8")
        print(f"Updated badge: {badge_path}")
        return 0

    if not badge_path.is_file():
        print(f"ERROR: missing coverage badge at {badge_path}", file=sys.stderr)
        return 1
    current_svg = badge_path.read_text(encoding="utf-8")
    match = re.search(r"(\d+\.\d+)%", current_svg)
    if not match:
        print(f"ERROR: coverage badge missing percentage: {badge_path}", file=sys.stderr)
        return 1
    badge_pct = float(match.group(1))
    if abs(badge_pct - pct) > 0.05:
        print(f"ERROR: badge {badge_pct:.2f}% drifted from measured {pct:.2f}%", file=sys.stderr)
        return 1
    print(f"Coverage badge verified: {badge_pct:.2f}% matches measured {pct:.2f}%")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
