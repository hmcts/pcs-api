---
name: write-e2e-test
description: Write, extend, review or fix a Playwright e2e spec in src/e2eTest for PCS (enforcement, case management, gen apps, make a claim, etc.), including automating a Jira story, feature-flag guards, tags and Jira annotations. Use when asked to automate a Jira ticket / scenario, add a test, review test code, or fix a failing e2e test.
---

# Writing a PCS e2e test

`src/e2eTest/CLAUDE.md` holds the conventions — read it first, especially **Spec vs Action**. This is the workflow.

## 1. Read the reference implementation
- Open the nearest **Enforcement** spec and its actions (`tests/tests-enforcement/`, `utils/actions/custom-actions/custom-actions-enforcement/`)
  and, for event-based journeys, the matching **Case Management** spec. Copy their structure — don't design your own.

## 2. Analyse the Jira story
- Get the Jira key (HDPI-XXXX) and the full acceptance criteria. If not given, ask.
- Map each AC to: the application **page(s)** involved, and the **scenario/test** that will cover it.
- List anything ambiguous or missing (e.g. button state, validation text, which user) and **ask** — don't assume requirements.
- By default out of scope for automation, unless the story or the user says otherwise: **DB / back-end state checks** (e.g. "change the state to X") and **accessibility ACs**.
  Automate only the UI-visible part of such an AC (e.g. an event no longer offered) and mark the rest as out of scope in the `ac` annotation.

## 3. Find what already exists
- Search the registries (generic + area: `registry-enforcement/`, `registry-caseManagement/`) for actions/validations per page.
- Search `data/page-data*` for each page's text; `data/api-data` for API setup.
- Error messages: reuse the `errorValidation<Page>Page` + `inputErrorValidation` pattern — never a new error-check method.
- Existing action in another area → call it via that area's controller (`performAction as performCMAction`), never register it in your registry or duplicate it.

## 4. Present the plan and wait for approval
Before editing, show: ACs → tests table, the step list per test, page actions reused vs new, files to be changed
(and confirm untouched ones), open questions. Do not modify files until the user approves.

## 5. Implement
- **Spec:** scenarios, every Given/When/Then as `test.step`, inputs from page/API data passed to actions, scenario-level validations.
  One `test(...)` per scenario/AC group. `{ tag: ['@Area', '@regression'], annotation: [{ type: 'jira', description: `The corresponding jira ticket : <full jira url>` }, { type: 'ac', description: '...' }] }` — tags are separate array items.
- **Actions:** one method per page — validate page content, enter inputs from the `actionRecord`, click the button, check `nextPage`.
  No `test.step`, no Given/When/Then, no multi-page journeys inside actions.
- Switching user: in the spec with `clearBrowserSession` + `login` (CLAUDE.md "Switching user"), never `signOut` on the shared storageState, never inside an action.
- Before writing any step, find how an existing Enforcement / Case Management spec already does the same thing and copy it — don't invent a mechanism.
- Preconditions that aren't under test: API actions (`enterBreathingSpaceAPI`, `updateCaseStateAPI`, ...).

## 6. Self-review before reporting
- [ ] No `test.step` / scenario logic in any action file you touched.
- [ ] Each page used has exactly one page-level action; no private helpers wrapping scenario steps.
- [ ] No duplicated validations or error-check methods; existing actions reused.
- [ ] Every AC is covered by a named step; gaps are listed.
- [ ] No hard-coded UI strings in specs; tags/annotations in the standard format.
- [ ] Only the files in the approved plan changed.

## 7. Verify
```bash
cd src/e2eTest
npx playwright test --list --project=chrome tests/<area>/<file>.spec.ts   # loads modules + discovers, no env needed; must not say 'Total: 0 tests'
npx tsc --noEmit -p . --ignoreDeprecations 6.0 | grep <your files>       # full type check; repo has unrelated existing errors
E2E_WORKERS=1 npx playwright test --project=chrome tests/<area>/<file>.spec.ts
```
- Use `--project=chrome` (with `=`): with a space, a following file path is treated as another project name.
- If it fails, read `test-results/**/error-context.md` first. Backend 5xx on submit = environment issue; report it, don't patch around it.
- If the env vars needed to run aren't set, say so — don't claim the test passes.

