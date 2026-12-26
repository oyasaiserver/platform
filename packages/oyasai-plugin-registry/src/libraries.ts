import { ok } from "node:assert/strict";
import { spawn } from "node:child_process";
import { hash } from "node:crypto";
import { once } from "node:events";
import {
  globSync,
  mkdirSync,
  mkdtempSync,
  readFileSync,
  rmSync,
  writeFileSync,
} from "node:fs";
import { tmpdir } from "node:os";
import { join } from "node:path";
import { env } from "node:process";
import { setTimeout as sleep } from "node:timers/promises";

type LibraryLock = Record<string, { url: string; hash: string }>;

const maven = "https://repo1.maven.org/maven2";

const registryPlugins = "registry-plugins";

// Log requests made with Java's HTTP client. It needs its own handler since the
// server replaces the default ones.
const loggingProperties = `
sun.net.www.protocol.http.HttpURLConnection.level = FINE
sun.net.www.protocol.http.HttpURLConnection.handlers = java.util.logging.FileHandler
java.util.logging.FileHandler.pattern = http.log
java.util.logging.FileHandler.level = ALL
java.util.logging.FileHandler.formatter = java.util.logging.SimpleFormatter
`;

const startTimeoutMs = 5 * 60 * 1000;

/**
 * Some plugins download libraries when the server starts, and only they know
 * which. Start a server with the given plugins and lock what they downloaded,
 * keyed by path relative to the server directory.
 */
export async function lockLibraries(
  server: string,
  plugins: Map<string, Uint8Array>,
): Promise<LibraryLock> {
  const dir = mkdtempSync(join(tmpdir(), "plugin-libraries-"));
  try {
    const jars = join(dir, registryPlugins);
    mkdirSync(jars);
    const pluginArgs = [...plugins].map(([id, bytes]) => {
      const jar = join(jars, `${id}.jar`);
      writeFileSync(jar, bytes);
      return `--add-plugin=${jar}`;
    });

    writeFileSync(join(dir, "logging.properties"), loggingProperties);
    await startOnce(server, ["--port", "0", ...pluginArgs], dir);

    return {
      ...mavenLibraries(dir),
      ...(await downloadedJars(dir)),
    };
  } finally {
    rmSync(dir, { recursive: true, force: true });
  }
}

async function startOnce(server: string, args: string[], cwd: string) {
  const child = spawn(server, args, {
    cwd,
    env: {
      ...env,
      JAVA_TOOL_OPTIONS: "-Djava.util.logging.config.file=logging.properties",
    },
    stdio: ["ignore", "pipe", "pipe"],
  });
  const exited = once(child, "exit");
  let log = "";
  child.stdout.on("data", (data) => (log += data));
  child.stderr.on("data", (data) => (log += data));

  try {
    const deadline = Date.now() + startTimeoutMs;
    while (!log.includes("For help, type")) {
      ok(child.exitCode === null, `Server exited while starting:\n${log}`);
      ok(Date.now() < deadline, `Server took too long to start:\n${log}`);
      await sleep(500);
    }
    ok(
      !/Could not load plugin|Error initializing plugin/.test(log),
      `Some plugins failed to load:\n${log}`,
    );
  } finally {
    child.kill();
    await exited;
  }
}

function sha256(bytes: Uint8Array): string {
  return `sha256-${hash("sha256", bytes, "base64")}`;
}

/** Libraries that the server downloaded on behalf of plugins. */
function mavenLibraries(dir: string): LibraryLock {
  const libraries = join(dir, "libraries");
  // Maven leaves this marker next to what it downloads, unlike the libraries
  // that the server unpacks from its own jar.
  return Object.fromEntries(
    globSync("**/_remote.repositories", { cwd: libraries })
      .flatMap((marker) =>
        globSync(join(marker, "../*.{jar,pom}"), { cwd: libraries }),
      )
      .map((path) => [
        `libraries/${path}`,
        {
          hash: sha256(readFileSync(join(libraries, path))),
          url: `${maven}/${path}`,
        },
      ]),
  );
}

/**
 * Files that plugins downloaded by themselves, possibly under another name. The
 * request log tells where from, and the hash tells which file it became.
 */
async function downloadedJars(dir: string): Promise<LibraryLock> {
  const paths = new Map(
    globSync("**/*.jar", {
      cwd: dir,
      exclude: ["libraries", registryPlugins],
    }).map((path) => [sha256(readFileSync(join(dir, path))), path]),
  );

  const requests = readFileSync(join(dir, "http.log"), "utf8").matchAll(
    /\{GET (\S+\.jar) .*?\{Host: ([^}]+)\}/g,
  );
  const urls = new Set(
    [...requests].map(([, path, host]) => `https://${host}${path}`),
  );

  const lock: LibraryLock = {};
  for (const url of urls) {
    const response = await fetch(url);
    ok(response.ok, `Got ${response.status} from ${url}`);
    const hash = sha256(await response.bytes());
    const path = paths.get(hash);
    ok(path, `Could not find where a plugin saved ${url}`);
    // Plugins updating themselves, but their versions are pinned already
    if (path.includes("/update/")) continue;
    lock[path] = { hash, url };
  }
  return lock;
}
