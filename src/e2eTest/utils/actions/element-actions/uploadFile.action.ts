import { expect, Page } from '@playwright/test';
import path from 'path';
import { actionData, actionRecord, IAction } from '@utils/interfaces/action.interface';
import { performAction, performValidation } from '@utils/controller';
import { isWelshSession } from '@utils/common/language.utils';
import { uploadYourDocuments } from '@data/index.selector.lr';
import { SHORT_TIMEOUT, VERY_LONG_TIMEOUT, VERY_SHORT_TIMEOUT } from 'playwright.config';

export const MAX_UPLOAD_BACKOFF = 180000;
export const MAX_CUMULATIVE_BACKOFF = 60000;
export const UPLOAD_GAP = 2000;
export const POST_UPLOAD_SETTLE = 2000;

// Module-level: shared with uploadADocument, which uses the same XUI session.
let lastUploadCompletedAt = 0;

export function markUploadCompleted(): void {
  lastUploadCompletedAt = Date.now();
}

const RATE_LIMIT_TEXT = 'Your request was rate limited. Please wait a few seconds before retrying your document upload';

export function rateLimitBanner(page: Page) {
  return page.locator(`label:text-is("${RATE_LIMIT_TEXT}"), span:text-is("${RATE_LIMIT_TEXT}")`);
}

export async function waitForUploadWindow(page: Page): Promise<void> {
  if (lastUploadCompletedAt === 0) {
    return;
  }
  const remaining = UPLOAD_GAP - (Date.now() - lastUploadCompletedAt);
  if (remaining > 0) {
    await page.waitForTimeout(remaining);
  }
}

export class UploadFileAction implements IAction {
  async execute(page: Page, action: string, files: actionData | actionRecord): Promise<void> {
    // Normalised: an array reaching path.resolve throws, and a `files`-less object uploads nothing.
    const list = this.toFileList(files);
    if (list.length === 0) {
      console.warn(`[uploadFile] no file to upload — received ${JSON.stringify(files)}; skipping`);
      return;
    }
    for (const file of list) {
      await this.uploadFile(page, file);
    }
  }

  private toFileList(files: actionData | actionRecord): string[] {
    if (typeof files === 'string') {
      return [files];
    }
    if (Array.isArray(files)) {
      return files.map(String);
    }
    if (typeof files === 'object' && files !== null && 'files' in files) {
      const inner = (files as actionRecord).files;
      if (typeof inner === 'string') {
        return [inner];
      }
      if (Array.isArray(inner)) {
        return inner.map(String);
      }
    }
    return [];
  }

  private async waitForUploadToFinish(inWelsh: boolean): Promise<void> {
    await performValidation('waitUntilElementDisappears', 'Uploading...');
    if (inWelsh) {
      // XUI shows the English text first, then swaps in the translation.
      await performValidation('waitUntilElementDisappears', 'Uploading... [Translation in progress]');
      await performValidation('waitUntilElementDisappears', 'Uwchlwytho...');
    }
  }

  private async uploadFile(page: Page, file: string): Promise<void> {
    const fileInput = page.locator('input[type="file"].form-control.bottom-30');
    const inWelsh = await isWelshSession(page);
    const addNewButton = inWelsh ? uploadYourDocuments.addNewButton : 'Add new';
    const countBeforeClick = await fileInput.count();
    // The console truncates assertion values, so log the full error and page state.
    try {
      await performAction('clickButton', addNewButton);
    } catch (error) {
      const addNewCount = await page.getByRole('button', { name: addNewButton }).count().catch(() => -1);
      const heading = await page.locator('h1').first().innerText().catch(() => '<no heading>');
      const message = error instanceof Error ? `${error.message}\n${error.stack ?? ''}` : String(error);
      console.warn(`[uploadFile] "Add new" failed for "${file}" on page "${heading}" with `
        + `${addNewCount} "Add new" button(s) present:\n${message.slice(0, 1500)}`);
      throw error;
    }
    // A click that registered but rendered no new input is retried once the row count is known.
    await expect(async () => {
      const currentCount = await fileInput.count();
      if (currentCount === 0) {
        await performAction('clickButton', addNewButton);
        await expect(fileInput.first()).toBeVisible({ timeout: SHORT_TIMEOUT });
      } else {
        await expect(fileInput).toHaveCount(countBeforeClick + 1);
        await expect(fileInput.nth(countBeforeClick)).toBeVisible({ timeout: SHORT_TIMEOUT });
      }
    }).toPass({
      timeout: VERY_LONG_TIMEOUT,
    });
    const filePath = path.resolve(__dirname, '../../../data/inputFiles', file);
    await waitForUploadWindow(page);
    let timeout = UPLOAD_GAP;
    // Nothing dismisses these banners, so only a NEW one belongs to this upload.
    const bannersBefore = await rateLimitBanner(page).count();
    await fileInput.last().setInputFiles(filePath);
    await this.waitForUploadToFinish(inWelsh);
    // "Uploading..." going does not mean CCD has committed the row.
    await page.waitForTimeout(POST_UPLOAD_SETTLE);
    markUploadCompleted();
    const rateLimit = rateLimitBanner(page);
    // Budget the total backoff, not the attempt count: a doomed upload then fails in ~1m, not 7.
    let backoffSpent = 0;
    while (backoffSpent < MAX_CUMULATIVE_BACKOFF) {
      // A NEW banner means this upload was throttled; the count does not poll, so allow the render.
      await page.waitForTimeout(VERY_SHORT_TIMEOUT);
      if ((await rateLimit.count()) <= bannersBefore) {
        return;
      }
      // Clamped to the remaining budget, or the last retry overshoots it.
      timeout = Math.min(timeout * 2, MAX_UPLOAD_BACKOFF, MAX_CUMULATIVE_BACKOFF - backoffSpent);
      backoffSpent += timeout;
      await page.waitForTimeout(timeout);
      await fileInput.last().setInputFiles(filePath);
      await this.waitForUploadToFinish(inWelsh);
      markUploadCompleted();
    }
    await expect(rateLimit, 'upload was still rate limited after retrying with backoff')
      .toHaveCount(bannersBefore);
  }
}
