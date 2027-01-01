"""Bake the private tank-models directory into a 26.3 Java resource pack and sidecar.

Only vanilla texture identifiers are referenced. Never include game assets or input files.
"""
import argparse
import hashlib
import itertools
import json
import math
import re
import zipfile
from pathlib import Path
from typing import NamedTuple

FACES = ("east", "west", "up", "down", "south", "north")
SCALE = 8.0


def dot(a, b):
    return sum(x * y for x, y in zip(a, b))


def cross(a, b):
    return [a[1]*b[2]-a[2]*b[1], a[2]*b[0]-a[0]*b[2], a[0]*b[1]-a[1]*b[0]]


def unit(v):
    return [x / math.hypot(*v) for x in v]


def angles(basis):
    """Minecraft EulerXYZRotation uses Rz Ry Rx, in degrees."""
    x, y, z = basis
    h = math.hypot(x[0], x[1])
    pitch = math.atan2(-x[2], h)
    if h < 1e-7:
        return (0, math.degrees(pitch), math.degrees(math.atan2(-y[0], y[1])))
    return tuple(map(math.degrees, (math.atan2(y[2], z[2]), pitch, math.atan2(x[1], x[0]))))


def boxes(columns, center):
    """Approximate a sheared block by thin strips. Orthogonal boxes need one element."""
    # Keep original axes for texture orientation. Choose a basis which minimizes subdivision.
    candidates = []
    for i, j, k in itertools.permutations(range(3)):
        basis = [None] * 3
        basis[i] = unit(columns[i])
        basis[k] = unit(cross(columns[i], columns[j]))
        if dot(basis[k], columns[k]) < 0:
            basis[k] = [-v for v in basis[k]]
        basis[j] = unit(cross(basis[k], basis[i]))
        if dot(basis[j], columns[j]) < 0:
            basis[j] = [-v for v in basis[j]]
        sizes = [dot(c, b) for c, b in zip(columns, basis)]
        offsets = [math.sqrt(max(0, dot(c, c) - s*s)) for c, s in zip(columns, sizes)]
        steps = [max(1, math.ceil(t / 0.035)) for t in offsets]
        candidates.append((math.prod(steps), sum(offsets), basis, sizes, steps))
        if sum(offsets) < 0.0001:
            break
    count, _, basis, sizes, steps = min(candidates, key=lambda c: c[:2])
    if count > 128:
        raise ValueError("excessive shear")
    rot = angles(basis)
    for indices in itertools.product(*(range(n) for n in steps)):
        pos = [center[d] + sum(((i + 0.5)/n - 0.5)*c[d] for i, n, c in zip(indices, steps, columns)) for d in range(3)]
        yield pos, [s/n for s, n in zip(sizes, steps)], rot


class Column(NamedTuple):
    side: str
    end: str
    axis: str
    flip_top: bool


def texture(jar, block, spin=False):
    """Resolve only known full cubes. Other states and items keep their original display."""
    match = re.fullmatch(r"minecraft:([a-z0-9_]+)(?:\[axis=([xyz])\])?", block)
    if not match:
        return None
    name, axis = match.groups()
    try:
        if axis and spin:
            # TankVisuals renders spinning blocks as items.
            # The item uses its own unrotated model, independent of the block state.
            item = json.loads(jar.read(f"assets/minecraft/items/{name}.json"))["model"]
            if item.get("type") != "minecraft:model":
                return None
            return cube_texture(jar, item["model"], "y")
        state = json.loads(jar.read(f"assets/minecraft/blockstates/{name}.json"))
        variant = state.get("variants", {}).get(f"axis={axis}" if axis else "")
        if not isinstance(variant, dict):
            return None
        rotation = {"x": {"x": 90, "y": 90}, "z": {"x": 90}}.get(axis, {})
        if variant != {"model": variant["model"], **rotation}:
            return None
        return cube_texture(jar, variant["model"], axis)
    except KeyError:
        # An unavailable blockstate, model or texture key must not drop the entire fleet.
        return None


def cube_texture(jar, path, axis):
    path = path.removeprefix("minecraft:")
    model = json.loads(jar.read(f"assets/minecraft/models/{path}.json"))
    parent = model.get("parent", "").removeprefix("minecraft:")
    if "elements" in model:
        return None
    if not axis and parent == "block/cube_all":
        value = model["textures"]["all"]
        return None if value.startswith("#") else value
    if axis and parent in ("block/cube_column", "block/cube_column_horizontal"):
        side, end = model["textures"]["side"], model["textures"]["end"]
        if not side.startswith("#") and not end.startswith("#"):
            return Column(side, end, axis, parent == "block/cube_column_horizontal")
    return None


