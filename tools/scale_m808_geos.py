#!/usr/bin/env python3
"""One-off: bake the m808's 0.75 animation scale into its three geo models.

The chassis animation used to shrink the whole tank by 0.75 (`root.scale` in
m808.animation.json). This script scales every position-like value in the three models by the same
0.75 so the models have the correct proportions WITHOUT the animation:

  - bone pivot
  - cube origin / size / pivot / inflate
  - visible_bounds_width / visible_bounds_height / visible_bounds_offset

Rotation angles (degrees), UVs, texture sizes, names/parents and `mirror` are untouched. Run from the
repo root; it rewrites the files in place (a backup is made separately before running).
"""
import json
import sys
from pathlib import Path

SCALE = 0.75

FILES = [
    "src/main/resources/packs/default_vehicle/assets/default_vehicle/geo/m808.geo.json",
    "src/main/resources/packs/default_vehicle/assets/default_vehicle/geo/appearance/m808_turret.json",
    "src/main/resources/packs/default_vehicle/assets/default_vehicle/geo/appearance/m808_cannon.json",
]


def num(value):
    return round(float(value) * SCALE, 6)


def vec(value):
    return [num(x) for x in value]


def scale_inflate(value):
    if isinstance(value, list):
        return vec(value)
    return num(value)


def scale_bone(bone):
    if "pivot" in bone:
        bone["pivot"] = vec(bone["pivot"])
    # locators: a dict of name -> [x, y, z] in Bedrock models (none in these files, kept generic)
    locators = bone.get("locators")
    if isinstance(locators, dict):
        bone["locators"] = {name: vec(pos) for name, pos in locators.items()}
    for cube in bone.get("cubes", []):
        for key in ("origin", "size", "pivot"):
            if key in cube:
                cube[key] = vec(cube[key])
        if "inflate" in cube:
            cube["inflate"] = scale_inflate(cube["inflate"])


def scale_model(path):
    data = json.loads(Path(path).read_text(encoding="utf-8"))
    for geometry in data.get("minecraft:geometry", []):
        desc = geometry.get("description", {})
        for key in ("visible_bounds_width", "visible_bounds_height"):
            if key in desc:
                desc[key] = num(desc[key])
        if "visible_bounds_offset" in desc:
            desc["visible_bounds_offset"] = vec(desc["visible_bounds_offset"])
        for bone in geometry.get("bones", []):
            scale_bone(bone)
    Path(path).write_text(json.dumps(data, indent="\t", ensure_ascii=False) + "\n", encoding="utf-8")
    print("scaled", path)


def main():
    for path in FILES:
        if not Path(path).is_file():
            print("missing:", path, file=sys.stderr)
            return 1
        scale_model(path)
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
