# Start the local free-API routers used by OpenCode (see FREE-API-SETUP.md).
# FreeLLMAPI  http://127.0.0.1:3001  (dashboard + /v1)
# OmniRoute  http://127.0.0.1:20128 (dashboard + /v1)
$root = Split-Path -Parent $PSScriptRoot

function Test-Up($port) {
  try { Invoke-WebRequest -UseBasicParsing "http://127.0.0.1:$port/" -TimeoutSec 3 | Out-Null; $true }
  catch { $false }
}

if (-not (Test-Up 3001)) {
  Start-Process node -ArgumentList "server/dist/index.js" -WorkingDirectory "$root\tools\freellmapi" `
    -RedirectStandardOutput "$root\tools\freellmapi\server.out.log" `
    -RedirectStandardError "$root\tools\freellmapi\server.err.log" -WindowStyle Hidden
  Write-Output "FreeLLMAPI starting on http://127.0.0.1:3001"
} else { Write-Output "FreeLLMAPI already up on :3001" }

if (-not (Test-Up 20128)) {
  # OmniRoute needs Node >=22.22.2 (engines) — use the portable runtime in tools\node-runtime.
  $nodeDir = Get-ChildItem "$root\tools\node-runtime\node-v*-win-x64" -Directory -ErrorAction SilentlyContinue | Sort-Object Name -Descending | Select-Object -First 1
  $nodeExe = if ($nodeDir) { Join-Path $nodeDir.FullName "node.exe" } else { "node" }
  if ($nodeDir) { $env:PATH = "$($nodeDir.FullName);$env:PATH" }
  $env:NODE_OPTIONS = "--max-old-space-size=8192"
  if (Test-Path "$root\tools\omniroute\.next\standalone\server.js") {
    Start-Process $nodeExe -ArgumentList ".next/standalone/server.js" -WorkingDirectory "$root\tools\omniroute" `
      -RedirectStandardOutput "$root\tools\omniroute\server.out.log" `
      -RedirectStandardError "$root\tools\omniroute\server.err.log" -WindowStyle Hidden
  } elseif (Test-Path "$root\tools\omniroute\.next\BUILD_ID") {
    Start-Process $nodeExe -ArgumentList "scripts/dev/run-next.mjs","start" -WorkingDirectory "$root\tools\omniroute" `
      -RedirectStandardOutput "$root\tools\omniroute\server.out.log" `
      -RedirectStandardError "$root\tools\omniroute\server.err.log" -WindowStyle Hidden
  } else {
    # No production build yet: run the dev server via the log-safe wrapper
    # (webpack mode + 8GB heap via NODE_OPTIONS), logs in tools\omniroute\server\dev.log
    Start-Process $nodeExe -ArgumentList "scripts/dev/run-dev-logged.mjs" -WorkingDirectory "$root\tools\omniroute" `
      -RedirectStandardOutput "$root\tools\omniroute\server.out.log" `
      -RedirectStandardError "$root\tools\omniroute\server.err.log" -WindowStyle Hidden
  }
  Write-Output "OmniRoute starting on http://127.0.0.1:20128 (first compile can take a few minutes)"
} else { Write-Output "OmniRoute already up on :20128" }
