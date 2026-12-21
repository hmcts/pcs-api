import { Locator, Page } from '@playwright/test';
import { IAction, actionRecord } from '../../interfaces/action.interface';
import { SHORT_TIMEOUT } from '../../../playwright.config';

export class SelectAction implements IAction {
  async execute(page: Page, action: string, fieldName: string | actionRecord, option: string | number): Promise<void> {
    const label = typeof fieldName === 'string' ? fieldName : String(fieldName.dropdown);
    const index = typeof fieldName === 'string' ? undefined : Number(fieldName.index);
    const select = await this.resolveSelect(page, label, index);

    if (typeof option === 'number') {
      await select.selectOption({ index: option });
      return;
    }
    await select.selectOption(option);
  }

  /**
   * Strategies are tried in order and the first resolving to *exactly one* element wins. The
   * ordering is a safety property: on a page with two dropdowns the loose XPath fallbacks match
   * both, so `.first()` of those would pick the wrong one.
   */
  private async resolveSelect(page: Page, label: string, index?: number): Promise<Locator> {
    const siblingSelector = `:has-text("${label}") + select,
                             :has-text("${label}") ~ select,
                             select[name="${label}"]`;
    const strategies: Locator[] = [
      page.getByLabel(label, { exact: true }),
      page.locator(siblingSelector),
      page.locator(`//*[contains(normalize-space(.),"${label}")]//select`),
      page.locator(`//*[contains(normalize-space(.),"${label}")]/following::select[1]`),
    ];

    // count() does not poll. Wait for a *visible* match: a conditional page can keep a hidden
    // select with the same label attached (e.g. two "Return name" dropdowns, one per Outcome).
    await strategies[0]
      .or(strategies[1])
      .filter({ visible: true })
      .first()
      .waitFor({ state: 'visible', timeout: SHORT_TIMEOUT })
      .catch(() => undefined);

    if (index !== undefined && !Number.isNaN(index)) {
      for (const strategy of strategies) {
        const visible = strategy.filter({ visible: true });
        if ((await visible.count()) > index) {
          return visible.nth(index);
        }
      }
      return strategies[1].filter({ visible: true }).nth(index);
    }

    // Prefer a single visible match so a hidden same-label select is never picked.
    for (const strategy of strategies) {
      const visible = strategy.filter({ visible: true });
      if ((await visible.count()) === 1) {
        return visible;
      }
    }
    for (const strategy of strategies) {
      if ((await strategy.count()) === 1) {
        return strategy;
      }
    }
    for (const strategy of strategies) {
      if ((await strategy.count()) > 0) {
        return strategy.first();
      }
    }
    return strategies[1].first();
  }
}
