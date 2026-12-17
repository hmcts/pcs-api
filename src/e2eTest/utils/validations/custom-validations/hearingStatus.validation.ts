import { expect, Page } from '@playwright/test';
import { IValidation, validationData, validationRecord } from '@utils/interfaces';
import { MEDIUM_TIMEOUT } from '../../../playwright.config';

export class HearingStatusValidation implements IValidation {
  async validate(page: Page, validation: string, fieldName: string, data?: validationData | validationRecord): Promise<void> {
    const expected = (Array.isArray(data) ? data : [data ?? fieldName]).map(status => String(status).trim());
    const statusBadges = page.locator('table.govuk-table td strong').filter({ visible: true });

    await expect(async () => {
      const shown = (await statusBadges.allInnerTexts()).map(text => text.replace(/\s+/g, ' ').trim());
      expect(shown.some(status => expected.includes(status)),
        `Expected a hearing with status ${expected.join(' or ')}; Hearings tab shows: ${shown.join(', ') || 'no hearings'}`)
        .toBe(true);
    }).toPass({ timeout: MEDIUM_TIMEOUT });
  }
}
