import { execFileSync } from "node:child_process";
import { EOL } from "node:os";
import { resolve } from "node:path";
import { env } from "node:process";
import { exportVariable, getInput, setSecret } from "./actions-toolkit.ts";

function decrypt(workspace: string, file: string): Record<string, string> {
  const output = execFileSync(
    "nix",
    [
      "run",
      "--inputs-from",
      workspace,
      "nixpkgs#sops",
      "--",
      "decrypt",
      "--output-type",
      "json",
      resolve(workspace, file),
    ],
    { encoding: "utf-8", stdio: ["ignore", "pipe", "inherit"] },
  );
  return JSON.parse(output) as Record<string, string>;
}

function main() {
  const file = getInput("file", { required: true });
  const secretsInput = getInput("secrets", { required: true });
  const workspace = env.GITHUB_WORKSPACE;
  if (!workspace) throw new Error("GITHUB_WORKSPACE is not set");

  const secretNames = secretsInput
    .split(EOL)
    .map((s) => s.trim())
    .filter(Boolean);

  const secrets = decrypt(workspace, file);

  // Multi-line values (e.g. PEMs) are logged line by line, so mask each line.
  for (const value of Object.values(secrets)) {
    setSecret(value);
    for (const line of value.split("\n")) {
      if (line.trim()) setSecret(line);
    }
  }

  for (const name of secretNames) {
    const value = secrets[name];
    if (value === undefined) throw new Error(`Secret not found: ${name}`);
    exportVariable(name, value);
  }
}

main();
