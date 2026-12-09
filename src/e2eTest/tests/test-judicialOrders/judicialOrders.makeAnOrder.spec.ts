import { createCaseApiData, makeAnApplicationApiData, submitCaseApiData } from '@data/api-data';
import { initializeExecutor, performValidation } from '@utils/controller';
import test, { BrowserContext, expect, Page } from '@playwright/test';
import { caseInfo, defendantUserDetails } from '@utils/actions/custom-actions';
import { PageContentValidation } from '@utils/validations/element-validations/pageContent.validation';
import { caseSummary, home, user } from '@data/page-data';
import {
  CaseManagementCommonUtils
} from "@utils/actions/custom-actions/custom-actions-caseManagement/caseManagementUtils.action";
import { makeAnOrder } from "@data/page-data-figma/page-data-judicialOrders-figma";
import { midEventLRRespondPossessionClaimApiData } from '@data/api-data/respondPossessionClaimMidEventLR.api.data';
import { initializeHOExecutor, performAction } from '@utils/controller-hearingsAndOrders';
import { LD_FLAGS } from '@utils/actions/custom-actions/launchDarkly.action';
import { dismissCookieBanner } from '@config/cookie-banner';
import { getCaseTypeId } from '@utils/common/caseType.utils';


test.use({ storageState: undefined })
let submitPayload: Record<string, any>;
let genAppPayload: (id: string, name: string) => any;

test.beforeEach(async ({ page, context }) => {
  await context.clearCookies();
  initializeExecutor(page);
  initializeHOExecutor(page);

  await performAction('skipTestIfFlagOff', LD_FLAGS.MAKE_AN_ORDER);
  await test.step(`Given the user creates a case and completes the payment via API,`, async () => {
    submitPayload = submitCaseApiData.submitCasePayloadCaseFileView();
    await performAction('createCaseAPI', { data: createCaseApiData.createCasePayload });
    await performAction('submitCaseAPI', { data: submitPayload });
    await performAction('getAddressInfo', { data: createCaseApiData.createCasePayload });
    await performAction('updatePaymentAPI');
    await performAction('getCaseAPI', 'Link Solicitor');
    await performAction('midEventRespondPossessionClaimLRAPI', { data: midEventLRRespondPossessionClaimApiData.midEventLRCounterClaimClaimPaymentPayload(), defendantID: defendantUserDetails[0].id })
    await performAction('submitPossessionClaimResponseLRAPI', { defendantID: defendantUserDetails[0].id })
    await performAction('updatePaymentAPI');
    await performAction('getAllPartyDetails', {
      defendant1NameKnown: submitPayload.defendant1.nameKnown,
      additionalDefendants: submitPayload.addAnotherDefendant,
      payLoad: submitPayload
    });

    genAppPayload = makeAnApplicationApiData.makeAnApplicationAdjournPayload

    for (const defendant of defendantUserDetails) {
      await performAction('makeAnApplicationAPI', {
        data: genAppPayload(
          defendant.id,
          defendant.name
        ),
      });
    };
  });

  await test.step('Given the user navigates to the Manage Cases application', async () => {
    await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
  });
  await test.step('When the user logs in with the appropriate role', async () => {
    await performAction('login', user.judicialJudgeUser);
  });
  await test.step('Then the user navigates to the case summary page', async () => {
    await performAction('navigateToSummaryPage');
  });
});

test.afterEach(async () => {
  if (caseInfo.id) {
    await performAction('deleteCaseRole', '[CLAIMANTSOLICITOR]');
  }
  PageContentValidation.finaliseTest();
});

