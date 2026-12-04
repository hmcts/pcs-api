/**
 * HDPI-6354 – Case Enters Breathing Space (caseworker)
 *
 * One continuous end-to-end journey on a single possession case:
 * Local Authority creates/pays the claim → Caseworker enters Breathing Space
 * → confirmation, Case Summary, event availability → ExUI Enforce the order check (AC04).
 *
 * Follows enforcement.spec.ts / enforcement.confirmEviction.spec.ts case-creation pattern:
 * createCaseAPI → submitCaseAPI → getDefendantDetails → updatePaymentAPI (LA storageState).
 *
 * Coverage: AC01, AC04, AC05, AC06, AC07 (+ form / invalid / CYA / Previous retention).
 * AC02 / AC03 require mutually exclusive enforcement start states on separate cases — not covered here.
 * AC08 accessibility is out of scope.
 */
import { expect, test } from '@utils/test-fixtures';
import { initializeExecutor } from '@utils/controller';
import { initializeEnforcementExecutor, performAction, performValidation } from '@utils/controller-enforcement';
import { caseInfo } from '@utils/actions/custom-actions/createCaseAPI.action';
import { defendantDetails, fieldsMap, moneyMap } from '@utils/actions/custom-actions/custom-actions-enforcement/enforcement.action';
import { PageContentValidation } from '@utils/validations/element-validations/pageContent.validation';
import { caseSummary } from '@data/index.selector.enforcement';
import { enterBreathingSpace } from '@data/page-data-figma/page-data-caseManagement-figma/enterBreathingSpace.page.data';
import { enterBreathingSpaceCaseworker } from '@data/page-data-figma/page-data-enforcement-figma/enterBreathingSpaceCaseworker.page.data';
import {
  assertBreathingSpaceSummaryDetails,
  assertCheckYourAnswers,
  assertEnterBreathingSpaceFormContent,
  assertEventAvailability,
  closeAndReturnToCaseDetails,
  continueToCheckYourAnswers,
  createPaidPossessionClaim,
  fillBreathingSpaceForm,
  loginAsExUiClaimantUser,
  loginAsHearingCentreTeamLeader,
  openCreatedCaseAsLocalAuthority,
  openCreatedCaseSummary,
  refreshCaseAndAssertEventAvailability,
  searchAndOpenCreatedCase,
  selectEnterBreathingSpaceEvent,
  signOutCurrentUser,
  submitBreathingSpaceAndAssertConfirmation,
  triggerInvalidBreathingSpaceDetailsAndAssertErrors,
} from '@utils/actions/custom-actions/custom-actions-enforcement/breathingSpaceCaseworker.action';

test.beforeEach(async ({ page }) => {
  initializeExecutor(page);
  initializeEnforcementExecutor(page);
  defendantDetails.length = 0;
  moneyMap.clear();
  fieldsMap.clear();
});

test.afterEach(async () => {
  defendantDetails.length = 0;
  moneyMap.clear();
  fieldsMap.clear();
  if (caseInfo.id) {
    await performAction('deleteCaseRole', '[CLAIMANTSOLICITOR]');
  }
  PageContentValidation.finaliseTest();
});

