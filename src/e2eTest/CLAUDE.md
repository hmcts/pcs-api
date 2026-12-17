# PCS e2e tests (Playwright + TypeScript)

UI and API end-to-end tests for PCS (Possession Claims) against ExUI / Manage Case.
Framework docs: `test-README.md`. Run everything from `src/e2eTest/` with `yarn`.

## Reference implementation

Use the **Enforcement** specs and actions as the model for structure and style
(`tests/tests-enforcement/enforcement.spec.ts`, `utils/actions/custom-actions/custom-actions-enforcement/enforcement.action.ts`,
`enforcementErrorValidation.action.ts`). Check **Case Management** for event-based journeys.
Do not introduce a new folder structure, coding pattern or helper style. When unsure, copy what the nearest Enforcement test does.

## Spec vs Action (most important rule)

The framework does **not** use the Page Object Model. It uses **one page = one action**.

| Spec file (`tests/...spec.ts`) | Action file (`utils/actions/custom-actions/...action.ts`) |
|---|---|
| Test scenarios (`test(...)`), one per scenario / AC group | One method per application page, named after the page (e.g. `isDefendantInBreathingSpace`, `liftBreathingSpace`) |
| Every Given/When/Then as `test.step('...')` | Validates that page's content, enters the inputs, clicks the button, checks `nextPage` |
| Test data and inputs passed to actions (from `data/page-data*`, `data/api-data`) | Receives everything it needs as an `actionRecord` from the spec |
| Scenario-level checks (event offered / not offered, navigation, final state) via `performValidation` | Technical implementation, reusable across scenarios |

- **Never put `test.step`, Given/When/Then or a whole journey inside an action.** An action that logs in, opens an event, fills several pages and asserts ACs is wrong — those are spec steps.
- Don't wrap scenario steps in private action helpers (e.g. "validateEventAvailability", "reloadPage"): call `performValidation('dropdownOption', ...)` / `navigateToUrl` from the spec.
- Repeating the same step block across tests is the accepted convention (Enforcement repeats the warrant journey) — don't add a wrapper action to hide it.
- Split separate scenarios into separate `test(...)` blocks so one failure doesn't hide the remaining ACs.
- **Where actions live (Enforcement):** every Enforcement page action — claimant or caseworker (e.g. breathing space) — goes in
  `custom-actions-enforcement/enforcement.action.ts`; every Enforcement error check goes in `enforcementErrorValidation.action.ts`.
  Don't create a new action or error-validation file per feature. Follow that file's method style: `(data: actionRecord, page: Page)`,
  no JSDoc, no return type annotations.
- **Leaving a page:** a single-exit page action ends with `performAction('reTryOnCallBackError', continueButton, nextPage)`.
  A page with more than one exit (e.g. Save and continue / Cancel) gets a validation-only action (`validate<Page>Page`), and the spec
  chooses the exit: `reTryOnCallBackError(...)` to continue, or `clickButton(cancelLink)` + `performValidation('mainHeader', caseSummary.mainHeader)` to cancel.
  Cancel is never a parameter of a page action.
- **Confirmation screens:** `validate<…>Confirmation` actions only validate; the spec clicks "Close and Return to case details".

## Reuse before creating

- Action/validation names must exist in a registry: generic `utils/registry/action.registry.ts` / `validation.registry.ts`,
  or the area registry (`registry-enforcement/`, `registry-caseManagement/`, `registry-genApps/`). Search them first.
- If an action exists in another area (e.g. Case Management breathing space actions), call it through **that area's controller**,
  as `respondToClaimCitizenUploadDocuments.spec.ts` does: `import { initializeCMExecutor, performAction as performCMAction } from '@utils/controller-caseManagement'`
  and `initializeCMExecutor(page)` in `beforeEach`. **Never register another area's action class in your registry** — it creates a
  circular import (`CaseManagementAction is not a constructor`) and no existing registry does it. Never copy or rewrite the action.
- Only add a new action when no existing one covers the page: implement `IAction`, add it to the class's `actionsMap`, register it.
- Do not call Playwright `page.click/fill/expect` from specs. Inside an action, direct Playwright is acceptable only when no shared
  action/validation exists (e.g. `toBeDisabled()`, as in `enforcement.action.ts`).

### Error messages
- Never write a new error-validation method. Put `errorValidation: 'NO'` (set `'YES'` locally only), `errorValidationType` and
  `errorValidationField` in the page-data file, add an `errorValidation<PageName>Page` method in the area's
  `...ErrorValidation.action.ts` that calls `performAction('inputErrorValidation', {...})`, and call it from the spec
  before the page action (see `errorValidationIsDefendantInBreathingSpacePage`).
