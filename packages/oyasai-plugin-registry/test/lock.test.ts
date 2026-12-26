import { deepStrictEqual, rejects } from "node:assert/strict";
import { hash } from "node:crypto";
import { test } from "node:test";
import { buildLock } from "../src/lock.ts";

const source = { type: "hangar", slug: "fixture" } as const;

test("resolves each Paper version with fallback and Velocity only once", async (t) => {
  const jar = new Uint8Array([0x50, 0x4b, 0x03, 0x04]);
  const digest = "sha256-" + hash("sha256", jar, "base64");
  const requests: string[] = [];
  t.mock.method(globalThis, "fetch", async (input: URL | string) => {
    if (typeof input === "string") return new Response(jar);
    const platform = input.searchParams.get("platform")!;
    const version = input.searchParams.get("platformVersion");
    requests.push(`${platform}:${version ?? "*"}`);
    if (version === "old") return Response.json({ result: [] });
    const url = `https://example.invalid/${platform}/${version ?? "latest"}`;
    return Response.json({
      result: [{ downloads: { [platform]: { externalUrl: url } } }],
    });
  });
  const lock = await buildLock(
    { fixture: { paper: source, velocity: source } },
    ["old", "new"],
  );
  deepStrictEqual(requests, [
    "PAPER:old",
    "PAPER:*",
    "PAPER:new",
    "VELOCITY:*",
  ]);
  deepStrictEqual(lock, {
    fixture: {
      paper: {
        old: { url: "https://example.invalid/PAPER/latest", hash: digest },
        new: { url: "https://example.invalid/PAPER/new", hash: digest },
      },
      velocity: {
        url: "https://example.invalid/VELOCITY/latest",
        hash: digest,
      },
    },
  });
});

test("rejects a download that is not a JAR", async (t) => {
  t.mock.method(globalThis, "fetch", async () => new Response("error"));
  const entry = {
    type: "github",
    owner: "a",
    repo: "b",
    tag: "v1",
    name: "c.jar",
  } as const;
  await rejects(
    buildLock({ fixture: { velocity: entry } }, ["1"]),
    /wrong magic bytes/,
  );
});