def bake(part, tex):
    m = part["m"]
    if len(m) != 16 or not all(math.isfinite(x) for x in m) or m[12:] != [0, 0, 0, 1]:
        raise ValueError("invalid affine matrix")
    center = [m[d+3]+sum(m[d:d+3])/2 for d in (0, 4, 8)]
    columns = [m[i:12:4] for i in range(3)]
    if dot(cross(*columns[:2]), columns[2]) <= 0:
        raise ValueError("reflected or degenerate block")
    axis = None
    if part.get("spin"):
        # All wheels rotate around X at the same rate. Left and right on one axle share a model.
        axis = (0, round(center[1], 4), round(center[2], 4))
        center = [v - a for v, a in zip(center, axis)]
        # The original spinning block already uses the item display renderer's Y half-turn.
        for i in (0, 2):
            columns[i] = [-v for v in columns[i]]
    if isinstance(tex, Column):
        # Rotate the cube about its center before the source transform. This turns
        # both end faces AND the side grain, including for non-uniformly scaled parts.
        x, y, z = columns
        if tex.axis == "x":  # blockstate x=90, y=90
            columns = [z, x, y]
        elif tex.axis == "z":  # blockstate x=90
            columns = [x, [-v for v in z], y]
    side_tex = tex.side if isinstance(tex, Column) else tex
    faces = {side: {"texture": side_tex, "uv": [0, 0, 16, 16]} for side in FACES}
    if isinstance(tex, Column):
        for side in ("up", "down"):
            faces[side]["texture"] = tex.end
        if tex.flip_top:
            faces["up"]["rotation"] = 180
    elements = []
    for pos, size, rot in boxes(columns, center):
        origin = [round(8 + c*16/SCALE, 6) for c in pos]
        lo, hi = ([round(c + sign*s*8/SCALE, 6) for c, s in zip(origin, size)] for sign in (-1, 1))
        if min(lo) < -16 or max(hi) > 32:
            raise ValueError("outside cuboid coordinate range")
        elements.append({"from": lo, "to": hi, "faces": faces,
                         "rotation": dict(origin=origin, **dict(zip("xyz", rot)))})
    return (part["group"], axis), elements


def write_pack(models, client, credits, output, manifest):
    index = {}
    cache = {}
    with zipfile.ZipFile(client) as jar, zipfile.ZipFile(output, "w") as out:
        def write(name, obj):
            data = obj if isinstance(obj, bytes) else json.dumps(obj, separators=(",", ":"), allow_nan=False).encode()
            out.writestr(zipfile.ZipInfo(name), data, compress_type=zipfile.ZIP_DEFLATED)

        write("pack.mcmeta", {"pack": {"description": "Tank models", "min_format": [97, 1], "max_format": [97, 1]}})
        write("CREDITS.txt", credits.read_bytes())
        for path in sorted(models.glob("*.json")):
            key = path.stem
            if not re.fullmatch("[a-z0-9_-]+", key):
                raise ValueError(f"invalid model key: {key}")
            raw = path.read_bytes()
            groups, extra = {}, []
            for i, p in enumerate(json.loads(raw)["parts"]):
                block = p.get("block", "")
                material_key = (block, bool(p.get("spin")))
                if material_key not in cache:
                    cache[material_key] = texture(jar, *material_key)
                if not cache[material_key]:
                    extra.append(i)
                    continue
                try:
                    group, elements = bake(p, cache[material_key])
                except (ValueError, ZeroDivisionError):
                    extra.append(i)
                    continue
                groups.setdefault(group, []).extend(elements)
            layers = []
            for (group, axis), elements in groups.items():
                name = f"{key}/{len(layers)}"
                textures = {}
                for element in elements:
                    # Shear strips share the input faces, so create new face dictionaries.
                    element["faces"] = {
                        side: {**face, "texture": "#" + textures.setdefault(face["texture"], "t"+str(len(textures)))}
                        for side, face in element["faces"].items()
                    }
                write(f"assets/oyasai_tank/items/{name}.json",
                      {"model": {"type": "minecraft:model", "model": "oyasai_tank:item/"+name}})
                write(f"assets/oyasai_tank/models/item/{name}.json",
                      {"textures": {"particle": "#t0", **{v: k for k, v in textures.items()}}, "elements": elements})
                layers.append({"group": group, "axis": axis, "scale": SCALE})
            if layers:
                index[key] = {"source": hashlib.sha256(raw).hexdigest(), "layers": layers, "extra": extra}
            print(f"{key}: {len(layers)} models + {len(extra)} original displays")
    sha1 = hashlib.sha1(output.read_bytes()).hexdigest()
    manifest.write_text(json.dumps({"sha1": sha1, "models": index}), encoding="utf-8")
    print("SHA-1", sha1)


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("models", type=Path, help="tank-models directory")
    parser.add_argument("--client", type=Path, required=True, help="local 26.3 client JAR")
    parser.add_argument("--credits", type=Path, required=True, help="UTF-8 author and license list")
    parser.add_argument("--output", type=Path, default=Path("tank-pack.zip"))
    parser.add_argument("--manifest", type=Path, default=Path("tank-pack.json"))
    args = parser.parse_args()
    if not args.credits.read_text(encoding="utf-8").strip() or not list(args.models.glob("*.json")):
        parser.error("model files and a non-empty credits file are required")
    write_pack(args.models, args.client, args.credits, args.output, args.manifest)
