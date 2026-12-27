// Prints the FreeLLMAPI unified API key from its local SQLite DB.
// Usage: node tools/claim-freellmapi-key.cjs [dbPath]
const path = require('path');
const { createRequire } = require('module');

const base = path.join(__dirname, 'freellmapi');
const dbPath = process.argv[2] || path.join(base, 'server', 'data', 'freeapi.db');
const requireFromBase = createRequire(path.join(base, 'package.json'));
const Database = requireFromBase('better-sqlite3');
const db = new Database(dbPath, { readonly: true });
const row = db
  .prepare("SELECT value FROM settings WHERE key = 'unified_api_key'")
  .get();
if (!row) {
  console.error('No unified_api_key setting found (server not initialized yet?)');
  process.exit(1);
}
console.log(row.value);