test.describe('[Enforcement - Breathing Space Caseworker] HDPI-6354 @nightly', async () => {
  test(
    'Caseworker enters breathing space on LA-created case - confirmation, summary, events and ExUI availability @enforcement @regression',
    {
      annotation: [
        { type: 'jira', description: 'https://hmcts.atlassian.net/browse/HDPI-6354' },
        {
          type: 'ac',
          description:
            'AC01, AC04, AC05, AC06, AC07; form content; invalid validation; Check your answers; Previous retention; Lift availability. AC02/AC03 mutually exclusive (not in this single-case journey). AC08 out of scope.',
        },
      ],
    },
    async ({ page }) => {
      let capturedCaseId = '';

      await test.step('Part A: create and open paid possession claim as Local Authority (same method as enforcement.spec.ts)', async () => {
        capturedCaseId = await createPaidPossessionClaim();
        expect(capturedCaseId).toBeTruthy();
        expect(caseInfo.id).toBe(capturedCaseId);
        expect(process.env.CASE_NUMBER).toBe(capturedCaseId);        
        await openCreatedCaseAsLocalAuthority(page);
        
        expect(caseInfo.id).toBe(capturedCaseId);
      });

      await test.step('Part B: sign out LA and open the same case as Hearing Centre Team Leader', async () => {
        await signOutCurrentUser(page);
        await loginAsHearingCentreTeamLeader(page);
        await searchAndOpenCreatedCase(page);
        expect(caseInfo.id).toBe(capturedCaseId);
        await performValidation('text', {
          elementType: 'paragraph',
          text: `Case number: ${caseInfo.fid}`,
        });
      });

      await test.step('Part C: Enter Breathing Space — availability, form, invalid then valid path, CYA, Previous, submit', async () => {
        await assertEventAvailability(page, {
          available: [caseSummary.enterBreathingSpaceEvent],
          unavailable: [enterBreathingSpaceCaseworker.liftEvent],
        });

        await selectEnterBreathingSpaceEvent(page);
        await assertEnterBreathingSpaceFormContent(page);

        // Invalid checks on this same case — must not submit the event.
        await triggerInvalidBreathingSpaceDetailsAndAssertErrors(page);

        // Correct invalid values and complete with valid data.
        await fillBreathingSpaceForm(page, {
          referenceNumber: enterBreathingSpaceCaseworker.populatedConfig.referenceNumber,
          startDate: enterBreathingSpaceCaseworker.populatedConfig.startDate,
          targetType: enterBreathingSpaceCaseworker.populatedConfig.targetType,
        });
        await continueToCheckYourAnswers(page);
        await assertCheckYourAnswers(page, {
          referenceNumber: enterBreathingSpaceCaseworker.populatedConfig.referenceNumber,
          startDateDisplay: enterBreathingSpaceCaseworker.populatedConfig.startDateCyaDisplay,
          typeDisplayText: enterBreathingSpaceCaseworker.populatedConfig.typeDisplayText,
        });

        await performAction('clickButton', enterBreathingSpaceCaseworker.previousButton);
        await performValidation('mainHeader', enterBreathingSpace.mainHeader);
        await performValidation(
          'validateInputTextValues',
          { textLabel: enterBreathingSpace.referenceNumberTextLabel },
          { expected: enterBreathingSpaceCaseworker.populatedConfig.referenceNumber }
        );
        await performValidation('radioButtonChecked', enterBreathingSpace.mentalHealthRadioOption, true);

        await continueToCheckYourAnswers(page);
        await assertCheckYourAnswers(page, {
          referenceNumber: enterBreathingSpaceCaseworker.populatedConfig.referenceNumber,
          startDateDisplay: enterBreathingSpaceCaseworker.populatedConfig.startDateCyaDisplay,
          typeDisplayText: enterBreathingSpaceCaseworker.populatedConfig.typeDisplayText,
        });

        await submitBreathingSpaceAndAssertConfirmation(page);
      });

      await test.step('Part D: Close and Return; Case Summary Breathing Space details (AC01, AC05, AC06)', async () => {
        await closeAndReturnToCaseDetails();
        expect(caseInfo.id).toBe(capturedCaseId);

        // Populated fields match submission; Expected end date is optional for Mental Health → Not provided.
        await assertBreathingSpaceSummaryDetails({
          referenceNumber: enterBreathingSpaceCaseworker.populatedConfig.referenceNumber,
          startDate: enterBreathingSpaceCaseworker.populatedConfig.startDateSummary,
          type: enterBreathingSpaceCaseworker.populatedConfig.typeDisplayText,
          expectedEndDate: enterBreathingSpaceCaseworker.notProvided,
        });

        // GET /data/internal/cases/{caseId} includes triggers[].name "Lift breathing space".
        // assertEventAvailability only reads Next step options; it does not select or click Go.
        await assertEventAvailability(page, {
          available: [enterBreathingSpaceCaseworker.liftEvent],
        });
      });

      await test.step('Part E: event dropdown after submission (AC07)', async () => {
        await assertEventAvailability(page, {
          available: [enterBreathingSpaceCaseworker.liftEvent],
          unavailable: [caseSummary.enterBreathingSpaceEvent],
        });
        await refreshCaseAndAssertEventAvailability(page, {
          available: [enterBreathingSpaceCaseworker.liftEvent],
          unavailable: [caseSummary.enterBreathingSpaceEvent],
        });
      });

      await test.step('AC04: no draft/live enforcement — Enforce the order unavailable for ExUI LA user', async () => {
        await signOutCurrentUser(page);
        await loginAsExUiClaimantUser(page);
        await openCreatedCaseSummary(page);
        expect(caseInfo.id).toBe(capturedCaseId);
        await assertEventAvailability(page, {
          unavailable: [caseSummary.enforceTheOrderEvent],
        });
      });
    }
  );
});
