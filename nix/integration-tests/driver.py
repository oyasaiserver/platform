# Helpers shared by the test scripts, which are appended to this file.

import json
import re
import shlex
import time
from collections.abc import Callable
from datetime import timedelta
from typing import Any


def eventually[T](check: Callable[[], T | None], what: str, seconds: int = 20) -> T:
    """Waits until the check returns something other than None or False."""
    deadline = time.monotonic() + seconds
    while time.monotonic() < deadline:
        result = check()
        if result is not None and result is not False:
            return result
        time.sleep(0.2)
    raise AssertionError(f"Timed out waiting until {what}")


def equal(actual: object, expected: object) -> None:
    assert actual == expected, f"Expected {expected!r}, but got {actual!r}"


def journal(unit: str) -> str:
    """What the unit printed since it last started, without colors."""
    invocation = machine.succeed(
        f"systemctl show --property InvocationID --value {unit}.service"
    ).strip()
    output = machine.succeed(
        f"journalctl _SYSTEMD_INVOCATION_ID={invocation} --output cat --all --no-pager"
    )
    return re.sub(r"\x1b\[[0-9;]*m", "", output)


class Backend:
    def __init__(self, name: str) -> None:
        self.name = name
        self.unit = f"minecraft-{name}"
        self.host = f"oyasai-minecraft-{name}"

    def wait_until_ready(self) -> None:
        machine.wait_for_unit(f"{self.unit}.service")
        eventually(
            lambda: "For help, type" in journal(self.unit),
            f"{self.name} has started",
            seconds=300,
        )

    def assert_plugins_enabled(self, except_for: frozenset[str] = frozenset()) -> None:
        output = journal(self.unit)
        errors = re.findall(
            r".*(?:Could not load|Error initializing|Error occurred while enabling).*",
            output,
        )
        assert not errors, f"{self.name}:\n" + "\n".join(errors)
        enabled = set(re.findall(r"\[([^\]]+)\] Enabling \S+ v", output))
        disabled = set(re.findall(r"\[([^\]]+)\] Disabling \S+ v", output))
        assert enabled, f"{self.name} has no plugins"
        equal(disabled - except_for, set())

    def run(self, command: str) -> str:
        """Runs a command on the console."""
        output = machine.succeed(
            f"mcrcon -c -H {self.host} -p {RCON_PASSWORD} {shlex.quote(command)}"
        )
        return re.sub(r"§.", "", output).strip()

    def query(self, database: str, sql: str) -> list[dict[str, Any]]:
        path = f"/var/lib/{self.unit}/plugins/{database}"
        output = machine.succeed(
            f"sqlite3 -readonly -json -cmd '.timeout 5000' {path} {shlex.quote(sql)}"
        )
        return json.loads(output or "[]")

    def has_player(self, player: "Player") -> bool:
        return re.search(rf"\b{player.name}\b", self.run("minecraft:list")) is not None


class Player:
    def __init__(self, name: str) -> None:
        self.name = name
        self.read = 0

    def _request(self, action: str = "", **data: object) -> dict[str, Any]:
        body = f"--data {shlex.quote(json.dumps(data))}" if action else ""
        output = machine.succeed(
            f"curl --silent --show-error --fail-with-body {body}"
            f" http://127.0.0.1:{PLAYER_PORT}/{self.name}/{action}"
        )
        return json.loads(output)

    def _connect(self, address: str) -> dict[str, Any]:
        return self._request("join", address=address)

    def join(self) -> None:
        state = self._connect("127.0.0.1")
        assert state["connected"], f"{self.name} can't join: {state}"

    def join_refused(self, address: str = "127.0.0.1") -> str:
        """Fails to join, and returns the reason."""
        state = self._connect(address)
        assert not state["connected"], f"{self.name} was let in"
        return state["disconnectReason"]

    def leave(self) -> None:
        self._request("leave")

    def chat(self, message: str) -> None:
        self._request("chat", message=message)

    def command(self, command: str) -> None:
        self._request("command", command=command)

    def hold(self, item: str) -> None:
        MAIN.run(f"minecraft:item replace entity {self.name} hotbar.0 with {item}")
        self._request("hold", slot=0)

    def left_click(self, block: tuple[int, int, int]) -> None:
        x, y, z = block
        self._request("left-click", x=x, y=y, z=z)

    def right_click(self, block: tuple[int, int, int]) -> None:
        x, y, z = block
        self._request("right-click", x=x, y=y, z=z)

    @property
    def connected(self) -> bool:
        return self._request()["connected"]

    @property
    def disconnect_reason(self) -> str:
        return self._request()["disconnectReason"]

    @property
    def opened_screens(self) -> int:
        return self._request()["openedScreens"]

    def expect(self, *texts: str) -> list[str]:
        """
        Waits for a message that contains all the texts. Returns the unread
        messages up to that one, which are read from then on.
        """

        def find() -> list[str] | None:
            unread = self._request()["messages"][self.read :]
            for index, message in enumerate(unread):
                if all(text in message for text in texts):
                    return unread[: index + 1]
            return None

        try:
            messages = eventually(find, f"{self.name} is told {texts}")
        except AssertionError as error:
            unread = self._request()["messages"][self.read :]
            raise AssertionError(f"{error}, but was told {unread}") from None
        self.read += len(messages)
        return messages


MAIN = Backend("main")


def tell_proxy(command: str) -> None:
    machine.succeed(f"echo {shlex.quote(command)} >/run/velocity.stdin")


def wait_for_proxy() -> None:
    machine.wait_for_unit("velocity.service")
    machine.wait_for_unit("players.service")
    machine.wait_for_open_port(25565, addr="127.0.0.1", timeout=timedelta(minutes=2))
    machine.wait_for_open_port(PLAYER_PORT, addr="127.0.0.1")
    missing = re.findall(r"Unable to load dependency \S+", journal("velocity"))
    assert not missing, f"Update the LuckPerms libraries in network.nix: {missing}"


def assert_none(messages: list[str], text: str) -> None:
    assert not any(text in message for message in messages), f"{text!r} in {messages}"
