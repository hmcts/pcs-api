// Controllers come first: importing an action before them triggers a circular import in the registries.
import {
  initializeExecutor,
  performAction as performCommonAction,
  performValidation as performCommonValidation,
} from '@utils/controller';
import { initializeGenAppsExecutor, performAction, performValidation } from '@utils/controller-genApps';
import { createCaseApiData, submitCaseApiData } from '@data/api-data';
import { caseSummary } from '@data/page-data/caseSummary.page.data';
import {
  askToAdjournTheCourtHearing,
  chooseAnApplication,
  transferToHighCourt,
  whyAreYouMakingThisApplication,
} from '@data/page-data-figma/page-data-genApps-claimant-figma';
import { caseInfo } from '@utils/actions/custom-actions';
import { addressInfo } from '@utils/actions/custom-actions/custom-actions-genApps/genApps.action';
import { LD_FLAGS } from '@utils/actions/custom-actions/launchDarkly.action';
import { test } from '@utils/test-fixtures';
import { PageContentValidation } from '@utils/validations/element-validations/pageContent.validation';

const jira = {
  type: 'jira',
  description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-11803 (source tickets: https://hmcts.atlassian.net/browse/HDPI-9708, https://hmcts.atlassian.net/browse/HDPI-9718)`,
};
const acScope =
  'Not automated: AC08 (writ interstitial not displayed), AC11 (needs a manual retest), AC13 (needs BA clarification), ' +
  'AC14 (Welsh translation outstanding), AC15 and AC16 (no linked test ticket or result).';

test.afterEach(async () => {
  if (caseInfo.id) {
    await performAction('deleteCaseRole', '[CLAIMANTSOLICITOR]');
  }
  PageContentValidation.finaliseTest();
});

test.describe('Claimant - Make an Application - Transfer to the High Court @nightly', () => {
  test.describe('Choose an application', () => {
    test.beforeEach(async ({ page }) => {
      initializeExecutor(page);
      initializeGenAppsExecutor(page);
      await performAction('createCaseAPI', { data: createCaseApiData.createCasePayload });
      await performAction('submitCaseAPI', { data: submitCaseApiData.submitCasePayload() });
      await performAction('updatePaymentAPI');
      await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
      await performAction('navigateToSummaryPage');
    });

    test('Claimant - Choose an application - event listed, case details shown and Previous disabled',
      {
        tag: ['@regression'],
        annotation: [jira, { type: 'ac', description: `AC01, AC02, AC05. ${acScope}` }],
      },
      async () => {
        await test.step(`Then "${caseSummary.makeAnApplication}" is listed in the events drop-down (AC01)`, async () => {
          await performCommonValidation('dropdownOption', caseSummary.nextStepEventList, {
            text: caseSummary.makeAnApplication,
            shouldBeAvailable: true,
          });
        });
        await test.step(`When the user selects "${caseSummary.makeAnApplication}" (AC02)`, async () => {
          await performAction('selectEventAndGo', {
            eventType: caseSummary.makeAnApplication,
            nextPage: chooseAnApplication.mainHeader,
          });
          await performValidation('mainHeader', chooseAnApplication.mainHeader);
        });
        await test.step('Then the case number and property address are shown as text, not editable (AC02)', async () => {
          await performValidation('text', { elementType: 'paragraph', text: `Case number: ${caseInfo.fid}` });
          await performValidation('text', {
            elementType: 'paragraph',
            text: `Property address: ${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}`,
          });
        });
        await test.step(`And "${chooseAnApplication.previousButton}" is disabled (AC05)`, async () => {
          await performValidation('elementToBeDisabled', chooseAnApplication.previousButton);
        });
      });

    test('Claimant - Choose an application - error when no application is selected',
      {
        tag: ['@regression'],
        annotation: [jira, { type: 'ac', description: `AC04. ${acScope}` }],
      },
      async () => {
        await test.step(`Given the user selects "${caseSummary.makeAnApplication}" (AC04)`, async () => {
          await performAction('selectEventAndGo', {
            eventType: caseSummary.makeAnApplication,
            nextPage: chooseAnApplication.mainHeader,
          });
          await performValidation('mainHeader', chooseAnApplication.mainHeader);
        });
        await test.step(`When the user selects "${chooseAnApplication.continueButton}" without choosing an option, then the error is shown (AC04)`, async () => {
          await performAction('inputErrorValidationGenApp', {
            validationType: chooseAnApplication.errorValidationType.three,
            inputArray: chooseAnApplication.errorValidationField.errorRadioOption,
            question: chooseAnApplication.whatDoYouWantToApplyForQuestion,
            option: chooseAnApplication.adjournTheHearingRadioOption,
            button: chooseAnApplication.continueButton,
          });
        });
      });

    test('Claimant - Cancel on Choose an application returns to the case summary',
      {
        tag: ['@regression'],
        annotation: [jira, { type: 'ac', description: `AC06 (Choose an application). ${acScope}` }],
      },
      async () => {
        await test.step(`Given the user selects "${caseSummary.makeAnApplication}" (AC06)`, async () => {
          await performAction('selectEventAndGo', {
            eventType: caseSummary.makeAnApplication,
            nextPage: chooseAnApplication.mainHeader,
          });
          await performValidation('mainHeader', chooseAnApplication.mainHeader);
        });
        await test.step(`When the user selects "${chooseAnApplication.cancelLink}" on Choose an application (AC06)`, async () => {
          await performAction('clickButton', chooseAnApplication.cancelLink);
        });
        await test.step('Then the case summary is shown (AC06)', async () => {
          await performValidation('mainHeader', caseSummary.mainHeader);
        });
      });
  });

  test.describe('Transfer to the High Court option (enforcement-enabled flag on)', () => {
    test.beforeEach(async ({ page }) => {
      initializeExecutor(page);
      initializeGenAppsExecutor(page);
      // The transfer option is only offered when the Enforcement flag is on. Checked before a case is created.
      await performCommonAction('skipTestIfFlagOff', LD_FLAGS.ENFORCEMENT);
      await performAction('createCaseAPI', { data: createCaseApiData.createCasePayload });
      await performAction('submitCaseAPI', { data: submitCaseApiData.submitCasePayload() });
      await performAction('updatePaymentAPI');
      await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
      await performAction('navigateToSummaryPage');
    });

    test('Claimant - Choose an application - transfer option shown with the other application options',
      {
        tag: ['@regression'],
        annotation: [jira, {
          type: 'ac',
          description: `AC03: flag-on only (flag-off not automated, because enforcement-enabled is on in pr-3456). ${acScope}`,
        }],
      },
      async () => {
        await test.step(`Given the user selects "${caseSummary.makeAnApplication}" (AC03)`, async () => {
          await performAction('selectEventAndGo', {
            eventType: caseSummary.makeAnApplication,
            nextPage: chooseAnApplication.mainHeader,
          });
          await performValidation('mainHeader', chooseAnApplication.mainHeader);
        });
        await test.step('Then the transfer option is shown with the adjourn, set aside and something else options (AC03)', async () => {
          await performValidation('elementToBeVisible', chooseAnApplication.transferToHighCourtDynamicRadioOption);
          await performValidation('elementToBeVisible', chooseAnApplication.adjournTheHearingRadioOption);
          await performValidation('elementToBeVisible', chooseAnApplication.setAsideRadioOption);
          await performValidation('elementToBeVisible', chooseAnApplication.somethingElseRadioOption);
        });
      });

    test('Claimant - Cancel on the transfer information screen returns to the case summary',
      {
        tag: ['@regression'],
        annotation: [jira, { type: 'ac', description: `AC06 (transfer information screen). ${acScope}` }],
      },
      async () => {
        await test.step(`Given the user selects "${caseSummary.makeAnApplication}" and chooses the transfer option (AC06)`, async () => {
          await performAction('selectEventAndGo', {
            eventType: caseSummary.makeAnApplication,
            nextPage: chooseAnApplication.mainHeader,
          });
          await performValidation('mainHeader', chooseAnApplication.mainHeader);
          await performAction('chooseAnApplication', {
            question: chooseAnApplication.whatDoYouWantToApplyForQuestion,
            option: chooseAnApplication.transferToHighCourtDynamicRadioOption,
          });
          await performValidation('mainHeader', transferToHighCourt.mainHeader);
        });
        await test.step(`When the user selects "${transferToHighCourt.cancelLink}" on the information screen (AC06)`, async () => {
          await performAction('clickButton', transferToHighCourt.cancelLink);
        });
        await test.step('Then the case summary is shown (AC06)', async () => {
          await performValidation('mainHeader', caseSummary.mainHeader);
        });
      });

    test('Claimant - Previous on the transfer information screen keeps the answer and lets it be changed',
      {
        tag: ['@regression'],
        annotation: [jira, { type: 'ac', description: `AC10. ${acScope}` }],
      },
      async () => {
        await test.step(`Given the user selects "${caseSummary.makeAnApplication}" and chooses the transfer option (AC10)`, async () => {
          await performAction('selectEventAndGo', {
            eventType: caseSummary.makeAnApplication,
            nextPage: chooseAnApplication.mainHeader,
          });
          await performValidation('mainHeader', chooseAnApplication.mainHeader);
          await performAction('chooseAnApplication', {
            question: chooseAnApplication.whatDoYouWantToApplyForQuestion,
            option: chooseAnApplication.transferToHighCourtDynamicRadioOption,
          });
          await performValidation('mainHeader', transferToHighCourt.mainHeader);
        });
        await test.step(`When the user selects "${transferToHighCourt.previousButton}" (AC10)`, async () => {
          await performAction('clickButton', transferToHighCourt.previousButton);
        });
        await test.step('Then Choose an application is shown with the transfer option still selected (AC10)', async () => {
          await performValidation('mainHeader', chooseAnApplication.mainHeader);
          await performValidation('radioButtonChecked', chooseAnApplication.transferToHighCourtDynamicRadioOption, true);
        });
        await test.step('And the answer can be changed (AC10)', async () => {
          await performAction('chooseAnApplication', {
            question: chooseAnApplication.whatDoYouWantToApplyForQuestion,
            option: chooseAnApplication.adjournTheHearingRadioOption,
          });
          await performValidation('mainHeader', askToAdjournTheCourtHearing.mainHeader);
        });
      });

    test('Claimant - Transfer information screen - details shown and Continue opens Why are you making this application',
      {
        tag: ['@regression'],
        annotation: [jira, {
          type: 'ac',
          description: `AC07, AC09 (partly automated: Figma content is not checked), AC12. ${acScope}`,
        }],
      },
      async () => {
        await test.step(`Given the user selects "${caseSummary.makeAnApplication}" (AC07)`, async () => {
          await performAction('selectEventAndGo', {
            eventType: caseSummary.makeAnApplication,
            nextPage: chooseAnApplication.mainHeader,
          });
          await performValidation('mainHeader', chooseAnApplication.mainHeader);
        });
        await test.step(`When the user chooses the transfer option and selects "${chooseAnApplication.continueButton}", then the information screen is shown (AC07)`, async () => {
          await performAction('chooseAnApplication', {
            question: chooseAnApplication.whatDoYouWantToApplyForQuestion,
            option: chooseAnApplication.transferToHighCourtDynamicRadioOption,
          });
          await performValidation('mainHeader', transferToHighCourt.mainHeader);
        });
        await test.step('Then the case number, property address and fee are shown on the information screen (AC09)', async () => {
          await performValidation('text', { elementType: 'paragraph', text: `Case number: ${caseInfo.fid}` });
          await performValidation('text', {
            elementType: 'paragraph',
            text: `Property address: ${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}`,
          });
          await performValidation('text', { elementType: 'paragraph', text: transferToHighCourt.itWillCostParagraph });
        });
        await test.step(`When the user selects "${transferToHighCourt.continueButton}" on the information screen (AC12)`, async () => {
          await performAction('clickButton', transferToHighCourt.continueButton);
        });
        await test.step(`Then "${whyAreYouMakingThisApplication.mainHeader}" is shown (AC12)`, async () => {
          await performValidation('mainHeader', whyAreYouMakingThisApplication.mainHeader);
        });
      });
  });
});
