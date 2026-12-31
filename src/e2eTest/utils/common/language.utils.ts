import { expect, Page } from '@playwright/test';
import * as englishData from '@data/page-data';
import * as welshData from '@data/page-data-cy';
import { caseTabLabels } from '@data/page-data-cy/caseTabLabels.page.data.cy';
import { isWelsh } from '@data/index.selector.lr';

const XUI_LANGUAGE_COOKIE = 'exui-preferred-language';

/** True once "Cymraeg" has been clicked in this session, not merely because RUN_E2E_IN_WELSH is set. */
export async function isWelshSession(page: Page): Promise<boolean> {
  if (!isWelsh) {
    return false;
  }
  // XUI scopes this cookie to the path where "Cymraeg" was clicked, so look it up for the current page.
  const cookies = await page.context().cookies(page.url());
  return cookies.some(cookie => cookie.name === XUI_LANGUAGE_COOKIE && cookie.value === 'cy');
}

/** XUI stores the language shortly after "Cymraeg" is clicked; navigating or reading labels sooner gets English. */
export async function waitForWelshSession(page: Page): Promise<void> {
  await expect.poll(() => isWelshSession(page), { message: 'XUI should switch to Welsh after clicking Cymraeg' }).toBe(true);
}

/**
 * Case page labels in the language the session is showing. For actions shared with specs that never
 * switch to Welsh: choosing by RUN_E2E_IN_WELSH alone would break those specs.
 */
export async function casePageLabels(page: Page): Promise<Pick<typeof englishData, 'caseList' | 'caseSummary' | 'home'>> {
  return (await isWelshSession(page)) ? welshData : englishData;
}

/** A case tab heading or row label in the language the session is showing; English if AAT has no Welsh for it. */
export async function caseTabLabel(page: Page, label: string): Promise<string> {
  return (await isWelshSession(page)) ? caseTabLabels[label] ?? label : label;
}

/**
 * Expected case tab answers with their labels in the session's language. compareMaps only warns when a
 * label is not on the page, so in Welsh fail here: otherwise a wrong translation would skip its check.
 */
export async function expectedCaseTabData(
  page: Page, expected: Map<string, string>, actual: ReadonlyMap<string, string>
): Promise<Map<string, string>> {
  if (!(await isWelshSession(page))) {
    return expected;
  }
  const translated = new Map([...expected].map(([label, answer]) => [caseTabLabels[label] ?? label, answer]));
  const missing = [...translated.keys()].filter(label => !actual.has(label));
  expect(missing, 'Expected labels should be shown on the Welsh case tab').toEqual([]);
  return translated;
}
