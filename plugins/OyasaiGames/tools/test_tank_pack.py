import hashlib
import json
import tempfile
import unittest
import zipfile
from pathlib import Path

import tank_pack as pack


def block(x, y, z, spin=False):
    return dict(group="HULL", spin=spin, block="minecraft:stone",
                m=[1, 0, 0, x, 0, 1, 0, y, 0, 0, 1, z, 0, 0, 0, 1])


class TankPackTest(unittest.TestCase):
    def test_axle_merges_opposite_wheels_only(self):
        def axis(x, z):
            return pack.bake(block(x, 0, z, True), "stone")[0]

        self.assertEqual(axis(-1, 2), axis(1, 2))
        self.assertNotEqual(axis(1, 1), axis(1, 2))
        self.assertNotEqual(axis(1, 1), pack.bake(block(1, 0, 1), "stone")[0])

    def test_rotation_and_extent(self):
        p = block(0, 0, 0)
        p["m"][:12] = [0, -2, 0, 1, 4, 0, 0, 2, 0, 0, 1, 0]
        _, (box,) = pack.bake(p, "stone")
        self.assertEqual(box["rotation"]["origin"], [8, 16, 9])
        self.assertAlmostEqual(box["rotation"]["z"], 90)
        self.assertEqual(box["from"], [4, 14, 8])
        self.assertEqual(box["to"], [12, 18, 10])

    def test_sheared_panels_preserve_center(self):
        p = block(0, 0, 0)
        p["m"][1] = 0.5
        _, boxes = pack.bake(p, "stone")
        self.assertGreater(len(boxes), 1)
        self.assertAlmostEqual(sum(b["rotation"]["origin"][0] for b in boxes) / len(boxes), 9.5)

    def test_missing_or_indirect_vanilla_assets_stay_as_original_displays(self):
        with tempfile.TemporaryDirectory() as tmp:
            with zipfile.ZipFile(Path(tmp) / "tiny.jar", "w") as jar:
                self.assertIsNone(pack.texture(jar, "minecraft:missing"))
                jar.writestr("assets/minecraft/blockstates/test.json",
                             '{"variants":{"":{"model":"minecraft:block/test"}}}')
                self.assertIsNone(pack.texture(jar, "minecraft:test"))
                jar.writestr("assets/minecraft/models/block/test.json",
                             '{"parent":"minecraft:block/cube_all","textures":{"all":"#other"}}')
                self.assertIsNone(pack.texture(jar, "minecraft:test"))
                self.assertIsNone(pack.texture(jar, "minecraft:test[axis=y]"))

    def test_zip_has_attribution_and_original_display_fallback(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            models = root / "models"
            models.mkdir()
            source = models / "sample.json"
            source.write_text(json.dumps({"parts": [block(0, 1, 0), {"item": "paper"}]}))
            credits = root / "credits.txt"
            credits.write_text("Example credit")
            jar = root / "test.jar"
            with zipfile.ZipFile(jar, "w") as z:
                z.writestr("assets/minecraft/blockstates/stone.json",
                           '{"variants":{"":{"model":"minecraft:block/stone"}}}')
                z.writestr("assets/minecraft/models/block/stone.json",
                           '{"parent":"minecraft:block/cube_all","textures":{"all":"minecraft:block/stone"}}')
            manifest = root / "index.json"
            out = root / "pack.zip"
            hashes = set()
            for _ in range(2):
                pack.write_pack(models, jar, credits, out, manifest)
                index = json.loads(manifest.read_text())
                self.assertEqual(index["sha1"], hashlib.sha1(out.read_bytes()).hexdigest())
                hashes.add(index["sha1"])
                sample = index["models"]["sample"]
                self.assertEqual(sample["extra"], [1])
                self.assertEqual(len(sample["layers"]), 1)
                self.assertEqual(sample["source"], hashlib.sha256(source.read_bytes()).hexdigest())
                with zipfile.ZipFile(out) as z:
                    self.assertEqual(z.read("CREDITS.txt"), credits.read_bytes())
                    self.assertIn("assets/oyasai_tank/items/sample/0.json", z.namelist())
                    self.assertFalse(any(n.startswith("assets/minecraft/") for n in z.namelist()))
            self.assertEqual(len(hashes), 1)

    def test_column_rotation_preserves_scaled_box_and_orients_grain(self):
        part = block(0, 0, 0)
        part["m"][0], part["m"][5], part["m"][10] = 1, 2, 3
        for axis, extent, angles in [
            # Gimbal lock: the remaining rotation is expressed around Z.
            ("x", [6, 2, 4], (0, -90, -90)),
            ("y", [2, 4, 6], (0, 0, 0)),
            ("z", [2, 6, 4], (-90, 0, 0)),
        ]:
            _, (box,) = pack.bake(part, pack.Column("bark", "end", axis, False))
            rotation = box["rotation"]
            self.assertEqual(rotation["origin"], [9, 10, 11])
            self.assertEqual([a-b for a, b in zip(box["to"], box["from"])], extent)
            self.assertEqual(tuple(rotation[k] for k in "xyz"), angles)
            for side, face in box["faces"].items():
                self.assertEqual(face["texture"], "end" if side in ("up", "down") else "bark")

    def test_column_variants_and_item_orientation(self):
        with tempfile.TemporaryDirectory() as tmp:
            with zipfile.ZipFile(Path(tmp) / "tiny.jar", "w") as z:
                z.writestr("assets/minecraft/blockstates/pillar.json", json.dumps({"variants": {
                    "axis=x": {"model": "block/lying", "x": 90, "y": 90},
                    "axis=y": {"model": "block/upright"},
                    "axis=z": {"model": "block/lying", "x": 90, "uvlock": True},
                }}))
                for name, suffix in [("upright", ""), ("lying", "_horizontal")]:
                    z.writestr(f"assets/minecraft/models/block/{name}.json", json.dumps({
                        "parent": "minecraft:block/cube_column"+suffix,
                        "textures": {"side": "bark", "end": "end"}
                    }))
                z.writestr("assets/minecraft/items/pillar.json",
                           '{"model":{"type":"minecraft:model","model":"block/upright"}}')
                column = pack.texture(z, "minecraft:pillar[axis=x]")
                self.assertEqual(column, pack.Column("bark", "end", "x", True))
                _, (box,) = pack.bake(block(0, 0, 0), column)
                self.assertEqual(box["faces"]["up"]["rotation"], 180)
                self.assertNotIn("rotation", box["faces"]["down"])
                self.assertEqual(pack.texture(z, "minecraft:pillar[axis=x]", spin=True),
                                 pack.texture(z, "minecraft:pillar[axis=y]"))
                self.assertIsNone(pack.texture(z, "minecraft:pillar[axis=z]"))
                self.assertIsNone(pack.texture(z, "minecraft:pillar[axis=x,waterlogged=false]"))

    def test_column_with_shear_keeps_separate_face_textures_in_zip(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            jar = root / "client.jar"
            with zipfile.ZipFile(jar, "w") as z:
                z.writestr("assets/minecraft/blockstates/pillar.json",
                           '{"variants":{"axis=x":{"model":"block/pillar","x":90,"y":90}}}')
                z.writestr("assets/minecraft/models/block/pillar.json",
                           '{"parent":"block/cube_column","textures":{"side":"side","end":"end"}}')
            parts = []
            for i in range(35):
                p = block(0, 0, 0)
                p["m"][1] = 0.15
                p["block"] = "minecraft:pillar[axis=x]"
                p["group"] = ("HULL", "TURRET", "BARREL")[i % 3]
                parts.append(p)
            parts.extend([{"item": "player_head"}] * 4)
            models = root / "models"
            models.mkdir()
            (models / "sample.json").write_text(json.dumps({"parts": parts}))
            credits = root / "credits.txt"
            credits.write_text("Example")
            output = root / "out.zip"
            manifest = root / "index.json"
            pack.write_pack(models, jar, credits, output, manifest)
            sample = json.loads(manifest.read_text())["models"]["sample"]
            self.assertEqual(len(sample["layers"]), 3)
            self.assertEqual(sample["extra"], [35, 36, 37, 38])
            with zipfile.ZipFile(output) as z:
                model = json.loads(z.read("assets/oyasai_tank/models/item/sample/0.json"))
                self.assertGreater(len(model["elements"]), 12)
                for element in model["elements"]:
                    for side, face in element["faces"].items():
                        key = face["texture"].removeprefix("#")
                        self.assertEqual(model["textures"][key], "end" if side in ("up", "down") else "side")
