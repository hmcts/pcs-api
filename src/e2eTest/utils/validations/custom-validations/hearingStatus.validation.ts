import { expect, Page } from '@playwright/test';
import { IValidation, validationData, validationRecord } from '@utils/interfaces';
import { MEDIUM_TIMEOUT } from '../../../playwright.config';

/**
 * Checks the status badge of the hearing in the ExUI Hearings tab (the <strong> tag in the hearings table).
 * Takes one status or a list of statuses that are all acceptable. A list is needed where HMC moves the hearing
 * on without a user action (e.g. UPDATE REQUESTED -> UPDATE SUBMITTED once List Assist acknowledges it).
 */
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
