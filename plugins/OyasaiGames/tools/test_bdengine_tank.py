"""bdengine_tank.py の分類と座標の確認。python3 test_bdengine_tank.py で実行する。"""

import math

import bdengine_tank as tool


def box(x, y, z, sx, sy, sz, block="polished_tuff"):
    m = [sx, 0, 0, x, 0, sy, 0, y, 0, 0, sz, z, 0, 0, 0, 1]
    return '{id:"minecraft:block_display",block_state:{id:"minecraft:%s"},transformation:[%s],Tags:["t"]}' % (
        block,
        ",".join("%gf" % v for v in m),
    )


def sample():
    # 前が -x の戦車: 車体 6x1.5x3、砲塔（側壁と天板）2x0.8x2、砲身 3m（x=-2.5 から前へ）、後部の細い棒（車体の一部）。
    parts = [
        box(-3, 0, -1.5, 6, 1.5, 3),
        box(-1, 1.5, -1, 2, 0.6, 2),
        box(-1, 2.1, -1, 2, 0.2, 2),
        box(-4.5, 1.8, -0.1, 3, 0.2, 0.2),
        box(2.5, 1.45, -0.05, 0.5, 0.1, 0.1),
    ]
    return "summon block_display ~ ~ ~ {Passengers:[" + ",".join(parts) + "]}"


def absolute(model, index):
    """部品の角を、砲塔・砲身を回していない車体の座標で返す。"""
    part = model["parts"][index]
    base = [0, 0, 0]
    if part["group"] != "HULL":
        base = model["pivot"]
    if part["group"] == "BARREL":
        base = [base[k] + model["gunRoot"][k] for k in range(3)]
    return tool.corners(tool.mul(tool.translate(*base), part["m"]), "block_display")


def near(a, b, tolerance=1.0e-3):
    return len(a) == len(b) and all(abs(x - y) <= tolerance for x, y in zip(a, b))


def test_given_centers():
    # 砲塔の左（元の +z 側）に高い対空機銃が付くと、広がりからの推定は片側へ寄る。
    gun = box(-0.2, 2.1, 0.9, 0.2, 1.0, 0.6)
    text = sample().replace("]}", "") + "," + gun + "]}"
    everything = {"HULL": [0, 4], "TURRET": [1, 2, 5], "BARREL": [3]}
    guessed = tool.convert(text, "-x", 6.0, everything)
    assert guessed["pivot"][0] > 0.2, guessed["pivot"]
    # 測った値を渡すと、その点が回転中心になる（前 -x は local +z、元の +z は local の +x）。
    given = tool.convert(text, "-x", 6.0, everything, pivot=(0.2, 1.4, 0.1), gun_root=(-0.8, 1.9, 0.05))
    assert near(given["pivot"], [0.1, 1.4, -0.2]), given["pivot"]
    assert near(given["gunRoot"], [-0.05, 0.5, 1.0]), given["gunRoot"]
    # 砲口は砲身の部品の先（local z=4.5）。付け根 0.8 から 3.7 m。
    assert near([given["gunLength"], given["scale"]], [3.7, 1.0]), given
    # 中心を変えても、砲塔・砲身を回していないときの全部品の位置は変わらない。
    for i in range(len(given["parts"])):
        for a, b in zip(absolute(guessed, i), absolute(given, i)):
            assert near(a, b), (i, a, b)
    # 縮尺 2 倍では、渡した中心も一緒に 2 倍になる。
    twice = tool.convert(text, "-x", 12.0, everything, pivot=(0.2, 1.4, 0.1), gun_root=(-0.8, 1.9, 0.05))
    assert near(twice["pivot"], [0.2, 2.8, -0.4]), twice["pivot"]
    assert near([twice["gunLength"]], [7.4]), twice["gunLength"]


