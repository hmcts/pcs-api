#!/usr/bin/env node
// Downloads the official forms and the handwriting font into cache/, and checks them against the recorded hashes.
import crypto from 'node:crypto';
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { SOURCES } from './lib/sources.mjs';

const cache = path.join(path.dirname(fileURLToPath(import.meta.url)), 'cache');
fs.mkdirSync(cache, { recursive: true });

let failed = false;
for (const [id, s] of Object.entries(SOURCES)) {
  const res = await fetch(s.url);
  if (!res.ok) throw new Error(`${id}: ${s.url} returned ${res.status}`);
  const bytes = Buffer.from(await res.arrayBuffer());
  const sha = crypto.createHash('sha256').update(bytes).digest('hex');
  fs.writeFileSync(path.join(cache, s.file), bytes);
  if (sha !== s.sha256) {
    failed = true;
    console.error(`${id}: the file has changed (sha256 ${sha}); check the new version before updating lib/sources.mjs`);
  } else {
    console.log(`${id}: ${s.file} ${s.version}`);
  }
}
process.exit(failed ? 1 : 0);
