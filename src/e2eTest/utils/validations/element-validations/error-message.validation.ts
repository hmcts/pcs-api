import {Page, expect} from '@playwright/test';
import {IValidation, validationRecord} from '../../interfaces/validation.interface';
import {MEDIUM_TIMEOUT} from '../../../playwright.config';

/**
 * Bounded rather than inheriting the 30s global `expect` default, which does not fit inside the
 * 60s `toPass` loops that wrap a click plus this validation.
 */
const ERROR_RENDER_TIMEOUT = MEDIUM_TIMEOUT;

export class ErrorMessageValidation implements IValidation {
  async validate(page: Page, validation: string, fieldName: string, error: string | validationRecord): Promise<void> {
    let errorMessage;
    if (typeof error === 'string') {
      // CCD pages render `a.validation-error`; GOV.UK-styled pages (e.g. Record warrant return) render a plain link in the error summary.
      errorMessage = page.locator(`
        a.validation-error:text-is("${error}"),
        .govuk-error-summary li a:text-is("${error}"),
        [role="alert"] li a:text-is("${error}")
      `).first();
    } else {
      errorMessage = page.locator(`
        h3.error-summary-heading:text-is("${error.header}") + p:text-is("${error.message}"),
        h3.error-summary-heading:text-is("${error.header}") ~ #errors li:text-is("${error.message}"),
        h2#error-summary-title:text-is("${error.header}") ~ div ul li a:text-is("${error.message}"),
        h3#edit-case-event_error-summary-heading ~ ul li:text-is("${error.message}"),
        :is(h2, h3):text-is("${error.header}") ~ *:text-is("${error.message}"),
        :is(h2, h3):text-is("${error.header}") ~ * *:text-is("${error.message}")
      `).first();
    }
    await expect(errorMessage).toBeVisible({ timeout: ERROR_RENDER_TIMEOUT });
  }
}
