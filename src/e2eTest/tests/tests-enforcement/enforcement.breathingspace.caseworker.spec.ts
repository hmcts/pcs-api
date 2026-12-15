import { test } from '@utils/test-fixtures';
import { initializeExecutor } from '@utils/controller';
import { initializeEnforcementExecutor, performAction, performValidation } from '@utils/controller-enforcement';
import { caseInfo } from '@utils/actions/custom-actions/createCaseAPI.action';
import { defendantDetails, fieldsMap, moneyMap } from '@utils/actions/custom-actions/custom-actions-enforcement/enforcement.action';
import { PageContentValidation } from '@utils/validations/element-validations/pageContent.validation';
import { getCaseTypeId } from '@utils/common/caseType.utils';
import { createCaseApiData, submitCaseApiData } from '@data/api-data';
import { caseSummary } from '@data/index.selector.enforcement';

const caseSummaryUrl = () =>
  `${process.env.MANAGE_CASE_BASE_URL}/cases/case-details/PCS/${getCaseTypeId()}/${process.env.CASE_NUMBER}#Summary`;

test.beforeEach(async ({ page }) => {
  initializeExecutor(page);
  initializeEnforcementExecutor(page);
  defendantDetails.length = 0;
  moneyMap.clear();
  fieldsMap.clear();
  await performAction('createCaseAPI', { data: createCaseApiData.createCasePayload });
  await performAction('submitCaseAPI', { data: submitCaseApiData.submitCasePayload() });
  await performAction('getDefendantDetails', {
    defendant1NameKnown: submitCaseApiData.submitCasePayload().defendant1.nameKnown,
    additionalDefendants: submitCaseApiData.submitCasePayload().addAnotherDefendant,
    payLoad: submitCaseApiData.submitCasePayload(),
  });
  await performAction('updatePaymentAPI');
  // Login and cookie consent are handled globally via storageState in global-setup.config.ts
  await performAction('navigateToUrl', caseSummaryUrl());
  await performValidation('mainHeader', caseSummary.mainHeader);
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
        { type: 'ac', description: 'AC01, AC04, AC05, AC06, AC07. AC02/AC03 to follow. AC08 out of scope.' },
      ],
    },
    async () => {
      await test.step('Claimant: Enforce the order is available before breathing space (AC04 baseline)', async () => {
        await performValidation('dropdownOption', caseSummary.nextStepEventList, {
          text: caseSummary.enforceTheOrderEvent,
          shouldBeAvailable: true,
        });
      });

      await test.step('Caseworker enters breathing space (AC01, AC05, AC06, AC07)', async () => {
        await performAction('enterBreathingSpaceAsCaseworkerInNewSession');
      });

      await test.step('AC04: Enforce the order is not available to the claimant after breathing space', async () => {
        // Load the case list first so the case page is fetched again, not just re-shown from the same document.
        await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
        await performAction('navigateToUrl', caseSummaryUrl());
        await performValidation('mainHeader', caseSummary.mainHeader);
        await performValidation('dropdownOption', caseSummary.nextStepEventList, {
          text: caseSummary.confirmEvictionEvent,
          shouldBeAvailable: true,
        });
        await performValidation('dropdownOption', caseSummary.nextStepEventList, {
          text: caseSummary.enforceTheOrderEvent,
          shouldBeAvailable: false,
        });
      });
    }
  );
});

/*
 * HDPI-6345: continues the HDPI-6354 flow - claim (beforeEach), caseworker enters breathing space, caseworker lifts it.
 * The caseworker steps run in their own signed-out session so the shared LA login is never signed out.
 */
test.describe('[Enforcement - Lift Breathing Space Caseworker] @nightly', async () => {
  test('Caseworker lifts breathing space after entering it',
    {
      tag: ['@enforcement', '@regression'],
      annotation: [
        { type: 'issue', description: 'HDPI-6345' },
        {
          type: 'ac',
          description:
            'HDPI-6345 AC01 Display Lift Breathing Space event, AC02 Navigate to Lift Breathing Space screen, ' +
            'AC03 Display Lift Breathing Space screen, AC04 Display type of Breathing Space (Standard, Mental Health Crisis Moratorium, Not provided), ' +
            'AC05 No Previous button (interim: shown disabled, BA to confirm), ' +
            'AC06 Continue to Breathing Space Will Be Lifted screen, AC07 Cancel Lift Breathing Space',
        },
      ],
    },
    async () => {
      await test.step('Given the caseworker has entered breathing space on the case', async () => {
        await performAction('enterBreathingSpaceAsCaseworkerInNewSession');
      });

      await test.step('When the caseworker lifts breathing space', async () => {
        await performAction('liftBreathingSpaceAsCaseworkerInNewSession', {
          claimantName: submitCaseApiData.submitCasePayload().claimantName,
          defendants: [...defendantDetails],
        });
      });
    });
});
