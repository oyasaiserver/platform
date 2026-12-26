
def balances(player: Player) -> dict[str, int]:
    rows = MAIN.query(
        "OyasaiEconomy/economy.db",
        f"SELECT currency, balance FROM accounts WHERE name = '{player.name}'",
    )
    return {row["currency"]: row["balance"] for row in rows}


def yen(*players: Player) -> list[int]:
    return [balances(player)["yen"] for player in players]


def items(player: Player, item: str) -> int:
    # Clearing none counts them instead.
    found = re.search(r"\d+", MAIN.run(f"minecraft:clear {player.name} {item} 0"))
    return int(found.group()) if found else 0


def vote(username: str, token: str = VOTE_TOKEN) -> str:
    """Votes like a server list does, and returns the response."""
    # The signature covers a challenge that the server sends first, so this has
    # to be a conversation.
    script = f"""
import base64, hashlib, hmac, json, socket, struct
with socket.create_connection(("127.0.0.1", 8192), timeout=10) as connection:
    stream = connection.makefile("rwb")
    challenge = stream.readline().split()[2].decode()
    payload = json.dumps({{
        "serviceName": "minecraft.jp", "username": {username!r},
        "address": "127.0.0.1", "timestamp": 0, "challenge": challenge,
    }})
    signature = hmac.digest({token!r}.encode(), payload.encode(), hashlib.sha256)
    message = json.dumps(
        {{"payload": payload, "signature": base64.b64encode(signature).decode()}}
    ).encode()
    stream.write(struct.pack(">HH", 0x733A, len(message)) + message)
    stream.flush()
    print(stream.read().decode())
"""
    return machine.succeed(f"python3 -c {shlex.quote(script)}").strip()


def place(block: tuple[int, int, int], state: str) -> None:
    MAIN.run("minecraft:setblock {} {} {} {}".format(*block, state))


def stock(block: tuple[int, int, int], item: str) -> None:
    MAIN.run(
        "minecraft:item replace block {} {} {} container.0 with {}".format(*block, item)
    )


alice, bob, carol = Player("alice"), Player("bob"), Player("carol")

start_all()
MAIN.wait_until_ready()
wait_for_proxy()

with subtest("Every plugin is enabled"):
    # There is no token for Discord.
    MAIN.assert_plugins_enabled(except_for=frozenset({"DiscordSRV"}))

with subtest("New players get an account"):
    for player in (alice, bob, carol):
        player.join()
        eventually(lambda: balances(player), f"{player.name} has an account")
        equal(balances(player), {"yen": 10240, "token": 25})

with subtest("Players can pay each other, but not more than they have"):
    alice.command("pay bob 1000")
    alice.expect("bobさんへ¥1,000を送りました")
    eventually(lambda: yen(alice, bob) == [9240, 11240], "the payment is saved")

    alice.command("pay bob 9241")
    # OyasaiEconomy doesn't say that it's for a lack of money.
    alice.expect("操作を受け付けなかった")
    alice.command("pay bob -1000")
    alice.expect("金額は1以上の整数で指定してください")
    equal(yen(alice, bob), [9240, 11240])

with subtest("Votes are rewarded, unless forged"):
    before = balances(alice)
    equal(json.loads(vote("alice")), {"status": "ok"})
    alice.expect("投票ありがとうございます")

    # The tokens include what everyone online gets for each vote.
    rewards = [(30000, 15 + 3), (20000, 10 + 2), (50000, 20 + 5)]

    def reward() -> bool:
        after = balances(alice)
        gain = tuple(after[currency] - before[currency] for currency in ("yen", "token"))
        return gain in rewards

    eventually(reward, "the vote is rewarded")

    before = balances(alice)
    equal(vote("alice", token="wrong"), "")
    eventually(
        lambda: "Rejected unauthenticated vote" in journal(MAIN.unit),
        "the forged vote is rejected",
    )
    equal(balances(alice), before)

with subtest("Enough votes start a party for everyone online"):
    carol.leave()
    [offline_yen] = yen(carol)
    [online_yen] = yen(alice)
    vote("carol")
    vote("carol")
    alice.expect("累計投票数が3に達しました")
    eventually(lambda: yen(alice)[0] - online_yen in (5000, 10000), "alice is paid")
    # Voting works while offline, but the party is only for who's there.
    possible = {a + b for a in (30000, 20000, 50000) for b in (30000, 20000, 50000)}
    eventually(lambda: yen(carol)[0] - offline_yen in possible, "carol is paid")
    carol.join()

