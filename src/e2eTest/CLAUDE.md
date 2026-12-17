# PCS e2e tests (Playwright + TypeScript)

UI and API end-to-end tests for PCS (Possession Claims) against ExUI / Manage Case.
Framework docs: `test-README.md`. Run everything from `src/e2eTest/` with `yarn`.

## How specs are written here

- Do not call Playwright `page.click/fill` directly in specs. Go through the controller:
  `performAction('<name>', ...)` / `performValidation('<name>', ...)`.
  - Generic specs: `initializeExecutor(page)` from `@utils/controller`.
  - Case management specs also need `initializeCMExecutor(page)` from `@utils/controller-caseManagement`
    (it resolves LaunchDarkly-flagged values before running the action).
- Action/validation names must exist in `utils/registry/action.registry.ts` / `validation.registry.ts`.
  Search the registry before inventing a new one; if you add one, implement `IAction`/`IValidation` and register it.
- Page text, headers and error messages live in `data/page-data/` and `data/page-data-figma/` — never hard-code UI strings in specs.
- API payloads live in `data/api-data/` (import from `@data/api-data`). Set up cases via API
  (`createCaseAPI` → `submitCaseAPI` → `updatePaymentAPI`) rather than through the UI, unless the UI journey is the thing under test.
- Wrap each Given/When/Then in `test.step('...')`.
- `afterEach`: clean up (`deleteCaseRole` when `caseInfo.id` is set) and call `PageContentValidation.finaliseTest()`.
- Use the path aliases (`@utils`, `@data`, `@config`) not relative `../../` imports.
- Timeouts: use the constants exported from `playwright.config.ts` (`SHORT_TIMEOUT`, `LONG_TIMEOUT`, ...), never magic numbers.

## Tags

- `tag` must be an array of separate strings: `tag: ['@SR', '@regression']`.
  **Wrong:** `tag: ['@SR, @regression']` — that is one tag and `--grep '@regression'` will not match it as intended.
- Suite tags map to yarn scripts in `package.json` (`@PR`, `@regression`, `@CM`, `@SR`, `@HO`, `@BM`, `@MAC`, `@CC`, `@enforcement`, `@noticeOfChange`, `@nightly`).
- Add the Jira ticket as an annotation: `{ type: 'jira', description: 'https://hmcts.atlassian.net/browse/HDPI-XXXX' }`.

## Feature flags (LaunchDarkly)

- Flag keys are in `LD_FLAGS` (`utils/actions/custom-actions/launchDarkly.action.ts`). Add new keys there, don't use raw strings.
- To skip a whole test when a feature is off: `await performAction('skipTestIfFlagOff', LD_FLAGS.X)` in `beforeEach`,
  **before** any case creation, so no API calls run for skipped tests.
- For values that differ by flag state use `whenLdFlag(LD_FLAGS.X, { on, off })` and `resolveLdFlagged(...)`.
- When a flag guards a feature, consider a flag-OFF test too (see `tests/tests-enforcement/enforcement.featureFlagOff.spec.ts`).

## Running

```bash
yarn test:pr                                   # @PR tests, chrome
npx playwright test --list --project=chrome tests/<area>/<file>.spec.ts    # quick compile/discovery check, no env needed
E2E_WORKERS=1 npx playwright test --project=chrome tests/<area>/<file>.spec.ts
E2E_WORKERS=1 npx playwright test --project=chrome --grep '@SR'
```
Use `--project=chrome` with `=` — with a space, a following file path is parsed as another project name.
Needs `ENVIRONMENT` (aat/demo/...) or `MANAGE_CASE_BASE_URL`, plus `DATA_STORE_URL_BASE` and `CASE_API_URL` — see `test-README.md` §7.

## Git hygiene

- **Never commit test output**: `e2e-output/`, `test-results/`, `allure-results/`, `.last-run.json`, screenshots, `video.webm`, `error-context.md`.
  `src/e2eTest/e2e-output/` is not covered by `.gitignore` — check `git status` and stage files explicitly, not `git add -A`.
- Commit messages start with the Jira key: `HDPI-1234: <what changed>`.

## Triaging failures

- A 5xx from `ccd-persistence` / preview `pcs-api-pr-*` URLs during `submitCaseAPI` is an environment/backend problem, not a locator problem —
  report it rather than "fixing" selectors or adding retries.
- Read `error-context.md` for the failing step and page snapshot before changing code.
