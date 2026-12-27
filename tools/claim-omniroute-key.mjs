// Login to local OmniRoute (INITIAL_PASSWORD from tools/omniroute/.env) and
// create an API key for OpenCode. Prints the key.
// Usage: node tools/claim-omniroute-key.mjs [name]
import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";

const here = path.dirname(fileURLToPath(import.meta.url));
const base = "http://127.0.0.1:20128";
const envText = fs.readFileSync(path.join(here, "omniroute", ".env"), "utf8");
const password = envText.match(/^INITIAL_PASSWORD=(.+)$/m)?.[1]?.trim();
if (!password) throw new Error("INITIAL_PASSWORD not found in tools/omniroute/.env");

const login = await fetch(`${base}/api/auth/login`, {
  method: "POST",
  headers: { "Content-Type": "application/json" },
  body: JSON.stringify({ password }),
});
const cookie = login.headers.get("set-cookie")?.split(";")[0] || "";
console.log("login:", login.status, cookie ? "(session cookie captured)" : "(no cookie!)");
if (!login.ok) { console.log(await login.text()); process.exit(1); }

const name = process.argv[2] || "OpenCode (Kinaavi)";
const created = await fetch(`${base}/api/keys`, {
  method: "POST",
  headers: { "Content-Type": "application/json", Cookie: cookie },
  body: JSON.stringify({ name }),
});
const body = await created.text();
console.log("create key:", created.status);
console.log(body.slice(0, 600));
