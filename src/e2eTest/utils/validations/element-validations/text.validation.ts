import { Page, expect } from '@playwright/test';
import { IValidation, validationRecord } from '@utils/interfaces';
import { exactTextWithOptionalWhitespaceRegex } from '@utils/common/string.utils';
import { readPageHeading } from '@utils/common/locator.utils';

export class TextValidation implements IValidation {
  async validate(page: Page, validation: string, fieldName: string, data: validationRecord): Promise<void> {
    const validationsMap = new Map<string, () => Promise<void>>([
      ['link', () => this.linkValidation(page, data)],
      ['text', () => this.textValidation(page, data)],
    ]);
    const validationToPerform = validationsMap.get(validation);
    if (!validationToPerform) throw new Error(`No action found for '${validation}'`);
    await validationToPerform();
  }

  private async textValidation(page: Page, data: validationRecord): Promise<void> {
    switch (data.elementType) {
      case 'heading':
        data.elementType = 'h1.govuk-heading-l';
        break;
      case 'subHeader':
        data.elementType = 'h3';
        break;
      case 'subHeading':
        data.elementType = 'h2';
        break;
      case 'paragraph':
        data.elementType = 'p';
        break;
      case 'inlineText':
        data.elementType = 'span';
        break;
      case 'listItem':
        data.elementType = 'li';
        break;
      case 'tableElement':
        data.elementType = 'div';
        break;
      case 'link':
        data.elementType = 'a';
        break;
      case 'hintText':
        data.elementType = 'span.govuk-hint'
        break;
      case 'containerText': {
        const locator = page.locator('.govuk-details__text');
        await expect(locator).toContainText(String(data.text));
        return;
      }
      case 'warningText':
        const locator = page.locator('.govuk-warning-text__text').filter({ visible: true }).first();
        await locator.waitFor({ state: 'visible' });
        const actualText = (await locator.textContent())
          ?.replace(/^Warning\s*/, '')
          .trim();
        expect(actualText).toBe(data.text);
        return;
      }
      case 'confirmationText': {
        await expect(
          page.getByRole('heading', { name: String(data.text) })
        ).toBeVisible();
        return;
      }
    }
    const text = String(data.text);
    const locator = data.elementType === 'p'
      ? page.getByText(text, { exact: true }).filter({ visible: true }).first()
      : page.locator(`${data.elementType}:text-is("${data.text}")`).filter({ visible: true }).first();
    try {
      await locator.waitFor({ state: 'visible' });
    } catch (error) {
      const heading = await readPageHeading(page).catch(() => '');
      const sample = (await page.locator(String(data.elementType)).filter({ visible: true })
        .allInnerTexts().catch(() => []))
        .map(s => s.replace(/\s+/g, ' ').trim())
        .filter(Boolean)
        .slice(0, 5);
      console.warn(`[text] expected ${data.elementType} "${text}" but it never appeared`
        + `${heading ? ` on page "${heading}"` : ''}`
        + `${sample.length ? `; visible ${data.elementType} text: ${sample.map(s => `"${s.slice(0, 80)}"`).join(', ')}` : `; no visible ${data.elementType} elements`}`);
      throw error;
    }
    const actual = await locator.innerText();
    const normalized = (s: string) => (s ?? '').replace(/\s+/g, ' ').trim();
    expect(normalized(actual ?? ''), `Expected text "${text}"`).toBe(normalized(text));
  }

  private async linkValidation(page: Page, data: validationRecord): Promise<void> {
    const text = data?.text != null ? String(data.text) : '';
    if (!text) throw new Error('Link validation requires data: { text: "link text" }');
    const locator = page
      .locator('xpath=//a[not(ancestor::*[@hidden])]')
      .filter({ hasText: exactTextWithOptionalWhitespaceRegex(text) })
      .filter({ visible: true })
      .first();
    await locator.scrollIntoViewIfNeeded();
    await locator.waitFor({ state: 'visible' });
  }
}
