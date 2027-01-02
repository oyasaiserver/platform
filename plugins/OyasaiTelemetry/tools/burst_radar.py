#!/usr/bin/env python3
"""Score public chat burst threads (Stage 1 monthly curation helper).

Reads JSONL rows matching t_public_chat columns (plus optional `mcid` field):
  {"ts_ms": 1767312000000, "world_id": 1, "player_id": 42, "mcid": "foo",
   "channel": "global", "final_text": "...", "nearby_pids": [43, 44]}

Outputs ranked thread candidates as JSON for lightweight monthly Stage 1 memos.
"""

from __future__ import annotations

import argparse
import json
import re
from pathlib import Path
from typing import Any

REACTION_RE = re.compile(
    r"(?:w{2,}|ｗ{2,}|草|！？|\!\?|えぐ|BAN|アウト|変態|死刑|終了|通報|やめろ|やばい|最高|天才|神回)",
    re.IGNORECASE,
)


def load_rows(path: Path) -> list[dict[str, Any]]:
  rows: list[dict[str, Any]] = []
  with path.open("r", encoding="utf-8") as fh:
    for line in fh:
      line = line.strip()
      if not line:
        continue
      rows.append(json.loads(line))
  rows.sort(key=lambda r: int(r["ts_ms"]))
  return rows


def score_bursts(
    rows: list[dict[str, Any]],
    window_ms: int = 30_000,
    context_before: int = 3,
    context_after: int = 10,
    min_score: float = 4.0,
    top_k: int = 40,
) -> list[dict[str, Any]]:
  candidates: list[dict[str, Any]] = []
  n = len(rows)
  i = 0
  while i < n:
    anchor = rows[i]
    anchor_ts = int(anchor["ts_ms"])
    anchor_pid = anchor.get("player_id")
    reactors: set[Any] = set()
    reaction_hits = 0
    nearby_overlap = 0
    anchor_nearby = set(anchor.get("nearby_pids") or [])

    j = i + 1
    while j < n and int(rows[j]["ts_ms"]) - anchor_ts <= window_ms:
      r = rows[j]
      pid = r.get("player_id")
      if pid is not None and pid != anchor_pid:
        reactors.add(pid)
        if pid in anchor_nearby or anchor_pid in (r.get("nearby_pids") or []):
          nearby_overlap += 1
      if REACTION_RE.search(str(r.get("final_text", ""))):
        reaction_hits += 1
      j += 1

    text = str(anchor.get("final_text", ""))
    self_hit = 1.0 if REACTION_RE.search(text) else 0.0
    score = len(reactors) * 1.5 + reaction_hits * 2.0 + nearby_overlap * 0.5 + self_hit

    if score >= min_score and len(reactors) >= 2:
      start = max(0, i - context_before)
      end = min(n, max(j, i + context_after))
      candidates.append(
          {
              "score": round(score, 2),
              "anchor_ts_ms": anchor_ts,
              "channel": anchor.get("channel"),
              "reactors": len(reactors),
              "reaction_hits": reaction_hits,
              "nearby_overlap": nearby_overlap,
              "messages": [
                  {
                      "ts_ms": int(m["ts_ms"]),
                      "player_id": m.get("player_id"),
                      "mcid": m.get("mcid"),
                      "world_id": m.get("world_id"),
                      "text": m.get("final_text", ""),
                  }
                  for m in rows[start:end]
              ],
          }
      )
      # Skip overlapping window so the same moment is not duplicated.
      i = max(i + 1, j - 1)
    else:
      i += 1

  candidates.sort(key=lambda c: c["score"], reverse=True)
  return candidates[:top_k]


def main() -> None:
  parser = argparse.ArgumentParser(description="Rank burst threads from t_public_chat JSONL.")
  parser.add_argument("input", type=Path, help="Input JSONL file")
  parser.add_argument("-o", "--output", type=Path, required=True, help="Output JSON file")
  parser.add_argument("--top-k", type=int, default=40)
  parser.add_argument("--min-score", type=float, default=4.0)
  args = parser.parse_args()

  rows = load_rows(args.input)
  bursts = score_bursts(rows, min_score=args.min_score, top_k=args.top_k)
  args.output.write_text(json.dumps(bursts, ensure_ascii=False, indent=2) + "\n", encoding="utf-8")


if __name__ == "__main__":
  main()
