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
