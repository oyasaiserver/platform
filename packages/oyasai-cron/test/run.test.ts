import { deepStrictEqual, rejects, strictEqual } from "node:assert/strict";
import { test } from "node:test";
import { run } from "../src/run.ts";

const config = {
  apiKey: "fixture",
  webhookUrl: "https://example.invalid/hook",
  intervalMs: 3600000,
};

test("searches the previous hour and posts links in order", async (t) => {
  t.mock.method(Date, "now", () => 7200999);
  const posts: string[] = [];
  t.mock.method(
    globalThis,
    "fetch",
    async (input: URL | string, init: RequestInit) => {
      if (input instanceof URL) {
        strictEqual(input.searchParams.get("queryType"), "Latest");
        strictEqual(
          input.searchParams.get("query"),
          "#おやさい鯖 since_time:3600",
        );
        deepStrictEqual(init.headers, { "x-api-key": config.apiKey });
        return Response.json({
          tweets: [
            { id: "1", url: "first" },
            { id: "2" },
            { id: "3", url: "last" },
          ],
        });
      }
      strictEqual(input, config.webhookUrl);
      strictEqual(init.method, "POST");
      posts.push(String(init.body));
      return new Response();
    },
  );
  await run(config);
  deepStrictEqual(
    posts,
    ["first", "last"].map((content) =>
      JSON.stringify({ content, username: "oyasai-x-cron" }),
    ),
  );
});

test("a failed search stops the run before delivery", async (t) => {
  const request = t.mock.method(
    globalThis,
    "fetch",
    async () => new Response(null, { status: 410 }),
  );
  await rejects(run(config), /Search failed: 410/);
  strictEqual(request.mock.callCount(), 1);
});
