# Free APIs in OpenCode (FreeLLMAPI + OmniRoute)

Both routers are cloned under `tools/` (git-ignored), run locally, and expose
one OpenAI-compatible `/v1` endpoint each. OpenCode is wired to them via the
global `~/.config/opencode/opencode.json` (written by FreeLLMAPI's own
`setup-opencode`) and the project `opencode.json` at the repo root, whose
default model is `freellmapi/auto`.

| Router | Dashboard | API base | Unified key |
| --- | --- | --- | --- |
| FreeLLMAPI | http://127.0.0.1:3001 | http://127.0.0.1:3001/v1 | `freellmapi-…` (below) |
| OmniRoute | http://127.0.0.1:20128 | http://127.0.0.1:20128/v1 | created in its dashboard (below) |

Local secrets (dashboard passwords, unified key) live in
`tools/FREE-API-CREDENTIALS.local.txt` — never committed.

## Start / stop

```powershell
.\tools\run-free-apis.ps1   # starts whichever router is not already listening
```

OmniRoute notes (this machine): it needs Node >=22.22.2, so it runs on the
portable Node in `tools\node-runtime\` (v24), not the system Node 22.11.
Production build OOMs on this ~8GB machine, so it runs the Turbopack dev
server via `tools/omniroute/scripts/dev/run-dev-logged.mjs` — the `/v1` API
works fully, but dashboard pages that compile `globals.css` return 500 in
dev (Turbopack CSS evaluator issue); API-key login still works headlessly:

```powershell
node tools\claim-omniroute-key.mjs   # prints a fresh OmniRoute API key
```

Re-claim the FreeLLMAPI unified key any time:

```powershell
node tools\claim-freellmapi-key.cjs
```

## Using the free tokens

A router only has capacity for providers whose keys you add. Without any
provider key, keyless providers (e.g. AI Horde) already answer through
FreeLLMAPI. For real coding models, add free-tier keys in the dashboards:

- FreeLLMAPI → Keys page: Groq, Google Gemini, OpenRouter, Mistral, Cerebras,
  NVIDIA, Cloudflare, Cohere, etc. (each free signup, paste key, done).
- OmniRoute → Providers page: same idea, plus OpenCode Zen/Go.

Then pick models with `/models` in OpenCode, or keep `freellmapi/auto` and let
the router fall over between providers when one hits its free-tier cap.
