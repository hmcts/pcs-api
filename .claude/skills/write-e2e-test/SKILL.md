---
name: write-e2e-test
description: Write, extend or fix a Playwright e2e spec in src/e2eTest for PCS (case management, enforcement, gen apps, make a claim, etc.), including feature-flag guards, tags and Jira annotations. Use when asked to automate a Jira ticket / scenario, add a test, or fix a failing e2e test.
---

# Writing a PCS e2e test

Follow `src/e2eTest/CLAUDE.md` for conventions. This is the workflow.

## 1. Understand the scenario
- Get the Jira key (HDPI-XXXX) and the acceptance criteria. If not given, ask.
- Find the closest existing spec in `src/e2eTest/tests/<area>/` and copy its structure
  (imports, `beforeEach`, `afterEach`, `test.describe`). Don't start from a blank file.

## 2. Reuse before creating
- Search `utils/registry/action.registry.ts` and `validation.registry.ts` for existing actions/validations.
- Search `data/page-data/` and `data/page-data-figma/` for the page's text; add a new `*.page.data.ts` (matching neighbours) only if missing.
- Only write a new action if nothing fits: implement `IAction` in `utils/actions/custom-actions/...`, then register it.

## 3. Write the spec
- `beforeEach`: clear cookies → `initializeExecutor(page)` (+ `initializeCMExecutor(page)` for case management)
  → `skipTestIfFlagOff` if feature-flagged → create case via API → navigate → login → go to case.
- Each test: `{ tag: ['@Area', '@regression'], annotation: [{ type: 'jira', description: '<jira url>' }] }`.
  Tags are **separate array items**.
- Body: one `test.step('Given/When/Then ...')` per behaviour, using `performAction` / `performValidation` only.
- `afterEach`: `deleteCaseRole` if `caseInfo.id`, then `PageContentValidation.finaliseTest()`.

## 4. Verify
```bash
cd src/e2eTest
npx playwright test --list --project=chrome tests/<area>/<file>.spec.ts   # compiles + discovers, no env needed
E2E_WORKERS=1 npx playwright test --project=chrome tests/<area>/<file>.spec.ts
```
- Use `--project=chrome` (with `=`): `--project chrome <file>` treats the file as a second project name and errors.
- Don't use `npx tsc --noEmit` as a gate — the tsconfig currently fails on TS 6 deprecation errors unrelated to your change.
- If it fails, read `test-results/**/error-context.md` first. Backend 5xx on submit = environment issue; report it, don't patch the test around it.
- If the env vars needed to run aren't set, say so and stop at the type check — don't claim the test passes.

## 5. Before committing
- `git status`: stage only spec/data/utils source files. Never `e2e-output/`, `test-results/`, videos, screenshots, `.last-run.json`.
- Message: `HDPI-XXXX: <summary>`.
- Report back: files changed, tags used, flag guard used (if any), and the actual run result.
