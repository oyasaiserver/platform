#!/usr/bin/env node --enable-source-maps
import { ok } from "node:assert";
import { env } from "node:process";
import { setTimeout } from "node:timers/promises";
import { run } from "./run.ts";

function mustEnv(name: string): string {
  const value = env[name];
  ok(value, `Required envvar ${name} missing`);
  return value;
}

const INTERVAL_MS = 60 * 60 * 1000;

const webhookUrl = mustEnv("DISCORD_WEBHOOK_URL");
const apiKey = mustEnv("TWITTERAPIIO_API_KEY");

console.log(`Initialized with interval: ${INTERVAL_MS / 60000}m`);

while (true) {
  await run({ apiKey, webhookUrl, intervalMs: INTERVAL_MS });
  await setTimeout(INTERVAL_MS);
}
