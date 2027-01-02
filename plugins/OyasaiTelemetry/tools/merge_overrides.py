#!/usr/bin/env python3
"""Merge generated telemetry report JSON with manual overrides/*.json patches.

Manual edits stay under overrides/ so regenerating reports never reverts fixes.
Override format:
  {
    "exclude_player_ids": [123],
    "patches": {
      "42": {"title": "custom title", "note": "manual adjustment"}
    }
  }
"""

from __future__ import annotations

import argparse
import json
from pathlib import Path
from typing import Any


def deep_merge(base: Any, patch: Any) -> Any:
  if isinstance(base, dict) and isinstance(patch, dict):
    merged = dict(base)
    for k, v in patch.items():
      merged[k] = deep_merge(merged[k], v) if k in merged else v
    return merged
  return patch


def merge_overrides(generated: dict[str, Any], override_files: list[Path]) -> dict[str, Any]:
  result = dict(generated)
  excluded: set[str] = set()
  for path in sorted(override_files):
    data = json.loads(path.read_text(encoding="utf-8"))
    for pid in data.get("exclude_player_ids", []):
      excluded.add(str(pid))
    patches = data.get("patches", {})
    if isinstance(patches, dict) and isinstance(result.get("players"), dict):
      players = dict(result["players"])
      for pid, patch in patches.items():
        if pid in players:
          players[pid] = deep_merge(players[pid], patch)
      result["players"] = players
  if excluded and isinstance(result.get("players"), dict):
    result["players"] = {
        pid: val for pid, val in result["players"].items() if pid not in excluded
    }
  return result


def main() -> None:
  parser = argparse.ArgumentParser(description="Merge generated report with overrides/*.json.")
  parser.add_argument("generated", type=Path)
  parser.add_argument("overrides_dir", type=Path)
  parser.add_argument("-o", "--output", type=Path, required=True)
  args = parser.parse_args()

  generated = json.loads(args.generated.read_text(encoding="utf-8"))
  files = list(args.overrides_dir.glob("*.json")) if args.overrides_dir.is_dir() else []
  merged = merge_overrides(generated, files)
  args.output.write_text(json.dumps(merged, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


if __name__ == "__main__":
  main()
