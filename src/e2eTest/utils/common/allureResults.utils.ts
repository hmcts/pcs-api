import fs from 'fs';
import path from 'path';

const ALLURE_RESULTS_DIR = path.join(__dirname, '../../allure-results');

/**
 * Empties allure-results before a local run so the generated report only contains the current run.
 * Skipped on CI, where Jenkins removes the directory itself. The directory is kept because the
 * allure-playwright reporter may already have created it before global setup runs.
 */
export function clearStaleAllureResults(): void {
  if (process.env.CI || !fs.existsSync(ALLURE_RESULTS_DIR)) {
    return;
  }

  const entries = fs.readdirSync(ALLURE_RESULTS_DIR);
  for (const entry of entries) {
    fs.rmSync(path.join(ALLURE_RESULTS_DIR, entry), { recursive: true, force: true });
  }

  console.log(`✅ Cleared ${entries.length} stale Allure result file(s)`);
}
