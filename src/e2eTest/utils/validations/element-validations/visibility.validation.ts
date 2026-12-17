import {Page, expect, Locator} from '@playwright/test';
import {IValidation, validationData} from '@utils/interfaces';
import {MEDIUM_TIMEOUT} from '../../../playwright.config';

export class VisibilityValidation implements IValidation {
  async validate(page: Page, validation: string, fieldName: string, data: validationData): Promise<void> {
    let element = page.locator(`label:text-is("${fieldName}"),
                                         span:text-is("${fieldName}")`);
    let selectors = fieldName == "" ? Array.isArray(data) ? data as string[] : [data as string] : [fieldName];
    let elements = selectors.map(selector => page.locator(`label:text-is("${selector}"),
                                         span:text-is("${selector}")`));

    const validationsMap = new Map<string, () => Promise<void>>([
      ['elementToBeVisible', () => this.elementToBeVisible(element)],
      ['elementNotToBeVisible', () => this.elementNotToBeVisible(elements)],
      ['waitUntilElementDisappears', () => this.waitUntilElementDisappears(element)],
      ['buttonToBeVisible', () => this.buttonToBeVisible(page, fieldName)],
      ['buttonNotToBeVisible', () => this.buttonNotToBeVisible(page, selectors)],
    ]);
    const validationToPerform = validationsMap.get(validation);
    if (!validationToPerform) throw new Error(`No action found for '${validation}'`);
    await validationToPerform();
  }

  private async elementToBeVisible(element: Locator): Promise<void> {
    await expect(element).toBeVisible();
  }

  private async elementNotToBeVisible(elements: Locator[]): Promise<void> {
    for (const element of elements) {
      await expect(element).not.toBeVisible();
    }
  }

  /** Matches <button> and links styled or announced as buttons (role="button"), by accessible name. */
  private buttonLocator(page: Page, name: string): Locator {
    return page.getByRole('button', { name, exact: true });
  }

  private async buttonToBeVisible(page: Page, name: string): Promise<void> {
    await expect(this.buttonLocator(page, name).first()).toBeVisible({ timeout: MEDIUM_TIMEOUT });
  }

  private async buttonNotToBeVisible(page: Page, names: string[]): Promise<void> {
    for (const name of names) {
      await expect(this.buttonLocator(page, name)).toHaveCount(0);
    }
  }

  /**
   * `not.toBeVisible()` polls, and like `state: .hidden.` is satisfied by hidden or absent.
   */
  private async waitUntilElementDisappears(element: Locator): Promise<void> {
    await expect(element.first()).not.toBeVisible({ timeout: MEDIUM_TIMEOUT });
  }
}
