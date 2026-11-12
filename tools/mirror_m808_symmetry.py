#!/usr/bin/env python3
"""Mirror one hull side's UV islands onto the other for mirror-symmetric m808 parts.

The m808 geometry is exactly symmetric: every cube on one side of the hull has a
twin whose origin/size/rotation/pivot are the X-mirror of it. Because the UV atlas
is repacked per face (no mirroring encoded in `uv_size`), each side gets *its own*
UV islands, so painting one side leaves the other one stale.

This tool collects every cube of the requested bone group
(`--bone`, glob patterns accepted), pairs them up by that mirror relation, and
copies the painted side's islands onto the untouched side, flipped horizontally so
the result is a true mirror image of the painted side.

Why a horizontal flip and only that
-----------------------------------
For every face of a cube the atlas follows the usual convention: the face's uv
rect origin is its top-left corner *seen from outside*, u grows to the screen
right, v grows downwards. Mirroring the hull (x -> -x) maps a point on the +X
twin's face to the same point on the -X twin's face with screen-x reversed, so
    dst(s, t) = src(1 - s, t)
i.e. flip along u, never along v. That holds for all six faces (north/south,
east/west, up/down) and it is independent of whether a face uses a negative
`uv_size` (up/down do), because the flip is applied inside the rect.

The dressboard assembly lives in a single bone, the hanger assembly is split over
`hangerL`/`hangerR`/`hangerL1`/`hangerR1`; pairing is therefore done across the
whole matched bone group, not per bone.

Usage
-----
    python tools/mirror_m808_symmetry.py                          # dressboard
    python tools/mirror_m808_symmetry.py --bone "hanger*"         # whole hanger
    python tools/mirror_m808_symmetry.py --bone "hanger*" --dry-run
    python tools/mirror_m808_symmetry.py --bone "hanger*" --from minus
    python tools/mirror_m808_symmetry.py --bone "hanger*" --mode copy

`minus` = the model's -X side, `plus` = its +X side. `auto` (the default) picks
the side whose islands carry more spatial detail, i.e. the one already painted.
"""
from __future__ import annotations

import argparse
import fnmatch
import json
import shutil
from collections import defaultdict
from pathlib import Path

import numpy as np
from PIL import Image

GEO = Path("src/main/resources/packs/default_vehicle/assets/default_vehicle/geo/m808.geo.json")
TEX = Path("src/main/resources/packs/default_vehicle/assets/default_vehicle/textures/entity/m808.png")

FACES = ("north", "south", "east", "west", "up", "down")
# Mirroring the hull swaps which side of a cube faces the viewer.
OPPOSITE_FACE = {"east": "west", "west": "east", "north": "north",
                 "south": "south", "up": "up", "down": "down"}


class Entry:
    """One cube plus where it came from, so reports can name it."""

    __slots__ = ("bone", "index", "cube")

    def __init__(self, bone, index, cube):
        self.bone = bone
        self.index = index
        self.cube = cube

    @property
    def label(self):
        return f"{self.bone}[{self.index}]"

    def __repr__(self):
        return f"<{self.label}>"


def cube_key(cube):
    return (
        tuple(round(float(v), 4) for v in cube["origin"]),
        tuple(round(float(v), 4) for v in cube["size"]),
        tuple(round(float(v), 4) for v in cube.get("rotation", [0, 0, 0])),
        tuple(round(float(v), 4) for v in cube.get("pivot", [0, 0, 0])),
    )


def mirrored_key(cube):
    ox, oy, oz = (float(v) for v in cube["origin"])
    sx, sy, sz = (float(v) for v in cube["size"])
    rx, ry, rz = (float(v) for v in cube.get("rotation", [0, 0, 0]))
    px, py, pz = (float(v) for v in cube.get("pivot", [0, 0, 0]))
    # x -> -x is M R M with M = diag(-1, 1, 1): keeps the X angle, negates Y and Z.
    return (
        tuple(round(v, 4) for v in (-(ox + sx), oy, oz)),
        tuple(round(v, 4) for v in (sx, sy, sz)),
        tuple(round(v, 4) for v in (rx, -ry, -rz)),
        tuple(round(v, 4) for v in (-px, py, pz)),
    )


def rect_block(img, uv):
    """Pixels of a face rect as an (nv, nu, C) block indexed by (t, s)."""
    u0, v0 = uv["uv"]
    du, dv = uv["uv_size"]
    nu, nv = max(int(round(abs(du))), 1), max(int(round(abs(dv))), 1)
    # index i grows with s (and with t for j); negative uv_size just walks backwards.
    xs = u0 + np.arange(nu) if du > 0 else u0 - 1 - np.arange(nu)
    ys = v0 + np.arange(nv) if dv > 0 else v0 - 1 - np.arange(nv)
    return img[np.ix_(ys, xs)].copy(), ys, xs


def spatial_detail(block):
    """Mean per-channel std across the face, i.e. how far the island is from flat colour."""
    if block.shape[0] * block.shape[1] <= 1:
        return 0.0
    return float(np.mean(block.reshape(-1, block.shape[2]).std(axis=0)))