## 8. Report — no Git
- Do **not** stage, commit, push, branch or open PRs. The user does all Git operations.
- Report: files changed, ACs → steps coverage, actions reused vs added, how it was verified (and what wasn't run), open questions.

## 9. Keep these instructions current
When the user gives a correction or a new convention that should apply to future tasks, propose and (once approved) add it
to `src/e2eTest/CLAUDE.md` and/or this file, so the same mistake isn't repeated.

## Story checklist (learned on HDPI-6345 Lift breathing space)
Work through this for every story. Examples in brackets are from Lift breathing space.

### Before writing code
- [ ] Read CLAUDE.md and this file; open the nearest Enforcement spec/actions (Case Management for event journeys).
- [ ] Get the full Jira story; map each AC → page → test.
- [ ] Mark default out-of-scope items: DB/back-end state checks, accessibility, cross-browser, content owned by another story (Lift confirmation content → HDPI-6347; names → HDPI-9527).
- [ ] List anything unclear and ask the BA (Lift: Previous hidden or disabled? "Continue" or "Save and continue"?).
- [ ] When unsure what a screen does, check the backend event (states it's offered in, what submit changes, what Cancel leaves untouched).

### Find what already exists
- [ ] Search the generic, area and Case Management registries; page data for screen text; API data for setup (`enterBreathingSpaceAPI`).
- [ ] Other area's action → call it via that area's controller (`performCMAction`); never register it in your registry.
- [ ] Error messages → `inputErrorValidation` + `errorValidation<Page>Page`; pages with no inputs need none.
- [ ] Present the plan (ACs → tests, steps, actions reused/new, **every file to change, and wording for any doc change**) and wait for approval.

### Spec file
- [ ] One `test(...)` per scenario/AC group; every Given/When/Then is a `test.step` with the AC number in its name.
- [ ] Data from page data / API data, no hard-coded screen text; preconditions via API unless the UI journey is under test.
- [ ] Scenario checks in the spec: event offered/not offered (`dropdownOption`), landing page (`mainHeader`), Summary tab values (`formLabelValue`, `elementNotToBeVisible`).
- [ ] Switch user in the spec: `CYAStore.getInstance().clearAll()` → lenient `clearBrowserSession` (from `caseTabs.spec.ts`) → `navigateToUrl` → cookie banner → `login` → cookie banner → case URL. Never `signOut`, never a new browser context.
- [ ] Before checking the event list after a change, reload the case (case list URL, then the case URL).
- [ ] `tag: ['@enforcement', '@regression']`; annotations `jira` (`The corresponding jira ticket : <url>`) and `ac` (covered + out of scope and why).
- [ ] `beforeEach`: executors (incl. `initializeCMExecutor` if Case Management actions are used) + API setup. `afterEach`: clean-up + `finaliseTest()`.

### Action file
- [ ] One method per page in the area's main action file (`enforcement.action.ts`); `(data: actionRecord, page: Page)`, no JSDoc, no return types; add to `actionsMap` and register it.
- [ ] Validate page content: header, `Case number: …`, `Property address: …`, question, displayed value.
- [ ] Single exit → end with `reTryOnCallBackError(button, nextPage)`. Multi-exit (Save and continue / Cancel) → validation-only action; the spec continues or cancels.
- [ ] Confirmation screen → validate only; the spec clicks "Close and Return".
- [ ] Direct Playwright only where no shared check exists (Lift: disabled Previous, no editable inputs).
- [ ] No `test.step`, logins, journeys or scenario logic in actions.

### Learned from the Lift run
- [ ] "Close and Return" goes back to the **previous tab**, not always Summary — don't assert a fixed tab.
- [ ] Confirmation text: exact match on what the screen really shows; check `error-context.md` / screenshot when unsure.
- [ ] Read-only screens: assert no inputs, and disabled buttons where the BA agreed.
- [ ] Cancel / no save: prove it indirectly — reload, event still offered, Summary values unchanged.
- [ ] Reuse an existing page-data value rather than adding one to another story's file (Lift: `notProvidedTypeDynamic`).

### Verify
- [ ] `--list --project=chrome <spec>` is not "Total: 0 tests"; `tsc --ignoreDeprecations 6.0` has no errors in your files.
- [ ] Play-button settings point at the right preview env and it responds.
- [ ] Run the new spec, any other tests you changed, and the full area suite; only known failures remain.
- [ ] On failure read `e2e-output/test-results/**/error-context.md` + screenshot first. Backend 5xx = environment. Wrong page/tab = confirm app behaviour with the BA before "fixing" the test.

### Before PR
- [ ] Every AC covered or marked out of scope in the annotation; only planned files changed; no unused page-data fields.
- [ ] Stage files explicitly (never `git add -A`); don't stage `.metals/`, `.vscode/settings.json`, `e2e-output/` (and CLAUDE.md / SKILL.md only on the branch meant for them).
- [ ] Commit message starts with the Jira key.
- [ ] Ask the BA to update story wording that differs from the agreed app behaviour.
- [ ] Update the PR description and reply to the reviewer.
