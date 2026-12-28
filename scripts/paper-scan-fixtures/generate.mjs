#!/usr/bin/env node
// Builds the scanned N5 + N119 fixtures and their expected values.
//   node generate.mjs [scenario ...] [--dpi 200] [--clean]
// --clean also writes the filled forms before scanning to out/<name>.clean.pdf, for checking the fill.
import fs from 'node:fs';
import path from 'node:path';
import { fileURLToPath } from 'node:url';
import { PDFDocument } from 'pdf-lib';
import fontkit from '@pdf-lib/fontkit';
import { FORMS } from './lib/forms.mjs';
import { fillForm, expectedFor } from './lib/fill.mjs';
import { addArrearsSchedule } from './lib/schedule.mjs';
import { scan } from './lib/scan.mjs';
import { seeded } from './lib/random.mjs';
import { SCENARIOS } from './scenarios.mjs';
import { SOURCES } from './lib/sources.mjs';

const here = path.dirname(fileURLToPath(import.meta.url));
const repo = path.resolve(here, '../..');
const outDir = path.join(repo, 'src/test/resources/paper-scans');
const cache = path.join(here, 'cache');

const args = process.argv.slice(2);
const flag = (name) => args.includes(name);
const option = (name, fallback) => {
  const i = args.indexOf(name);
  return i >= 0 ? args[i + 1] : fallback;
};
const dpi = Number(option('--dpi', 200));
const wanted = args.filter((a, i) => !a.startsWith('--') && !(args[i - 1] ?? '').startsWith('--dpi'));

const sourceFile = (id) => {
  const file = path.join(cache, SOURCES[id].file);
  if (!fs.existsSync(file)) throw new Error(`${file} is missing; run "npm run download" first`);
  return fs.readFileSync(file);
};

async function build(scenario) {
  const rng = seeded(scenario.name);
  const handFont = sourceFile('KALAM');
  const merged = await PDFDocument.create();
  merged.registerFontkit(fontkit);
  const questions = {};
  let scanPage = 1;

  for (const part of ['n5', 'n119']) {
    const formId = scenario.forms[part];
    const catalogue = FORMS[formId];
    const drawn = await fillForm({
      bytes: sourceFile(formId),
      catalogue,
      values: scenario[part],
      style: scenario.style,
      rng,
      handFont,
    });
    const filled = await PDFDocument.load(await drawn.save());
    const pages = await merged.copyPages(filled, filled.getPageIndices());
    pages.forEach((p) => merged.addPage(p));
    Object.assign(questions, expectedFor(catalogue, scenario[part], scanPage));
    scanPage += pages.length;
  }

  const attachments = [];
  if (scenario.schedule) {
    await addArrearsSchedule(merged, scenario.schedule, { style: scenario.style, rng, handFont });
    attachments.push({
      scanPage,
      kind: 'rent arrears schedule',
      title: scenario.schedule.title,
      columns: ['Date', 'Description', 'Amount due (£)', 'Amount paid (£)', 'Balance (£)'],
      rows: scenario.schedule.rows,
      closingBalance: scenario.schedule.rows.at(-1).balance,
    });
    scanPage += 1;
  }

  const clean = await merged.save();
  if (flag('--clean')) {
    fs.mkdirSync(path.join(here, 'out'), { recursive: true });
    fs.writeFileSync(path.join(here, 'out', `${scenario.name}.clean.pdf`), clean);
  }
  const scanned = await scan(clean, { dpi, rng, producer: 'paper-scan-fixtures (simulated scanner)', scannedOn: new Date(`${scenario.scannedOn}T09:30:00Z`) });
  fs.writeFileSync(path.join(outDir, `${scenario.name}.pdf`), scanned);

  const expected = {
    scan: `${scenario.name}.pdf`,
    description: scenario.description,
    forms: Object.fromEntries(Object.entries(scenario.forms).map(([k, id]) => [k, { id, version: SOURCES[id].version, url: SOURCES[id].url }])),
    pages: scanPage - 1,
    handwritten: scenario.style === 'hand',
    outcome: scenario.outcome,
    questions,
    attachments,
    ...(scenario.notes ? { notes: scenario.notes } : {}),
  };
  fs.writeFileSync(path.join(outDir, `${scenario.name}.expected.json`), `${JSON.stringify(expected, null, 2)}\n`);
  const kb = Math.round(scanned.length / 1024);
  console.log(`${scenario.name}: ${scanPage - 1} pages, ${kb} KB${kb > 4096 ? ' (over 4 MB)' : ''}`);
}

fs.mkdirSync(outDir, { recursive: true });
const chosen = wanted.length ? SCENARIOS.filter((s) => wanted.includes(s.name)) : SCENARIOS;
if (wanted.length && chosen.length !== wanted.length) {
  throw new Error(`unknown scenario; choose from ${SCENARIOS.map((s) => s.name).join(', ')}`);
}
for (const s of chosen) await build(s);
