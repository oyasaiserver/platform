LOBBY, AXIOM, SURVIVAL = Backend("lobby"), Backend("axiom"), Backend("survival")

alice, bob, carol = Player("alice"), Player("bob"), Player("carol")


def wait_until_on(player: Player, backend: Backend) -> None:
    eventually(
        lambda: backend.has_player(player), f"{player.name} is on {backend.name}"
    )


start_all()
for backend in (MAIN, LOBBY, AXIOM, SURVIVAL):
    backend.wait_until_ready()
wait_for_proxy()

with subtest("Every plugin is enabled"):
    # There is no token for Discord.
    MAIN.assert_plugins_enabled(except_for=frozenset({"DiscordSRV"}))
    for backend in (LOBBY, AXIOM, SURVIVAL):
        backend.assert_plugins_enabled()

with subtest("Backends only let players in through the proxy"):
    for backend in (MAIN, LOBBY, AXIOM, SURVIVAL):
        reason = Player("mallory").join_refused(backend.host)
        assert "Velocity" in reason, reason

with subtest("Players arrive on main and can move to the lobby"):
    for player in (alice, bob, carol):
        player.join()
        wait_until_on(player, MAIN)
    carol.command("server lobby")
    wait_until_on(carol, LOBBY)

with subtest("Axiom and survival are only for some ranks"):
    for backend, message in (
        (AXIOM, "匠以上の人だけが入れます"),
        (SURVIVAL, "上級以上の人だけが入れます"),
    ):
        bob.command(f"server {backend.name}")
        bob.expect(message)
        assert MAIN.has_player(bob)

        tell_proxy(f"lpv user bob permission set oyasai.server.{backend.name} true")
        eventually(
            lambda: f"Set oyasai.server.{backend.name} to true" in journal("velocity"),
            "bob is given the permission",
        )
        bob.command(f"server {backend.name}")
        wait_until_on(bob, backend)
        bob.command("server main")
        wait_until_on(bob, MAIN)

with subtest("Chat is shared between main and axiom, but not with the lobby"):
    bob.command("server axiom")
    wait_until_on(bob, AXIOM)

    alice.chat("#hello from main")
    bob.expect("[main]", "alice", "hello from main")
    bob.chat("#hello from axiom")
    alice.expect("[axiom]", "bob", "hello from axiom")

    # By the time that this arrives, the others would have too.
    alice.command("msg carol #psst")
    assert_none(carol.expect("psst"), "hello")

with subtest("Private messages cross servers, and stay private"):
    carol.command("r #what is it")
    alice.expect("carol", "what is it")
    alice.chat("#never mind")
    assert_none(bob.expect("never mind"), "psst")

with subtest("Muted players can't be heard on any server"):
    carol.command("server main")
    wait_until_on(carol, MAIN)
    MAIN.run("mute carol 10m")
    carol.chat("#can anyone hear me")
    alice.chat("#carol is quiet")
    for player in (alice, bob):
        assert_none(player.expect("carol is quiet"), "can anyone hear me")

    MAIN.run("mute carol")
    carol.chat("#I am back")
    bob.expect("[main]", "carol", "I am back")

with subtest("Bans apply to the whole network and are announced"):
    tell_proxy("ban carol 1h griefing the spawn")
    eventually(lambda: not carol.connected, "carol is kicked")
    assert "griefing the spawn" in carol.disconnect_reason, carol.disconnect_reason
    assert "griefing the spawn" in carol.join_refused()

    [announcement] = eventually(
        lambda: [json.loads(line) for line in journal("webhook").splitlines()],
        "the ban is announced",
    )
    [embed] = announcement["embeds"]
    equal(embed["description"], "対象: carol")
    fields = {field["name"]: field["value"] for field in embed["fields"]}
    equal(fields["執行"], "CONSOLE")
    equal(fields["期間"], "1h")

with subtest("Players fall back to the lobby while main is down"):
    machine.succeed(f"systemctl stop {MAIN.unit}.service")
    wait_until_on(alice, LOBBY)
    assert alice.connected
    assert AXIOM.has_player(bob)

    machine.succeed(f"systemctl start {MAIN.unit}.service")
    MAIN.wait_until_ready()
    alice.command("server main")
    wait_until_on(alice, MAIN)

with subtest("Bans survive a restart of the proxy, until they're lifted"):
    machine.succeed("systemctl restart velocity.service")
    wait_for_proxy()
    assert "griefing the spawn" in carol.join_refused()

    tell_proxy("unban carol")
    eventually(
        lambda: "carol のBANを解除しました" in journal("velocity"), "carol is unbanned"
    )
    carol.join()
    wait_until_on(carol, MAIN)