# An area for the players to stand and click in
MAIN.run("minecraft:forceload add 0 0")
MAIN.run("minecraft:fill 0 199 0 8 199 8 stone")
MAIN.run("minecraft:fill 0 200 0 8 204 8 air")
for player in (alice, bob, carol):
    MAIN.run(f"minecraft:gamemode survival {player.name}")
    MAIN.run(f"minecraft:tp {player.name} 4 200 4")

shop_chest, shop_sign = (3, 200, 2), (5, 200, 2)

with subtest("Shops trade items for money"):
    place(shop_chest, "chest")
    stock(shop_chest, "diamond 3")
    lines = '["[Buy]","","","500"]'
    place(shop_sign, f"oak_sign{{front_text:{{messages:{lines}}}}}")

    alice.hold("redstone")
    alice.left_click(shop_chest)
    alice.expect("対象を選びました")
    alice.left_click(shop_sign)
    alice.expect("作成権限がありません")
    MAIN.run("lp user alice permission set Signshop.Signs.Buy true")

    def create_shop() -> bool:
        # LuckPerms takes a moment to apply the permission.
        alice.left_click(shop_sign)
        return bool(MAIN.query("OyasaiSignShop/shops.db", "SELECT * FROM shops"))

    eventually(create_shop, "the shop is saved")
    alice.expect("店を作成しました")

    [seller, buyer] = yen(alice, bob)
    bob.hold("air")
    bob.right_click(shop_sign)
    bob.expect("取引が完了しました")
    eventually(
        lambda: yen(alice, bob) == [seller + 500, buyer - 500], "the sale is saved"
    )
    equal(items(bob, "diamond"), 3)

    # It's sold out now.
    bob.right_click(shop_sign)
    bob.expect("在庫または空き容量が足りません")
    equal(yen(alice, bob), [seller + 500, buyer - 500])
    equal(items(bob, "diamond"), 3)

    # Nobody else gets to the stock.
    screens = bob.opened_screens
    bob.right_click(shop_chest)
    bob.expect("この店のチェストは店主だけが開けます")
    equal(bob.opened_screens, screens)

locked_chest = (4, 200, 6)


def assert_locked(player: Player) -> None:
    screens = player.opened_screens
    player.right_click(locked_chest)
    player.expect("このブロックは保護されています")
    equal(player.opened_screens, screens)


def assert_opens(player: Player) -> None:
    screens = player.opened_screens
    player.right_click(locked_chest)
    eventually(
        lambda: player.opened_screens == screens + 1, f"{player.name} opens the chest"
    )


with subtest("Locked chests only open for who they're shared with"):
    place(locked_chest, "chest")
    alice.hold("air")
    carol.hold("air")
    assert_opens(bob)

    alice.command("lock")
    alice.expect("対象のブロックを右クリックしてください")
    alice.right_click(locked_chest)
    alice.expect("ブロックを保護しました")
    assert_opens(alice)
    assert_locked(bob)

    alice.command("cmodify bob")
    alice.expect("対象のブロックを右クリックしてください")
    alice.right_click(locked_chest)
    alice.expect("共有相手を更新しました")
    assert_opens(bob)
    assert_locked(carol)

with subtest("Money, shops and locks survive a restart"):
    saved = [balances(player) for player in (alice, bob, carol)]
    machine.succeed(f"systemctl restart {MAIN.unit}.service")
    MAIN.wait_until_ready()
    for player in (alice, bob, carol):
        eventually(lambda: not player.connected, f"{player.name} is disconnected")
        player.join()
        MAIN.run(f"minecraft:tp {player.name} 4 200 4")
    equal([balances(player) for player in (alice, bob, carol)], saved)

    assert_opens(bob)
    assert_locked(carol)

    [seller, buyer] = yen(alice, bob)
    stock(shop_chest, "diamond 3")
    bob.right_click(shop_sign)
    bob.expect("取引が完了しました")
    eventually(
        lambda: yen(alice, bob) == [seller + 500, buyer - 500], "the sale is saved"
    )
    equal(items(bob, "diamond"), 6)
