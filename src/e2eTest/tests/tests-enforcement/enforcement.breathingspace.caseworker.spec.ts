import { expect, test } from '@utils/test-fixtures';
import { initializeExecutor } from '@utils/controller';
import { initializeEnforcementExecutor, performAction, performValidation } from '@utils/controller-enforcement';
import { caseInfo } from '@utils/actions/custom-actions/createCaseAPI.action';
import { defendantDetails, fieldsMap, moneyMap } from '@utils/actions/custom-actions/custom-actions-enforcement/enforcement.action';
import { PageContentValidation } from '@utils/validations/element-validations/pageContent.validation';
import { caseSummary } from '@data/index.selector.enforcement';
import { enterBreathingSpace } from '@data/page-data-figma/page-data-caseManagement-figma/enterBreathingSpace.page.data';
import { enterBreathingSpaceCaseworker } from '@data/page-data-figma/page-data-enforcement-figma/enterBreathingSpaceCaseworker.page.data';

// Sign-out/re-login journey: do not load or invalidate the shared LA storageState used by other enforcement specs.
test.use({ storageState: undefined });

test.beforeEach(async ({ page, context }) => {
  await context.clearCookies();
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
    async () => {
      let capturedCaseId = '';
      const populated = enterBreathingSpaceCaseworker.populatedConfig;
      const checkYourAnswersConfig = {
        referenceNumber: populated.referenceNumber,
        startDateDisplay: populated.startDateCyaDisplay,
        typeDisplayText: populated.typeDisplayText,
      };

      await test.step('Part A: create and open paid possession claim as Local Authority (same method as enforcement.spec.ts)', async () => {
        await performAction('createPaidPossessionClaim');
        capturedCaseId = caseInfo.id;
        expect(capturedCaseId).toBeTruthy();
        expect(process.env.CASE_NUMBER).toBe(capturedCaseId);
        // Explicit LA ExUI login: this file opts out of shared storageState so sign-out cannot invalidate other tests.
        await performAction('loginAsExUiClaimantUser');
        await performAction('openCreatedCaseAsLocalAuthority');

        expect(caseInfo.id).toBe(capturedCaseId);
      });

      await test.step('Part B: sign out LA and open the same case as Hearing Centre Team Leader', async () => {
        await performAction('signOutCurrentUser');
        await performAction('loginAsHearingCentreTeamLeader');
        await performAction('searchAndOpenCreatedCase');
        expect(caseInfo.id).toBe(capturedCaseId);
        await performValidation('text', {
          elementType: 'paragraph',
          text: `Case number: ${caseInfo.fid}`,
        });
      });

      await test.step('Part C: Enter Breathing Space - availability, form, invalid then valid path, CYA, Previous, submit', async () => {
        await performAction('assertEventAvailability', {
          available: [caseSummary.enterBreathingSpaceEvent],
          unavailable: [enterBreathingSpaceCaseworker.liftEvent],
        });

        await performAction('selectEnterBreathingSpaceEvent');
        await performAction('assertEnterBreathingSpaceFormContent');

        // Invalid checks on this same case: must not submit the event.
        await performAction('triggerInvalidBreathingSpaceDetailsAndAssertErrors');

        // Correct invalid values and complete with valid data.
        await performAction('fillBreathingSpaceForm', {
          referenceNumber: populated.referenceNumber,
          startDate: populated.startDate,
          targetType: populated.targetType,
        });
        await performAction('continueToCheckYourAnswers');
        await performAction('assertCheckYourAnswers', checkYourAnswersConfig);

        await performAction('clickButton', enterBreathingSpaceCaseworker.previousButton);
        await performValidation('mainHeader', enterBreathingSpace.mainHeader);
        await performValidation(
          'validateInputTextValues',
          { textLabel: enterBreathingSpace.referenceNumberTextLabel },
          { expected: populated.referenceNumber }
        );
        await performValidation('radioButtonChecked', enterBreathingSpace.mentalHealthRadioOption, true);

        await performAction('continueToCheckYourAnswers');
        await performAction('assertCheckYourAnswers', checkYourAnswersConfig);

        await performAction('submitBreathingSpaceAndAssertConfirmation');
      });

      await test.step('Part D: Close and Return; Case Summary Breathing Space details (AC01, AC05, AC06)', async () => {
        await performAction('closeAndReturnToCaseDetails');
        expect(caseInfo.id).toBe(capturedCaseId);

        await performAction('assertBreathingSpaceSummaryDetails', {
          referenceNumber: populated.referenceNumber,
          startDate: populated.startDateSummary,
          type: populated.typeDisplayText,
          expectedEndDate: enterBreathingSpaceCaseworker.notProvided,
        });

        await performAction('assertEventAvailability', {
          available: [enterBreathingSpaceCaseworker.liftEvent],
        });
      });

      await test.step('Part E: event dropdown after submission (AC07)', async () => {
        await performAction('assertEventAvailability', {
          available: [enterBreathingSpaceCaseworker.liftEvent],
          unavailable: [caseSummary.enterBreathingSpaceEvent],
        });
        await performAction('refreshCaseAndAssertEventAvailability', {
          available: [enterBreathingSpaceCaseworker.liftEvent],
          unavailable: [caseSummary.enterBreathingSpaceEvent],
        });
      });

      await test.step('AC04: no draft/live enforcement - Enforce the order unavailable for ExUI LA user', async () => {
        await performAction('signOutCurrentUser');
        await performAction('loginAsExUiClaimantUser');
        await performAction('openCreatedCaseSummary');
        expect(caseInfo.id).toBe(capturedCaseId);
        await performAction('assertEventAvailability', {
          unavailable: [caseSummary.enforceTheOrderEvent],
        });
      });
    }
  );
});