- Pages with no inputs need no error validation.

## Spec setup conventions

- Executors: `initializeExecutor(page)` + the area executor (`initializeEnforcementExecutor` / `initializeCMExecutor`).
  Case Management executors also resolve LaunchDarkly-flagged values.
- Page text, headers and error messages live in `data/page-data/` and `data/page-data-figma/` — never hard-code UI strings in specs.
- Preconditions via API (`createCaseAPI` → `submitCaseAPI` → `updatePaymentAPI`, `enterBreathingSpaceAPI`, `updateCaseStateAPI`)
  rather than through the UI — unless the UI journey is what the test covers.
- `afterEach`: clean up (`deleteCaseRole` when `caseInfo.id` is set) and call `PageContentValidation.finaliseTest()`.
- Use path aliases (`@utils`, `@data`, `@config`), not relative `../../` imports.
- Timeouts: the constants exported from `playwright.config.ts`, never magic numbers.

### Switching user within a test
Do it **in the spec**, exactly as `caseManagement.manageDocuments.spec.ts` and `caseTabs.spec.ts` do — never inside an action:
```ts
CYAStore.getInstance().clearAll();          // when the next user will hit a Check your answers page
await clearBrowserSession(page, context);   // local helper copied at the bottom of the spec (existing convention)
await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
await dismissCookieBanner(page, 'additional');
await performAction('login', user.hearingCenterAdmin);
await dismissCookieBanner(page, 'analytics');
await performAction('navigateToUrl', <case summary URL>);
```
- `clearBrowserSession` clears only this browser's cookies/storage, so it is safe on the shared claimant storageState.
- On the shared storageState, copy the **lenient** helper from `caseTabs.spec.ts` (`clearCookies` + `try/catch` storage clear, no
  assertions). Don't copy the version in `manageDocuments.spec.ts` that asserts zero cookies: the open ExUI page sets `XSRF-TOKEN`
  again straight away, so `expect(cookies).toHaveLength(0)` fails.
- Never `signOut` in a spec that uses the shared storageState (it ends the IDAM session other tests share), and never open a
  new browser context or switch executors from an action.
- To return to the claimant: same block with `{ email: user.localAuthorityOrg1Usr1.email, password: process.env.IDAM_PCS_USER_PASSWORD }`.
- Specs using `test.use({ storageState: undefined })` log in from `beforeEach` with the same steps.
- Calling Case Management actions from another area also needs `initializeCMExecutor(page)` in `beforeEach`.

## Scope of e2e automation

- **By default out of scope for automation, unless the story or the user says otherwise:** DB / back-end state checks (e.g. enforcement state becomes `BREATHING_SPACE`) and accessibility ACs.
  Automate the UI-visible part of an AC only (e.g. "Enforce the order" no longer offered) and say what is out of scope in the `ac` annotation.

## Tags

- `tag` must be an array of separate strings: `tag: ['@SR', '@regression']`.
  **Wrong:** `tag: ['@SR, @regression']` — that is one tag and `--grep '@regression'` will not match it as intended.
- Suite tags map to yarn scripts in `package.json` (`@PR`, `@regression`, `@CM`, `@SR`, `@HO`, `@BM`, `@MAC`, `@CC`, `@enforcement`, `@noticeOfChange`, `@nightly`).
- Add the Jira ticket and ACs as annotations, as the reference test in `enforcement.spec.ts` does:
  ``{ type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-XXXX` }`` and `{ type: 'ac', description: 'AC01, AC02' }`.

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

## Git

- **Do not commit, push, create branches, open or merge PRs** unless the user asks for that specific operation. Edit files, then
  report what changed — the user reviews and does all Git operations.
- **Never commit test output**: `e2e-output/`, `test-results/`, `allure-results/`, `.last-run.json`, screenshots, `video.webm`, `error-context.md`.
  `src/e2eTest/e2e-output/` is not covered by `.gitignore` — check `git status` and stage files explicitly, not `git add -A`.
- Commit messages start with the Jira key: `HDPI-1234: <what changed>`.

## Triaging failures

- A 5xx from `ccd-persistence` / preview `pcs-api-pr-*` URLs during `submitCaseAPI` is an environment/backend problem, not a locator problem —
  report it rather than "fixing" selectors or adding retries.
- Read `error-context.md` for the failing step and page snapshot before changing code.
