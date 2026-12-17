# Instructions

- Following Playwright test failed.
- Explain why, be concise, respect Playwright best practices.
- Provide a snippet of code with the fix, if possible.

# Test info

- Name: test-caseManagement/caseManagement.caseWorkerSelectBreathingSpace.spec.ts >> Case management - Add E2E automation tests for Caseworker Breathing Space recording and Check Your Answers review journey >> previous on check your answers returns to enter breathing space with answers retained
- Location: tests/test-caseManagement/caseManagement.caseWorkerSelectBreathingSpace.spec.ts:174:9

# Error details

```
Error: Submission failed with status 502.Response received is [500 Internal Server Error] during [POST] to [https://pcs-api-pr-3277.preview.platform.hmcts.net/ccd-persistence/cases] [ServicePersistenceAPI#submitEvent(URI,String,String,DecentralisedCaseEvent)]: [{"timestamp":"2026-12-17T09:44:41.261+00:00","status":500,"error":"Internal Server Error","path":"/ccd-persistence/cases"}]}
```

```
TimeoutError: locator.selectOption: Timeout 40000ms exceeded.
Call log:
  - waiting for locator(':has-text("Next step") + select,\n                             :has-text("Next step") ~ select,\n                             select[name="Next step"]').first()

```

# Test source

```ts
  1  | import { Locator, Page } from '@playwright/test';
  2  | import { IAction, actionRecord } from '../../interfaces/action.interface';
  3  | import { SHORT_TIMEOUT } from '../../../playwright.config';
  4  | 
  5  | export class SelectAction implements IAction {
  6  |   async execute(page: Page, action: string, fieldName: string | actionRecord, option: string | number): Promise<void> {
  7  |     const label = typeof fieldName === 'string' ? fieldName : String(fieldName.dropdown);
  8  |     const index = typeof fieldName === 'string' ? undefined : Number(fieldName.index);
  9  |     const select = await this.resolveSelect(page, label, index);
  10 | 
  11 |     if (typeof option === 'number') {
  12 |       await select.selectOption({ index: option });
  13 |       return;
  14 |     }
> 15 |     await select.selectOption(option);
     |                  ^ TimeoutError: locator.selectOption: Timeout 40000ms exceeded.
  16 |   }
  17 | 
  18 |   /**
  19 |    * Strategies are tried in order and the first resolving to *exactly one* element wins. The
  20 |    * ordering is a safety property: on a page with two dropdowns the loose XPath fallbacks match
  21 |    * both, so `.first()` of those would pick the wrong one.
  22 |    */
  23 |   private async resolveSelect(page: Page, label: string, index?: number): Promise<Locator> {
  24 |     const siblingSelector = `:has-text("${label}") + select,
  25 |                              :has-text("${label}") ~ select,
  26 |                              select[name="${label}"]`;
  27 |     const strategies: Locator[] = [
  28 |       page.getByLabel(label, { exact: true }),
  29 |       page.locator(siblingSelector),
  30 |       page.locator(`//*[contains(normalize-space(.),"${label}")]//select`),
  31 |       page.locator(`//*[contains(normalize-space(.),"${label}")]/following::select[1]`),
  32 |     ];
  33 | 
  34 |     // count() does not poll.
  35 |     await strategies[0]
  36 |       .or(strategies[1])
  37 |       .first()
  38 |       .waitFor({ state: 'attached', timeout: SHORT_TIMEOUT })
  39 |       .catch(() => undefined);
  40 | 
  41 |     if (index !== undefined && !Number.isNaN(index)) {
  42 |       for (const strategy of strategies) {
  43 |         const visible = strategy.filter({ visible: true });
  44 |         if ((await visible.count()) > index) {
  45 |           return visible.nth(index);
  46 |         }
  47 |       }
  48 |       return strategies[1].filter({ visible: true }).nth(index);
  49 |     }
  50 | 
  51 |     for (const strategy of strategies) {
  52 |       if ((await strategy.count()) === 1) {
  53 |         return strategy;
  54 |       }
  55 |     }
  56 |     for (const strategy of strategies) {
  57 |       if ((await strategy.count()) > 0) {
  58 |         return strategy.first();
  59 |       }
  60 |     }
  61 |     return strategies[1].first();
  62 |   }
  63 | }
  64 | 
```