def test_measured_from_groups():
    # 砲身の先が太く、形からは砲身と見なされない部品でも、番号で渡せば車体の長さに入らず砲口になる。
    text = sample().replace("]}", "") + "," + box(-5.5, 1.5, -0.4, 1.0, 0.8, 0.8) + "]}"
    everything = {"HULL": [0, 4], "TURRET": [1, 2], "BARREL": [3, 5]}
    model = tool.convert(text, "-x", 6.0, everything, pivot=(0, 1.5, 0), gun_root=(-1.0, 1.9, 0))
    assert near([model["scale"], model["gunLength"]], [1.0, 4.5]), model
    try:
        tool.convert(text, "-x", 6.0, {"HULL": range(6)}, pivot=(0, 1.5, 0))
    except SystemExit:
        pass
    else:
        raise AssertionError("砲塔と砲身の部品が無いのに通った")


def test_tilt_and_coax():
    # 付け根 (-1, 1.9, 0) から 30 度上を向いた砲身を、水平へ戻す。
    c, s = math.cos(math.radians(30)), math.sin(math.radians(30))
    m = [-3 * c, -0.2 * s, 0, -1 + 0.1 * s, 3 * s, -0.2 * c, 0, 1.9 + 0.1 * c, 0, 0, 0.2, -0.1, 0, 0, 0, 1]
    tilted = '{id:"minecraft:block_display",block_state:{id:"minecraft:stone"},transformation:[%s]}' % ",".join("%.9ff" % v for v in m)
    text = "summon block_display ~ ~ ~ {Passengers:[" + ",".join(
        [box(-3, 0, -1.5, 6, 1.5, 3), box(-1, 1.5, -1, 2, 0.6, 2), box(-1, 2.1, -1, 2, 0.2, 2), tilted]
    ) + "]}"
    everything = {"HULL": [0], "TURRET": [1, 2], "BARREL": [3]}
    model = tool.convert(text, "-x", 6.0, everything, pivot=(0, 1.5, 0), gun_root=(-1, 1.9, 0), gun_tilt=30, coax=(-1.5, 1.8, 0.4))
    lo, hi = tool.bounds(tool.corners(model["parts"][3]["m"], "block_display"))
    assert near(lo + hi, [-0.1, -0.1, 0.0, 0.1, 0.1, 3.0]), (lo, hi)
    assert near([model["gunLength"]], [3.0]), model["gunLength"]
    # 元の +z は local の +x（左）。x は砲身の付け根から、y・z は砲塔の回転中心から。
    assert near(model["coaxRoot"], [0.4, 0.3, 1.5]), model["coaxRoot"]
    try:
        tool.convert(text, "-x", 6.0, everything, pivot=(0, 1.5, 0), gun_tilt=30)
    except SystemExit:
        pass
    else:
        raise AssertionError("付け根なしの --gun-tilt が通った")


def main():
    test_given_centers()
    test_measured_from_groups()
    test_tilt_and_coax()
    model = tool.convert(sample(), "-x", 6.0)
    groups = [p["group"] for p in model["parts"]]
    assert groups == ["HULL", "TURRET", "TURRET", "BARREL", "HULL"], groups
    assert model["scale"] == 1.0, model["scale"]
    # 砲塔の回転中心は車体の上面（y=1.5）の中央、砲身は付け根から 3m。
    assert [round(v, 2) for v in model["pivot"]] == [0.0, 1.5, 0.0], model["pivot"]
    assert round(model["gunLength"], 2) == 3.0, model["gunLength"]
    assert round(model["gunRoot"][2], 2) == 1.5, model["gunRoot"]
    # 番号での上書き: 後部の細い棒（4 番）を砲塔にする。
    forced = tool.convert(sample(), "-x", 6.0, {"TURRET": [4]})
    assert forced["parts"][4]["group"] == "TURRET"
    # 縮尺: 全長 12m を指定すると 2 倍。
    assert tool.convert(sample(), "-x", 12.0)["scale"] == 2.0
    print("ok")


if __name__ == "__main__":
    main()