def collect(geo, patterns):
    bones = geo["minecraft:geometry"][0]["bones"]
    matched = []
    for bone in bones:
        name = bone["name"]
        if not any(fnmatch.fnmatch(name, p) for p in patterns):
            continue
        rot = bone.get("rotation")
        if rot and any(abs(float(v)) > 1e-6 for v in rot):
            print(f"  ! bone {name} is rotated ({rot}); cube coords are not model-space, pairing may be off")
        matched.append(name)
        for i, cube in enumerate(bone.get("cubes", [])):
            yield Entry(name, i, cube)
    print(f"  bones: {', '.join(matched) if matched else '(none)'}")


def pair(entries):
    plus = [e for e in entries if e.cube["origin"][0] >= 0]
    minus = [e for e in entries if e.cube["origin"][0] + e.cube["size"][0] <= 0]
    straddling = [e.label for e in entries if e not in plus and e not in minus]

    pool = defaultdict(list)
    for e in minus:
        pool[cube_key(e.cube)].append(e)

    pairs, unpaired = [], []
    for e in plus:
        key = mirrored_key(e.cube)
        if pool.get(key):
            pairs.append((e, pool[key].pop(0)))
        else:
            unpaired.append(e)
    leftover = [e for group in pool.values() for e in group]
    return pairs, unpaired, leftover, straddling


def main() -> int:
    ap = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    ap.add_argument("--geo", type=Path, default=GEO)
    ap.add_argument("--texture", type=Path, default=TEX)
    ap.add_argument("--bone", action="append", default=None, metavar="PATTERN",
                    help="bone name or glob; repeatable (default: dressboard)")
    ap.add_argument("--from", dest="src_side", choices=["auto", "plus", "minus"], default="auto",
                    help="which hull side already holds the painted detail (default: auto)")
    ap.add_argument("--mode", choices=["flip", "copy"], default="flip",
                    help="flip = true mirror image (default); copy = identical pixels, no flip")
    ap.add_argument("--dry-run", action="store_true", help="only report what would change")
    ap.add_argument("--no-backup", action="store_true", help="do not write the backup copy into tools/")
    args = ap.parse_args()

    patterns = args.bone or ["dressboard"]
    geo = json.loads(args.geo.read_text(encoding="utf-8"))
    entries = list(collect(geo, patterns))
    if not entries:
        print(f"no cubes matched {patterns}")
        return 1

    pairs, unpaired, leftover, straddling = pair(entries)
    print(f"{len(entries)} cube(s) -> {len(pairs)} mirror pairs")
    if straddling:
        print(f"  ! {len(straddling)} cube(s) straddle x=0, skipped: {straddling}")
    if unpaired:
        print(f"  ! {len(unpaired)} +X cube(s) without a -X twin, skipped: {[e.label for e in unpaired]}")
    if leftover:
        print(f"  ! {len(leftover)} -X cube(s) without a +X twin, skipped: {[e.label for e in leftover]}")

    img = np.array(Image.open(args.texture).convert("RGBA"))

    # Which side is painted? More spatial detail on its islands.
    detail = {"plus": 0.0, "minus": 0.0}
    for p, m in pairs:
        for face in FACES:
            uv = p.cube["uv"].get(face)
            if uv:
                detail["plus"] += spatial_detail(rect_block(img, uv)[0])
            uv = m.cube["uv"].get(OPPOSITE_FACE[face])
            if uv:
                detail["minus"] += spatial_detail(rect_block(img, uv)[0])
    src_side = args.src_side
    if src_side == "auto":
        src_side = "minus" if detail["minus"] >= detail["plus"] else "plus"
    print(f"  detail  +X={detail['plus']:.1f}  -X={detail['minus']:.1f} -> painted side = {src_side}")
    dst_side = "plus" if src_side == "minus" else "minus"
    print(f"  copying {src_side} -> {dst_side} ({'horizontal flip' if args.mode == 'flip' else 'straight copy'})")

    out = img.copy()
    written = 0
    skipped = []
    for p, m in pairs:
        src, dst = (m, p) if src_side == "minus" else (p, m)
        for face in FACES:
            src_uv = src.cube["uv"].get(OPPOSITE_FACE[face])
            dst_uv = dst.cube["uv"].get(face)
            if not src_uv or not dst_uv:
                continue
            src_block, _, _ = rect_block(img, src_uv)
            _, ys, xs = rect_block(img, dst_uv)
            if src_block.shape[:2] != (len(ys), len(xs)):
                skipped.append((src.label, dst.label, face, src_block.shape, (len(ys), len(xs))))
                continue
            # The mirror: dst(s, t) = src(1 - s, t)  ->  flip along u.
            out[np.ix_(ys, xs)] = src_block[:, ::-1] if args.mode == "flip" else src_block
            written += 1

    print(f"  wrote {written} face rects")
    if skipped:
        print(f"  ! {len(skipped)} face(s) skipped on size mismatch: {skipped[:5]}")
    changed = int((out != img).any(axis=2).sum())
    print(f"  changed pixels: {changed}")

    if args.dry_run:
        print("dry run, nothing written")
        return 0

    if not args.no_backup:
        # Kept outside the resource pack so the backup does not ship inside the jar.
        tag = "".join(ch for ch in patterns[0] if ch.isalnum() or ch in "_-") or "bones"
        bak = Path("tools") / f"m808_before_{tag}_mirror.png"
        if bak.parent != Path("."):
            bak.parent.mkdir(parents=True, exist_ok=True)
        shutil.copy2(args.texture, bak)
        print(f"  backup: {bak}")

    Image.fromarray(out, mode="RGBA").save(args.texture)
    print(f"  saved {args.texture}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
