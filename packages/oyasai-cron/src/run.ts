type Tweet = { id: string; url?: string };

async function search(apiKey: string, since: number): Promise<Tweet[]> {
  const url = new URL(
    "https://api.twitterapi.io/twitter/tweet/advanced_search",
  );
  url.searchParams.set("queryType", "Latest");
  url.searchParams.set("query", `#おやさい鯖 since_time:${since}`);

  const res = await fetch(url, { headers: { "x-api-key": apiKey } });
  if (!res.ok) throw new Error(`Search failed: ${res.status}`);
  const { tweets } = (await res.json()) as { tweets: Tweet[] };
  return tweets;
}

export async function run({
  apiKey,
  webhookUrl,
  intervalMs,
}: {
  apiKey: string;
  webhookUrl: string;
  intervalMs: number;
}): Promise<void> {
  console.log("Started new cron run");
  const since = Math.floor(Date.now() / 1000) - intervalMs / 1000;
  const tweets = await search(apiKey, since);
  console.log(`Found ${tweets.length} new tweets`);

  for (const tweet of tweets) {
    if (!tweet.url) continue;
    console.log(`Found tweet: ${tweet.id}`);
    await fetch(webhookUrl, {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({
        content: tweet.url,
        username: "oyasai-x-cron",
      }),
    });
  }
  console.log("Done.");
}