test.describe('Judicial Orders - As a Judge resumes draft order @nightly', async () => {
  test('Judicial Orders - Verify the Judge user can save an order as a draft',
    {
      tag: ['@regression'],
      annotation: [
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-7032` },
        { type: 'ac', description: 'AC1 and AC2' },
      ],
    },
    async () => {
      await performAction('fetchCurrentUserAPI', { email: user.judicialJudgeUser.email });
      const recitalTextInput = CaseManagementCommonUtils.generateRandomString(makeAnOrder.recitalParagraphHiddenTextInput);
      const submitPayload = submitCaseApiData.submitCasePayloadCaseDetails();
      await test.step(`Given the user selects the "Make an Order" event from the event dropdown`, async () => {
        await performAction('selectAnEvent', { eventType: caseSummary.makeAnOrder });
        await performValidation('mainHeader', makeAnOrder.mainHeader);
      });

      await test.step(`When the user provides input details and click Save and Draft button`, async () => {
        await performAction('makeAnOrderDetailsProvided', {
          submitPayload: submitPayload,
          claimantRadioOption: makeAnOrder.radioOptions[0],
          defendantRadioOption: makeAnOrder.radioOptions[1],
          label: makeAnOrder.recitalParagraphHiddenTextLabel,
          recitalInput: recitalTextInput,
          question: makeAnOrder.possessionLabel,
          option: makeAnOrder.forthwithRadioOption,
          question1: makeAnOrder.groundsLabel,
          option1: makeAnOrder.mandatoryRadioOption,
          question2: makeAnOrder.additionOrderLabel,
          option2: makeAnOrder.transferToHighCourtCheckBox,
          question3: makeAnOrder.costHeader,
          option3: makeAnOrder.costRadioOption[4],
          button: makeAnOrder.saveAsDraftButton
        });
      });
      await test.step(`And the user selects the "Make an Order" event from the event dropdown`, async () => {
        await performAction('selectAnEvent', { eventType: caseSummary.makeAnOrder });
        await performValidation('mainHeader', makeAnOrder.mainHeader);
      });

      await test.step(`And the user verify saved draft order reloads automatically`, async () => {
        await performAction('verifySavedDraftOrderDetails', {
          inputData: [
            {
              type: 'radio',
              inputRadioQuestion: makeAnOrder.claimantLabel(submitPayload.claimantName),
              expectedAnswer: makeAnOrder.radioOptions[0],
            },
            {
              type: 'radio',
              inputRadioQuestion: makeAnOrder.defendantLabel(submitPayload.defendant1.firstName, submitPayload.defendant1.lastName),
              expectedAnswer: makeAnOrder.radioOptions[1],
            },
            {
              type: 'checkBox',
              locatorType: 'label',
              inputCheckBoxQuestion: makeAnOrder.recitalsHeader,
              expectedAnswer: makeAnOrder.recitalCheckBox,

            },
            {
              type: 'inputText',
              locatorType: 'label',
              inputTextLabel: makeAnOrder.recitalParagraphHiddenTextLabel,
              expectedAnswer: recitalTextInput,
            },
            {
              type: 'radio',
              inputRadioQuestion: makeAnOrder.possessionLabel,
              expectedAnswer: makeAnOrder.forthwithRadioOption
            },
            {
              type: 'checkBox',
              locatorType: 'label',
              inputCheckBoxQuestion: makeAnOrder.costHeader,
              expectedAnswer: makeAnOrder.costCheckBox
            },
          ]
        });
      });
    });


  test('Judicial Orders - Judge creates an order to List the application for hearing',
    {
      tag: ['@HO, @regression'],
      annotation: [
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-7447` },
        { type: 'ac', description: 'AC1 and AC2' },
      ],
    },
    async () => {
      await performAction('fetchCurrentUserAPI', { email: user.judicialJudgeUser.email });
      const recitalTextInput = CaseManagementCommonUtils.generateRandomString(makeAnOrder.recitalParagraphHiddenTextInput);
      await test.step(`Given the user selects the "Make an Order" event from the event dropdown`, async () => {
        await performAction('selectAnEvent', { eventType: caseSummary.makeAnOrder });
        await performValidation('mainHeader', makeAnOrder.mainHeader);
      });

      await test.step(`When the user provides the recital details in make an order`, async () => {
        await performAction('makeAnOrderRecitalSection', {
          submitPayload: submitPayload,
          recitalCheckBox: makeAnOrder.recitalCheckBox,
          textLabel: makeAnOrder.recitalParagraphHiddenTextLabel,
          recitalInput: recitalTextInput,
        });
      });

      await test.step(`And the user provides a decision for each application`, async () => {
        for (const [index] of defendantUserDetails.entries()) {
          await performAction('makeAnOrderApplicationsSection', {
            question: `${makeAnOrder.appDecisionHiddenQuestion} GA${index + 1}?`,
            //option: makeAnOrder.decisionHiddenOptions[Math.floor(Math.random() * makeAnOrder.decisionHiddenOptions.length)],
            option: makeAnOrder.decisionHiddenOptions[4],
            appType: `GA${index + 1}: Adjourn the hearing`,
            index: index
          });
        }
      });

      await test.step(`And the user makes an order on the claim`, async () => {
        await performAction('makeAnOrderClaimSection', {
          question: makeAnOrder.makeAnOrderOnTheClaimQuestion,
          option: makeAnOrder.claimOrderRadioOption,
          decision: 'Adjournment',
          adjournQuestion: makeAnOrder.whatIsAdjourned,
          adjournOption: makeAnOrder.adjournedOption
        });
      });

      await test.step(`And the user provides the costs details`, async () => {
        await performAction('makeAnOrderCostsSection', {
          question: makeAnOrder.neitherPartyQuestion,
          option: makeAnOrder.neitherPartyCostsRadioOption[Math.floor(Math.random() * makeAnOrder.neitherPartyCostsRadioOption.length)],
        });
      });

      await test.step(`And the user provides the notice details`, async () => {
        await performAction('makeAnOrderNoticeSection', {
          question: makeAnOrder.noticeQuestion,
          option: makeAnOrder.noticeRadioOptions[Math.floor(Math.random() * makeAnOrder.noticeRadioOptions.length)],
        });
      });

      await test.step(`Then the user validates the order preview`, async () => {
        await performAction('validateOrderPreview', { judicialUser: user.judicialJudgeUser });
      });

      await test.step(`And the user confirms and makes the judicial order`, async () => {
        await performAction('confirmMakeJudicialOrder', { submitPayload: submitPayload });
      });
    });

  test('Judicial Orders - Judge creates an order to Adjourn the application hearing',
    {
      tag: ['@HO, @regression'],
      annotation: [
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-7447` },
        { type: 'ac', description: 'AC1 and AC2' },
      ],
    },
    async () => {
      await performAction('fetchCurrentUserAPI', { email: user.judicialJudgeUser.email });
      const recitalTextInput = CaseManagementCommonUtils.generateRandomString(makeAnOrder.recitalParagraphHiddenTextInput);
      await test.step(`Given the user selects the "Make an Order" event from the event dropdown`, async () => {
        await performAction('selectAnEvent', { eventType: caseSummary.makeAnOrder });
        await performValidation('mainHeader', makeAnOrder.mainHeader);
      });

      await test.step(`When the user provides the recital details in make an order`, async () => {
        await performAction('makeAnOrderRecitalSection', {
          submitPayload: submitPayload,
          recitalCheckBox: makeAnOrder.recitalCheckBox,
          textLabel: makeAnOrder.recitalParagraphHiddenTextLabel,
          recitalInput: recitalTextInput,
        });
      });

      await test.step(`And the user provides a decision for each application`, async () => {
        for (const [index] of defendantUserDetails.entries()) {
          await performAction('makeAnOrderApplicationsSection', {
            question: `${makeAnOrder.appDecisionHiddenQuestion} GA${index + 1}?`,
            option: makeAnOrder.decisionHiddenOptions[1],
            appType: `GA${index + 1}: Adjourn the hearing`,
            index: index
          });
        }
      });

      await test.step(`And the user makes an order on the claim`, async () => {
        await performAction('makeAnOrderClaimSection', {
          question: makeAnOrder.makeAnOrderOnTheClaimQuestion,
          option: makeAnOrder.claimOrderRadioOption,
          decision: 'Adjournment',
          adjournQuestion: makeAnOrder.whatIsAdjourned,
          adjournOption: makeAnOrder.adjournedOption
        });
      });

      await test.step(`And the user provides the costs details`, async () => {
        await performAction('makeAnOrderCostsSection', {
          question: makeAnOrder.neitherPartyQuestion,
          option: makeAnOrder.neitherPartyCostsRadioOption[Math.floor(Math.random() * makeAnOrder.neitherPartyCostsRadioOption.length)],
        });
      });

      await test.step(`And the user provides the notice details`, async () => {
        await performAction('makeAnOrderNoticeSection', {
          question: makeAnOrder.noticeQuestion,
          option: makeAnOrder.noticeRadioOptions[Math.floor(Math.random() * makeAnOrder.noticeRadioOptions.length)],
        });
      });

      await test.step(`Then the user validates the order preview`, async () => {
        await performAction('validateOrderPreview', { judicialUser: user.judicialJudgeUser });
      });

      await test.step(`And the user confirms and makes the judicial order`, async () => {
        await performAction('confirmMakeJudicialOrder', { submitPayload: submitPayload });
      });
    });

  test('Judicial Orders - Judge creates an order to Dismiss the application hearing',
    {
      tag: ['@HO, @regression'],
      annotation: [
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-7447` },
        { type: 'ac', description: 'AC1 and AC2' },
      ],
    },
    async ({ page, context }) => {
      await performAction('fetchCurrentUserAPI', { email: user.judicialJudgeUser.email });
      const recitalTextInput = CaseManagementCommonUtils.generateRandomString(makeAnOrder.recitalParagraphHiddenTextInput);
      await test.step(`Given the user selects the "Make an Order" event from the event dropdown`, async () => {
        await performAction('selectAnEvent', { eventType: caseSummary.makeAnOrder });
        await performValidation('mainHeader', makeAnOrder.mainHeader);
      });

      await test.step(`When the user provides the recital details in make an order`, async () => {
        await performAction('makeAnOrderRecitalSection', {
          submitPayload: submitPayload,
          recitalCheckBox: makeAnOrder.recitalCheckBox,
          textLabel: makeAnOrder.recitalParagraphHiddenTextLabel,
          recitalInput: recitalTextInput,
        });
      });

      await test.step(`And the user provides a decision for each application`, async () => {
        for (const [index] of defendantUserDetails.entries()) {
          await performAction('makeAnOrderApplicationsSection', {
            question: `${makeAnOrder.appDecisionHiddenQuestion} GA${index + 1}?`,
            option: makeAnOrder.decisionHiddenOptions[2],
            appType: `GA${index + 1}: Adjourn the hearing`,
            index: index
          });
        }
      });

      await test.step(`And the user makes an order on the claim`, async () => {
        await performAction('makeAnOrderClaimSection', {
          question: makeAnOrder.makeAnOrderOnTheClaimQuestion,
          option: makeAnOrder.claimOrderRadioOption,
          decision: 'Adjournment',
          adjournQuestion: makeAnOrder.whatIsAdjourned,
          adjournOption: makeAnOrder.adjournedOption
        });
      });

      await test.step(`And the user provides the costs details`, async () => {
        await performAction('makeAnOrderCostsSection', {
          question: makeAnOrder.neitherPartyQuestion,
          option: makeAnOrder.neitherPartyCostsRadioOption[Math.floor(Math.random() * makeAnOrder.neitherPartyCostsRadioOption.length)],
        });
      });

      await test.step(`And the user provides the notice details`, async () => {
        await performAction('makeAnOrderNoticeSection', {
          question: makeAnOrder.noticeQuestion,
          option: makeAnOrder.noticeRadioOptions[Math.floor(Math.random() * makeAnOrder.noticeRadioOptions.length)],
        });
      });

      await test.step(`Then the user validates the order preview`, async () => {
        await performAction('validateOrderPreview', { judicialUser: user.judicialJudgeUser });
      });

      await test.step(`And the user confirms and makes the judicial order`, async () => {
        await performAction('confirmMakeJudicialOrder', { submitPayload: submitPayload });
      });

      await test.step(`Given the hearing centre admin logs in to the Manage Cases application`, async () => {
        await clearBrowserSession(page, context);
        await performAction('navigateToUrl', `${process.env.MANAGE_CASE_BASE_URL}`);
        const pages = page.context().pages();
        const firstTab = pages[0];
        await firstTab.bringToFront();
        await dismissCookieBanner(page, 'additional');
        await performAction('login', user.hearingCenterAdmin);
        await dismissCookieBanner(page, 'analytics');
      });

      await test.step(`And the user navigates to the case summary page`, async () => {
        await performAction('navigateToUrl', `${process.env.MANAGE_CASE_BASE_URL}/cases/case-details/PCS/${getCaseTypeId()}/${process.env.CASE_NUMBER}#Summary`);
        await performValidation('mainHeader', home.caseSummary);
      });

      await test.step(`When the user assigns the "Confirm order review" task to themselves`, async () => {
        await performAction('clickTab', home.tasks);
        await performAction('assignTaskToMe', 'Confirm order review');
      });

      await test.step(`Then the user reviews the order and validates the details`, async () => {
        await performAction('reviewOrderAndValidate', 'Confirm order review');
      });

      await test.step(`And the user records and issues the order`, async () => {
        await performAction('recordAndIssueOrder', {});
        await performAction('checkYourAnswersAndIssueOrder');
      });

      await test.step(`Then the user sees the order issued confirmation and returns to the case summary`, async () => {
        await performAction('confirmOrderIssued', { submitPayload: submitPayload });
      });
    });

});

async function clearBrowserSession(page: Page, context: BrowserContext): Promise<void> {
  await context.clearCookies();
  await page.evaluate(() => {
    localStorage.clear();
    sessionStorage.clear();
  });

  const storageInfo = await page.evaluate(() => ({
    localStorageLength: localStorage.length,
    sessionStorageLength: sessionStorage.length,
  }));

  const cookies = await context.cookies();
  expect(cookies, 'Checking if all the cookies have cleared').toHaveLength(0);
  expect(storageInfo.localStorageLength, 'Checking if local storage have cleared').toBe(0);
  expect(storageInfo.sessionStorageLength, 'Checking if session storage have cleared').toBe(0);
}


