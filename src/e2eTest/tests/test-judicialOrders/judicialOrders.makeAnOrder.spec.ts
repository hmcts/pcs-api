import { createCaseApiData, makeAnApplicationApiData, submitCaseApiData } from '@data/api-data';
import { initializeExecutor, performValidation } from '@utils/controller';
import test, { BrowserContext, expect, Page } from '@playwright/test';
import { caseInfo, defendantUserDetails } from '@utils/actions/custom-actions';
import { PageContentValidation } from '@utils/validations/element-validations/pageContent.validation';
import { caseSummary, home, user } from '@data/page-data-figma';
import {
  CaseManagementCommonUtils
} from "@utils/actions/custom-actions/custom-actions-caseManagement/caseManagementUtils.action";
import { makeAnOrder } from "@data/page-data-figma/page-data-judicialOrders-figma";
import { midEventLRRespondPossessionClaimApiData } from '@data/api-data/respondPossessionClaimMidEventLR.api.data';
import { initializeHOExecutor, performAction } from '@utils/controller-hearingsAndOrders';
import { LD_FLAGS } from '@utils/actions/custom-actions/launchDarkly.action';
import { dismissCookieBanner } from '@config/cookie-banner';
import { getCaseTypeId } from '@utils/common/caseType.utils';
import { calendarDaysFromToday } from '@utils/actions/custom-actions/custom-actions-hearingsAndOrder/hearingAndOrdersUtils.action';
import { randomAmount, randomPillDays } from '@utils/actions/custom-actions/custom-actions-hearingsAndOrder/hearingsAndOrder.constants';


test.use({ storageState: undefined })
// Makes the order on the claim from its Adjournment tab (HDPI-6375)
const claimAdjournmentTab = {
  question: makeAnOrder.makeAnOrderOnTheClaimQuestion,
  option: makeAnOrder.claimOrderRadioOption,
  decision: makeAnOrder.adjournmentTab,
  adjournQuestion: makeAnOrder.whatIsAdjourned,
  adjournOption: makeAnOrder.adjournedOption,
};
let submitPayload: Record<string, any>;
let genAppPayload: (id: string, name: string) => any;

test.beforeEach(async ({ page, context }, testInfo) => {
  await context.clearCookies();
  initializeExecutor(page);
  initializeHOExecutor(page);

  await performAction('skipTestIfFlagOff', LD_FLAGS.MAKE_AN_ORDER);
  await test.step(`Given the user creates a case and completes the payment via API,`, async () => {
    submitPayload = submitCaseApiData.submitCasePayloadCaseSummary();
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

    if (!testInfo.title.toLowerCase().includes('no genapp')) {
      for (const defendant of defendantUserDetails) {
        await performAction('makeAnApplicationAPI', {
          data: genAppPayload(
            defendant.id,
            defendant.name
          ),
        });
      }
    }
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

test.describe('Judicial Orders - As a Judge Make an Order journey @HO', async () => {
  test('Judicial Orders - Judge creates an order to List the application for hearing',
    {
      tag: ['@HO'],
      annotation: [
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-7447` },

        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-6375` },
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

      await test.step(`And the user adjourns the claim to the next available possession list after 14 days`, async () => {
        await performAction('makeAnOrderClaimSection', {
          ...claimAdjournmentTab,
          submitPayload: submitPayload,
          adjournment: {
            type: 'Adjourned for further hearing',
            when: makeAnOrder.furtherHearingConditionOptions[0],
            date: { pillDays: randomPillDays() },
            timeEstimate: { days: '0', hours: '2', minutes: '30' },
          }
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
      tag: ['@HO'],
      annotation: [
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-7447` },

        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-6375` },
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

      await test.step(`And the user adjourns the claim to a specific date and time, by video, with directions`, async () => {
        await performAction('makeAnOrderClaimSection', {
          ...claimAdjournmentTab,
          submitPayload: submitPayload,
          adjournment: {
            type: 'Adjourned for further hearing',
            when: makeAnOrder.specificDateOption,
            date: { pillDays: randomPillDays() },
            time: '10:30',
            timeEstimate: { days: '1', hours: '0', minutes: '45' },
            hearingFormat: makeAnOrder.hearingFormatOptions[1],
            directions: [
              { option: makeAnOrder.defenceDirection, date: { pillDays: randomPillDays() } },
              // A historic date is allowed
              { option: makeAnOrder.claimantReplyDirection, date: calendarDaysFromToday(-30) },
            ],
          }
        });
      });

      await test.step(`And the answers on the Adjournment tab are kept after unticking a direction and changing tab`, async () => {
        await performAction('verifyAdjournmentAnswersRetained', {
          checkBox: makeAnOrder.claimantReplyDirection,
          otherTab: makeAnOrder.suspendedPossessionTab,
        });
      });

      await test.step(`And the user leaves a message for court staff, which is not part of the order`, async () => {
        await performAction('makeAnOrderStaffMessage', {
          message: `Please list urgently (in person if possible) & confirm fees of £50 – thanks.\n• Check the defence\n• Notify the parties`,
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
      tag: ['@HO'],
      annotation: [
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-7447` },

        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-6375` },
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

      await test.step(`And the user adjourns the claim generally on payment conditions with automatic strike out`, async () => {
        await performAction('makeAnOrderClaimSection', {
          ...claimAdjournmentTab,
          submitPayload: submitPayload,
          adjournment: {
            type: 'Adjourned generally',
            currentRent: true,
            oneOff: { amount: randomAmount(), date: { pillDays: randomPillDays() } },
            regular: { amount: randomAmount(), frequency: makeAnOrder.paymentFrequencyOptions[1], date: { pillDays: randomPillDays() } },
            restore: { date: { pillDays: randomPillDays() } },
          }
        });
      });

      await test.step(`And the answers on the Adjournment tab are kept after unticking a condition and changing tab`, async () => {
        await performAction('verifyAdjournmentAnswersRetained', {
          checkBox: makeAnOrder.oneOffPaymentCheckBox,
          otherTab: makeAnOrder.suspendedPossessionTab,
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
      if ((process.env.ENVIRONMENT || '').toLowerCase() !== 'preview') {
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
          await performAction('reviewOrderAndValidate', {
            taskName: 'Confirm order review',
            submitPayload: submitPayload
          });
        });

        await test.step(`And the user records and issues the order`, async () => {
          await performAction('recordAndIssueOrder', { submitPayload: submitPayload });
          await performAction('checkYourAnswersAndIssueOrder', { submitPayload: submitPayload });
        });

        await test.step(`Then the user sees the order issued confirmation and returns to the case summary`, async () => {
          await performAction('confirmOrderIssued', { submitPayload: submitPayload });
        });

        await test.step(`Then the user see the order document in the Case File view`, async () => {
          await performAction('clickTab', home.caseFileView);
          await performAction('validateCaseFileViewIndividualFolder', {
            folder: 'Orders and Notice of Hearings',
            caseWorkerUpload: [makeAnOrder.finalOrderHiddenDoc]
          });
        });
      }
    });

  test('Judicial Orders - Judge adjourns the claim when there are no genapp',
    {
      tag: ['@HO'],
      annotation: [
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-7447` },

        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-6375` },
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

      await test.step(`And the user adjourns the claim generally on payment conditions with automatic strike out`, async () => {
        // With no applications, the claim's tabs are shown without asking whether to make an order on the claim
        await performAction('makeAnOrderClaimSection', {
          ...claimAdjournmentTab,
          question: undefined,
          option: undefined,
          submitPayload: submitPayload,
          adjournment: {
            type: 'Adjourned generally',
            currentRent: true,
            oneOff: { amount: randomAmount(), date: { pillDays: randomPillDays() } },
            regular: { amount: randomAmount(), frequency: makeAnOrder.paymentFrequencyOptions[1], date: { pillDays: randomPillDays() } },
            restore: { date: { pillDays: randomPillDays() } },
          }
        });
      });

      await test.step(`And the answers on the Adjournment tab are kept after unticking a condition and changing tab`, async () => {
        await performAction('verifyAdjournmentAnswersRetained', {
          checkBox: makeAnOrder.oneOffPaymentCheckBox,
          otherTab: makeAnOrder.suspendedPossessionTab,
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
      if ((process.env.ENVIRONMENT || '').toLowerCase() !== 'preview') {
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
          await performAction('reviewOrderAndValidate', {
            taskName: 'Confirm order review',
            submitPayload: submitPayload
          });
        });

        await test.step(`And the user records and issues the order`, async () => {
          await performAction('recordAndIssueOrder', { submitPayload: submitPayload });
          await performAction('checkYourAnswersAndIssueOrder', { submitPayload: submitPayload });
        });

        await test.step(`Then the user sees the order issued confirmation and returns to the case summary`, async () => {
          await performAction('confirmOrderIssued', { submitPayload: submitPayload });
        });

        await test.step(`Then the user see the order document in the Case File view`, async () => {
          await performAction('clickTab', home.caseFileView);
          await performAction('validateCaseFileViewIndividualFolder', {
            folder: 'Orders and Notice of Hearings',
            caseWorkerUpload: [makeAnOrder.finalOrderHiddenDoc]
          });
        });
      }
    });

  test('Judicial Orders - Judge adjourns the counterclaim when there are no genapp',
    {
      tag: ['@HO'],
      annotation: [
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-7447` },

        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-6375` },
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

      await test.step(`And the user adjourns the counterclaim generally on payment conditions with automatic strike out`, async () => {
        // With no applications, the claim's tabs are shown without asking whether to make an order on the claim
        await performAction('makeAnOrderClaimSection', {
          ...claimAdjournmentTab,
          adjournOption: makeAnOrder.adjournedCounterclaimOption,
          question: undefined,
          option: undefined,
          submitPayload: submitPayload,
          adjournment: {
            type: 'Adjourned generally',
            currentRent: true,
            oneOff: { amount: randomAmount(), date: { pillDays: randomPillDays() } },
            regular: { amount: randomAmount(), frequency: makeAnOrder.paymentFrequencyOptions[1], date: { pillDays: randomPillDays() } },
            restore: { date: { pillDays: randomPillDays() } },
          }
        });
      });

      await test.step(`And the answers on the Adjournment tab are kept after unticking a condition and changing tab`, async () => {
        await performAction('verifyAdjournmentAnswersRetained', {
          checkBox: makeAnOrder.oneOffPaymentCheckBox,
          otherTab: makeAnOrder.suspendedPossessionTab,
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
      if ((process.env.ENVIRONMENT || '').toLowerCase() !== 'preview') {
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
          await performAction('reviewOrderAndValidate', {
            taskName: 'Confirm order review',
            submitPayload: submitPayload
          });
        });

        await test.step(`And the user records and issues the order`, async () => {
          await performAction('recordAndIssueOrder', { submitPayload: submitPayload });
          await performAction('checkYourAnswersAndIssueOrder', { submitPayload: submitPayload });
        });

        await test.step(`Then the user sees the order issued confirmation and returns to the case summary`, async () => {
          await performAction('confirmOrderIssued', { submitPayload: submitPayload });
        });

        await test.step(`Then the user see the order document in the Case File view`, async () => {
          await performAction('clickTab', home.caseFileView);
          await performAction('validateCaseFileViewIndividualFolder', {
            folder: 'Orders and Notice of Hearings',
            caseWorkerUpload: [makeAnOrder.finalOrderHiddenDoc]
          });
        });
      }
    });

  test('Judicial Orders - Judge creates an order to Strike out the application',
    {
      tag: ['@HO'],
      annotation: [
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-7447` },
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

      await test.step(`And the user strikes out each application`, async () => {
        for (const [index] of defendantUserDetails.entries()) {
          await performAction('makeAnOrderApplicationsSection', {
            question: `${makeAnOrder.appDecisionHiddenQuestion} GA${index + 1}?`,
            option: makeAnOrder.decisionHiddenOptions[3],
            appType: `GA${index + 1}: Adjourn the hearing`,
            index: index
          });
        }
      });

      await test.step(`And the user adjourns the claim generally`, async () => {
        await performAction('makeAnOrderClaimSection', {
          ...claimAdjournmentTab,
          submitPayload: submitPayload,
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

      if (makeAnOrder.runE2E === 'YES') {

        await test.step(`Given the hearing centre admin logs in to the Manage Cases application`, async () => {
          await clearBrowserSession(page, context);
          await performAction('navigateToUrl', `${process.env.MANAGE_CASE_BASE_URL}`);
          await page.context().pages()[0].bringToFront();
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
          await performAction('reviewOrderAndValidate', {
            taskName: 'Confirm order review',
            submitPayload: submitPayload
          });
        });

        await test.step(`And the user records and issues the order`, async () => {
          await performAction('recordAndIssueOrder', { submitPayload: submitPayload });
          await performAction('checkYourAnswersAndIssueOrder', { submitPayload: submitPayload });
        });

        await test.step(`Then the user sees the order issued confirmation and returns to the case summary`, async () => {
          await performAction('confirmOrderIssued', { submitPayload: submitPayload });
        });

        await test.step(`Then the user sees the order document in the Case File view`, async () => {
          await performAction('clickTab', home.caseFileView);
          await performAction('validateCaseFileViewIndividualFolder', {
            folder: 'Orders and Notice of Hearings',
            caseWorkerUpload: [makeAnOrder.finalOrderHiddenDoc]
          });
        });
      }
    });

  test('Judicial Orders - Judge creates an order leaving the application Not dealt with',
    {
      tag: ['@HO'],
      annotation: [
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-7447` },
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

      await test.step(`And the user selects "Not dealt with" for each application`, async () => {
        for (const [index] of defendantUserDetails.entries()) {
          await performAction('makeAnOrderApplicationsSection', {
            question: `${makeAnOrder.appDecisionHiddenQuestion} GA${index + 1}?`,
            option: makeAnOrder.decisionHiddenOptions[0],
            appType: `GA${index + 1}: Adjourn the hearing`,
            index: index
          });
        }
      });

      await test.step(`And the user adjourns the claim generally`, async () => {
        await performAction('makeAnOrderClaimSection', {
          ...claimAdjournmentTab,
          submitPayload: submitPayload,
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

      await test.step(`Then the user validates the order preview, which has no clause for the applications`, async () => {
        await performAction('validateOrderPreview', { judicialUser: user.judicialJudgeUser });
      });

      await test.step(`And the user confirms and makes the judicial order`, async () => {
        await performAction('confirmMakeJudicialOrder', { submitPayload: submitPayload });
      });

      if (makeAnOrder.runE2E === 'YES') {

        await test.step(`Given the hearing centre admin logs in to the Manage Cases application`, async () => {
          await clearBrowserSession(page, context);
          await performAction('navigateToUrl', `${process.env.MANAGE_CASE_BASE_URL}`);
          await page.context().pages()[0].bringToFront();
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
          await performAction('reviewOrderAndValidate', {
            taskName: 'Confirm order review',
            submitPayload: submitPayload
          });
        });

        await test.step(`And the user records and issues the order`, async () => {
          await performAction('recordAndIssueOrder', { submitPayload: submitPayload });
          await performAction('checkYourAnswersAndIssueOrder', { submitPayload: submitPayload });
        });

        await test.step(`Then the user sees the order issued confirmation and returns to the case summary`, async () => {
          await performAction('confirmOrderIssued', { submitPayload: submitPayload });
        });

        await test.step(`Then the user sees the order document in the Case File view`, async () => {
          await performAction('clickTab', home.caseFileView);
          await performAction('validateCaseFileViewIndividualFolder', {
            folder: 'Orders and Notice of Hearings',
            caseWorkerUpload: [makeAnOrder.finalOrderHiddenDoc]
          });
        });
      }
    });

  test('Judicial Orders - Judge creates an order deciding the application Freeform in their own wording',
    {
      tag: ['@HO'],
      annotation: [
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-7447` },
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

      await test.step(`And the user selects "Freeform" for each application`, async () => {
        for (const [index] of defendantUserDetails.entries()) {
          await performAction('makeAnOrderApplicationsSection', {
            question: `${makeAnOrder.appDecisionHiddenQuestion} GA${index + 1}?`,
            option: makeAnOrder.decisionHiddenOptions[5],
            appType: `GA${index + 1}: Adjourn the hearing`,
            index: index
          });
        }
      });

      await test.step(`And the user adjourns the claim generally`, async () => {
        await performAction('makeAnOrderClaimSection', {
          ...claimAdjournmentTab,
          submitPayload: submitPayload,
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

      await test.step(`And the user writes the decision on each application in the order`, async () => {
        await performAction('writeFreeformDecisionsInOrder');
      });

      await test.step(`Then the user validates the order preview, which has the judge's own wording for the applications`, async () => {
        await performAction('validateOrderPreview', { judicialUser: user.judicialJudgeUser });
      });

      await test.step(`And the user confirms and makes the judicial order`, async () => {
        await performAction('confirmMakeJudicialOrder', { submitPayload: submitPayload });
      });

      if (makeAnOrder.runE2E === 'YES') {

        await test.step(`Given the hearing centre admin logs in to the Manage Cases application`, async () => {
          await clearBrowserSession(page, context);
          await performAction('navigateToUrl', `${process.env.MANAGE_CASE_BASE_URL}`);
          await page.context().pages()[0].bringToFront();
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
          await performAction('reviewOrderAndValidate', {
            taskName: 'Confirm order review',
            submitPayload: submitPayload
          });
        });

        await test.step(`And the user records and issues the order`, async () => {
          await performAction('recordAndIssueOrder', { submitPayload: submitPayload });
          await performAction('checkYourAnswersAndIssueOrder', { submitPayload: submitPayload });
        });

        await test.step(`Then the user sees the order issued confirmation and returns to the case summary`, async () => {
          await performAction('confirmOrderIssued', { submitPayload: submitPayload });
        });

        await test.step(`Then the user sees the order document in the Case File view`, async () => {
          await performAction('clickTab', home.caseFileView);
          await performAction('validateCaseFileViewIndividualFolder', {
            folder: 'Orders and Notice of Hearings',
            caseWorkerUpload: [makeAnOrder.finalOrderHiddenDoc]
          });
        });
      }
    });

  test('Judicial Orders - Judge sees errors for missing or invalid answers on the Adjournment tab',
    {
      tag: ['@HO'],
      annotation: [
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-6375` },
        { type: 'ac', description: 'Adjournment type, further hearing conditions, time estimate, invalid date and time, currency, costs and staff message validations' },
      ],
    },
    async () => {
      const errors = makeAnOrder.errors;
      await performAction('fetchCurrentUserAPI', { email: user.judicialJudgeUser.email });
      await test.step(`Given the user selects the "Make an Order" event from the event dropdown`, async () => {
        await performAction('selectAnEvent', { eventType: caseSummary.makeAnOrder });
        await performValidation('mainHeader', makeAnOrder.mainHeader);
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

      await test.step(`When the user opens the Adjournment tab, ticks Costs and Staff message, and sends the order without answering them`, async () => {
        await performAction('check', { question: claimAdjournmentTab.question, option: claimAdjournmentTab.option });
        await performAction('clickTab', makeAnOrder.adjournmentTab);
        await performAction('check', makeAnOrder.costCheckBox);
        await performAction('makeAnOrderStaffMessage', { message: '' });
        await performAction('validateMakeAnOrderErrors', {
          expected: [errors.adjournmentType, errors.costsOrder, errors.staffMessageEmpty],
        });
      });

      await test.step(`And the user selects "Adjourned for further hearing" with no condition or time estimate, and a staff message over 30,000 characters`, async () => {
        await performAction('makeAnOrderCostsSection', {
          question: makeAnOrder.neitherPartyQuestion,
          option: makeAnOrder.neitherPartyCostsRadioOption[1],
        });
        await performAction('makeAnOrderStaffMessage', { message: 'a'.repeat(makeAnOrder.staffMessageMaxLength + 1) });
        await performAction('makeAnOrderClaimSection', {
          ...claimAdjournmentTab,
          submitPayload: submitPayload,
          adjournment: { type: makeAnOrder.adjournedForFurtherHearingOption },
        });
        await performAction('validateMakeAnOrderErrors', {
          expected: [errors.furtherHearingCondition, errors.timeEstimate, errors.staffMessageTooLong],
          absent: [errors.adjournmentType, errors.costsOrder, errors.staffMessageEmpty],
        });
      });

      await test.step(`And the user enters an invalid specific date, time of hearing and time estimate`, async () => {
        await performAction('makeAnOrderStaffMessage', { message: 'a'.repeat(makeAnOrder.staffMessageMaxLength) });
        await performAction('makeAnOrderClaimSection', {
          ...claimAdjournmentTab,
          submitPayload: submitPayload,
          adjournment: {
            type: makeAnOrder.adjournedForFurtherHearingOption,
            when: makeAnOrder.specificDateOption,
            // 31 February never exists, so any year makes it invalid
            date: { day: '31', month: '2', year: String(new Date().getFullYear() + 1) },
            time: '25:99',
            timeEstimate: { days: '0', hours: '1', minutes: '75' },
          },
        });
        await performAction('validateMakeAnOrderErrors', {
          expected: [errors.adjournmentDate, errors.timeOfHearing, errors.timeEstimate],
          absent: [errors.furtherHearingCondition, errors.staffMessageTooLong],
        });
      });

      await test.step(`And the user enters a historic date and valid time, and ticks a direction without its date`, async () => {
        await performAction('makeAnOrderClaimSection', {
          ...claimAdjournmentTab,
          submitPayload: submitPayload,
          adjournment: {
            type: makeAnOrder.adjournedForFurtherHearingOption,
            when: makeAnOrder.specificDateOption,
            date: calendarDaysFromToday(-365),
            time: '10:30',
            timeEstimate: { days: '0', hours: '1', minutes: '0' },
            directions: [{ option: makeAnOrder.defenceDirection }],
          },
        });
        await performAction('validateMakeAnOrderErrors', {
          expected: [errors.defenceDate],
          absent: [errors.adjournmentDate, errors.timeOfHearing, errors.timeEstimate],
        });
      });

      await test.step(`And the user switches to "Adjourned generally" with invalid amounts and no dates`, async () => {
        await performAction('makeAnOrderClaimSection', {
          ...claimAdjournmentTab,
          submitPayload: submitPayload,
          adjournment: {
            type: makeAnOrder.adjournedGenerallyOption,
            oneOff: { amount: '-5' },
            regular: { amount: '10.123' },
            restore: {},
          },
        });
        await performAction('validateMakeAnOrderErrors', {
          expected: [errors.oneOffAmount, errors.oneOffDate, errors.regularAmount, errors.firstPaymentDate, errors.restoreDate],
          absent: [errors.defenceDate],
        });
      });

      await test.step(`And the user enters an amount over £1 billion`, async () => {
        await performAction('makeAnOrderClaimSection', {
          ...claimAdjournmentTab,
          submitPayload: submitPayload,
          adjournment: {
            type: makeAnOrder.adjournedGenerallyOption,
            oneOff: { amount: '1000000000.01', date: calendarDaysFromToday(80) },
            regular: { amount: '10.12', frequency: makeAnOrder.paymentFrequencyOptions[0], date: calendarDaysFromToday(110) },
            restore: { date: calendarDaysFromToday(170) },
          },
        });
        await performAction('validateMakeAnOrderErrors', {
          expected: [errors.oneOffAmountOverLimit],
          absent: [errors.oneOffAmount, errors.oneOffDate, errors.regularAmount, errors.firstPaymentDate, errors.restoreDate],
        });
      });

      await test.step(`Then the user corrects the amount to £1 billion and sends the order for caseworker review`, async () => {
        await performAction('makeAnOrderClaimSection', {
          ...claimAdjournmentTab,
          submitPayload: submitPayload,
          adjournment: { type: makeAnOrder.adjournedGenerallyOption, oneOff: { amount: '1000000000' } },
        });
        await performAction('makeAnOrderNoticeSection', {
          question: makeAnOrder.noticeQuestion,
          option: makeAnOrder.noticeRadioOptions[2],
        });
        await performAction('clickButton', makeAnOrder.sendOrderToCaseworkerForReviewButton);
        await performAction('confirmMakeJudicialOrder', { submitPayload: submitPayload });
      });
    });

  test('Judicial Orders - Judge creates a suspended possession order with payment conditions, a money judgment and costs on the same terms',
    {
      tag: ['@HO'],
      annotation: [
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-7447` },
        { type: 'ac', description: `Suspended possession tab, possession by date and time, payment conditions, frequency, money judgment and adjournment, warrant on notice, transfer to High Court, costs, answers kept, staff message, send for caseworker review` },
      ],
    },
    async ({ page, context }) => {
      await performAction('fetchCurrentUserAPI', { email: user.judicialJudgeUser.email });
      await test.step(`Given the user selects the "Make an Order" event from the event dropdown`, async () => {
        await performAction('selectAnEvent', { eventType: caseSummary.makeAnOrder });
        await performValidation('mainHeader', makeAnOrder.mainHeader);
      });

      await test.step(`And the user dismisses each application`, async () => {
        for (const [index] of defendantUserDetails.entries()) {
          await performAction('makeAnOrderApplicationsSection', {
            question: `${makeAnOrder.appDecisionHiddenQuestion} GA${index + 1}?`,
            option: makeAnOrder.decisionHiddenOptions[2],
            appType: `GA${index + 1}: Adjourn the hearing`,
            index: index
          });
        }
      });

      await test.step(`When the user opens the Suspended possession tab, the possession by date defaults to 14 days and can be changed to 28 or 42 days or typed in`, async () => {
        await performAction('makeAnOrderSuspendedPossession', {
          submitPayload: submitPayload,
          suspended: {
            checkPossessionByPills: true,
            possessionBy: { pillDays: randomPillDays() },
            time: '16:00',
          },
        });
      });

      await test.step(`And the user suspends possession on payment of the arrears by a one-off payment and fortnightly payments`, async () => {
        await performAction('makeAnOrderSuspendedPossession', {
          suspended: {
            arrears: randomAmount(),
            oneOff: { amount: randomAmount(), date: { pillDays: randomPillDays() } },
            instalments: { amount: randomAmount(), frequency: makeAnOrder.paymentFrequencyOptions[1], date: { pillDays: randomPillDays() } },
          },
        });
      });

      await test.step(`And the user enters a money judgment for the arrears, suspended on the same terms, which clears the money claim adjourned`, async () => {
        await performAction('makeAnOrderSuspendedPossession', {
          suspended: {
            checkMoneyOptionsExclusive: true,
            moneyJudgment: { sameTerms: true },
            warrantOnNotice: true,
            transferToHighCourt: { limitToBailiffsFees: false },
          },
        });
      });

      await test.step(`And the user orders the defendant to pay the claimant's fixed costs on the same terms as the suspension`, async () => {
        await performAction('makeAnOrderCostsSection', {
          question: makeAnOrder.claimantCostsQuestion,
          option: makeAnOrder.claimantCostsRadioOption[0],
          amount: randomAmount(),
          sameTerms: true,
        });
      });

      await test.step(`And the answers on the Suspended possession tab are kept after unticking a payment and changing tab`, async () => {
        await performAction('verifyAdjournmentAnswersRetained', {
          tab: makeAnOrder.suspendedPossessionTab,
          checkBox: makeAnOrder.oneOffPaymentCheckBox,
          otherTab: makeAnOrder.outrightPossessionTab,
        });
      });

      await test.step(`And the user leaves a message for court staff, which is not part of the order`, async () => {
        await performAction('makeAnOrderStaffMessage', { message: makeAnOrder.staffMessageSpecialCharacters });
      });

      await test.step(`And the user provides the notice details`, async () => {
        await performAction('makeAnOrderNoticeSection', {
          question: makeAnOrder.noticeQuestion,
          option: makeAnOrder.noticeRadioOptions[Math.floor(Math.random() * makeAnOrder.noticeRadioOptions.length)],
        });
      });

      await test.step(`Then the user validates the order preview and sends the order for caseworker review`, async () => {
        await performAction('validateOrderPreview', { judicialUser: user.judicialJudgeUser });
      });

      await test.step(`And the user sees the "Order sent to caseworker for review" confirmation`, async () => {
        await performAction('confirmMakeJudicialOrder', { submitPayload: submitPayload });
      });

      if (makeAnOrder.runE2E === 'YES') {

        await test.step(`Given the hearing centre admin logs in to the Manage Cases application`, async () => {
          await clearBrowserSession(page, context);
          await performAction('navigateToUrl', `${process.env.MANAGE_CASE_BASE_URL}`);
          await page.context().pages()[0].bringToFront();
          await dismissCookieBanner(page, 'additional');
          await performAction('login', user.hearingCenterAdmin);
          await dismissCookieBanner(page, 'analytics');
        });

        await test.step(`And the user navigates to the case summary page`, async () => {
          await performAction('navigateToUrl', `${process.env.MANAGE_CASE_BASE_URL}/cases/case-details/PCS/${getCaseTypeId()}/${process.env.CASE_NUMBER}#Summary`);
          await performValidation('mainHeader', home.caseSummary);
        });

        await test.step(`When the user assigns the "Confirm order review" task created for the order to themselves`, async () => {
          await performAction('clickTab', home.tasks);
          await performAction('assignTaskToMe', 'Confirm order review');
        });

        await test.step(`Then the user reviews the suspended possession order the judge sent`, async () => {
          await performAction('reviewOrderAndValidate', {
            taskName: 'Confirm order review',
            submitPayload: submitPayload
          });
        });
      }
    });

  test('Judicial Orders - Judge sees errors for missing or invalid answers on the Suspended possession tab',
    {
      tag: ['@HO'],
      annotation: [
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-7447` },
        { type: 'ac', description: `Possession by date and time, money judgment arrears, payment amounts and dates, currency validations, costs and staff message validations; suspended on current rent alone` },
      ],
    },
    async () => {
      const errors = makeAnOrder.errors;
      const tab = makeAnOrder.suspendedPossessionTab;
      await performAction('fetchCurrentUserAPI', { email: user.judicialJudgeUser.email });
      await test.step(`Given the user selects the "Make an Order" event from the event dropdown`, async () => {
        await performAction('selectAnEvent', { eventType: caseSummary.makeAnOrder });
        await performValidation('mainHeader', makeAnOrder.mainHeader);
      });

      await test.step(`And the user dismisses each application`, async () => {
        for (const [index] of defendantUserDetails.entries()) {
          await performAction('makeAnOrderApplicationsSection', {
            question: `${makeAnOrder.appDecisionHiddenQuestion} GA${index + 1}?`,
            option: makeAnOrder.decisionHiddenOptions[2],
            appType: `GA${index + 1}: Adjourn the hearing`,
            index: index
          });
        }
      });

      await test.step(`When the user enters an invalid time, ticks a money judgment and both payments without amounts or dates, ticks Costs and Staff message without answering them, and clears the possession by date`, async () => {
        await performAction('makeAnOrderSuspendedPossession', {
          submitPayload: submitPayload,
          suspended: {
            time: '25:00',
            arrears: '',
            oneOff: {},
            instalments: {},
            moneyJudgment: {},
          },
        });
        await performAction('check', makeAnOrder.costCheckBox);
        await performAction('makeAnOrderStaffMessage', { message: '' });
        // Cleared last: ticking a box fills an empty possession by date with the 14 day default again
        await performAction('makeAnOrderSuspendedPossession', { suspended: { possessionBy: 'clear' } });
        await performAction('validateMakeAnOrderErrors', {
          reopenTab: tab,
          expected: [
            errors.possessionDate, errors.possessionTime, errors.moneyJudgmentArrears,
            errors.oneOffAmount, errors.oneOffDate, errors.regularAmount, errors.firstPaymentDate,
            errors.costsOrder, errors.staffMessageEmpty,
          ],
        });
      });

      await test.step(`And the user enters a historic date, negative arrears, an amount with 3 decimal places, an amount over £1 billion, fixed costs without an amount and a staff message over 30,000 characters`, async () => {
        await performAction('makeAnOrderSuspendedPossession', {
          suspended: {
            possessionBy: calendarDaysFromToday(-30),
            time: '16:00',
            arrears: '-5',
            oneOff: { amount: '10.123', date: calendarDaysFromToday(0) },
            instalments: { amount: '1000000000.01', date: calendarDaysFromToday(-7) },
          },
        });
        await performAction('makeAnOrderCostsSection', {
          question: makeAnOrder.claimantCostsQuestion,
          option: makeAnOrder.claimantCostsRadioOption[0],
          amount: '',
        });
        await performAction('makeAnOrderStaffMessage', { message: 'a'.repeat(makeAnOrder.staffMessageMaxLength + 1) });
        await performAction('validateMakeAnOrderErrors', {
          reopenTab: tab,
          expected: [errors.moneyJudgmentArrears, errors.oneOffAmount, errors.regularAmountOverLimit, errors.fixedCostsAmount, errors.staffMessageTooLong],
          absent: [errors.possessionDate, errors.possessionTime, errors.oneOffDate, errors.firstPaymentDate, errors.costsOrder, errors.staffMessageEmpty],
        });
      });

      await test.step(`And the user enters arrears without a money judgment as an amount over £1 billion`, async () => {
        await performAction('makeAnOrderSuspendedPossession', {
          suspended: {
            moneyJudgment: false,
            arrears: '1000000000.01',
            oneOff: { amount: '10.12' },
            instalments: { amount: '1000000000' },
          },
        });
        await performAction('makeAnOrderCostsSection', {
          question: makeAnOrder.neitherPartyQuestion,
          option: makeAnOrder.neitherPartyCostsRadioOption[1],
        });
        await performAction('makeAnOrderStaffMessage', { message: 'a'.repeat(makeAnOrder.staffMessageMaxLength) });
        await performAction('validateMakeAnOrderErrors', {
          reopenTab: tab,
          expected: [errors.arrearsOverLimit],
          absent: [errors.moneyJudgmentArrears, errors.oneOffAmount, errors.regularAmountOverLimit, errors.fixedCostsAmount, errors.staffMessageTooLong],
        });
      });

      await test.step(`Then the user suspends possession on payment of the current rent alone, with no arrears or payments, and sends the order for caseworker review`, async () => {
        await performAction('makeAnOrderSuspendedPossession', {
          suspended: { arrears: '', oneOff: false, instalments: false, time: '' },
        });
        await performAction('makeAnOrderNoticeSection', {
          question: makeAnOrder.noticeQuestion,
          option: makeAnOrder.noticeRadioOptions[2],
        });
        await performAction('validateOrderPreview', { judicialUser: user.judicialJudgeUser });
        await performAction('confirmMakeJudicialOrder', { submitPayload: submitPayload });
      });
    });

  test('Judicial Orders - Judge creates an outright possession order with a money judgment, damages for unlawful occupation, transfer to High Court and costs',
    {
      tag: ['@HO'],
      annotation: [
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-7447` },
        { type: 'ac', description: `Outright possession tab selected by default, possession on or before with +14/+28/+42 days, typed date and time, grounds and details, money judgment with judgment for arrears and the above sums paid by an initial payment, the balance and regular payments, frequency, damages for unlawful occupation, transfer to High Court, costs, answers kept, staff message, send for caseworker review` },
      ],
    },
    async ({ page, context }) => {
      await performAction('fetchCurrentUserAPI', { email: user.judicialJudgeUser.email });
      await test.step(`Given the user selects the "Make an Order" event from the event dropdown`, async () => {
        await performAction('selectAnEvent', { eventType: caseSummary.makeAnOrder });
        await performValidation('mainHeader', makeAnOrder.mainHeader);
      });

      await test.step(`And the user dismisses each application`, async () => {
        for (const [index] of defendantUserDetails.entries()) {
          await performAction('makeAnOrderApplicationsSection', {
            question: `${makeAnOrder.appDecisionHiddenQuestion} GA${index + 1}?`,
            option: makeAnOrder.decisionHiddenOptions[2],
            appType: `GA${index + 1}: Adjourn the hearing`,
            index: index
          });
        }
      });

      await test.step(`When the user chooses to make an order on the claim, the Outright possession tab is selected by default`, async () => {
        await performAction('makeAnOrderOutrightPossession', {
          submitPayload: submitPayload,
          outright: { checkDefaultTab: true },
        });
      });

      const possessionPillDays = randomPillDays();
      await test.step(`And the user selects possession on or before, which defaults to 14 days and can be changed to 28 or 42 days or typed in, with a time (picked ${possessionPillDays} days)`, async () => {
        await performAction('makeAnOrderOutrightPossession', {
          outright: {
            possession: { checkPills: true, by: { pillDays: randomPillDays() }, time: '16:00' },
          },
        });
      });

      await test.step(`And the user selects discretionary grounds with details of the grounds`, async () => {
        await performAction('makeAnOrderOutrightPossession', {
          outright: {
            grounds: { type: 'Discretionary', details: 'Ground 10 (rent arrears) & Ground 12 – breach of tenancy' },
          },
        });
      });

      await test.step(`And the user enters a money judgment for the arrears and interest, paid by an initial payment, the balance and fortnightly payments`, async () => {
        await performAction('makeAnOrderOutrightPossession', {
          outright: {
            moneyJudgment: {
              arrears: { arrears: randomAmount(1000, 1500), interest: randomAmount(100, 150) },
              paidBy: {
                initial: { amount: randomAmount(300, 500), date: { pillDays: randomPillDays() }, balance: { date: { pillDays: randomPillDays() } } },
                regular: { amount: randomAmount(50, 100), frequency: makeAnOrder.paymentFrequencyOptions[1], date: { pillDays: randomPillDays() } },
              },
            },
          },
        });
      });

      await test.step(`And the user orders damages for unlawful occupation from a historic date and transfers the order to the High Court`, async () => {
        await performAction('makeAnOrderOutrightPossession', {
          outright: {
            useOccupation: { rate: randomAmount(10, 50), from: calendarDaysFromToday(-30) },
            transferToHighCourt: { limitToBailiffsFees: true },
          },
        });
      });

      await test.step(`And the user orders the defendant to pay the claimant's fixed costs`, async () => {
        await performAction('makeAnOrderCostsSection', {
          question: makeAnOrder.claimantCostsQuestion,
          option: makeAnOrder.claimantCostsRadioOption[0],
          amount: randomAmount(100, 150),
        });
      });

      await test.step(`And the answers on the Outright possession tab are kept after unticking the money judgment and changing tab`, async () => {
        await performAction('verifyAdjournmentAnswersRetained', {
          tab: makeAnOrder.outrightPossessionTab,
          checkBox: makeAnOrder.moneyJudgmentCheckBox,
          otherTab: makeAnOrder.suspendedPossessionTab,
        });
      });

      await test.step(`And the user leaves a message for court staff, which is not part of the order`, async () => {
        await performAction('makeAnOrderStaffMessage', { message: makeAnOrder.staffMessageSpecialCharacters });
      });

      await test.step(`And the user provides the notice details`, async () => {
        await performAction('makeAnOrderNoticeSection', {
          question: makeAnOrder.noticeQuestion,
          option: makeAnOrder.noticeRadioOptions[Math.floor(Math.random() * makeAnOrder.noticeRadioOptions.length)],
        });
      });

      await test.step(`Then the user validates the order preview and sends the order for caseworker review`, async () => {
        await performAction('validateOrderPreview', { judicialUser: user.judicialJudgeUser });
      });

      await test.step(`And the user sees the "Order sent to caseworker for review" confirmation`, async () => {
        await performAction('confirmMakeJudicialOrder', { submitPayload: submitPayload });
      });

      if (makeAnOrder.runE2E === 'YES') {
        await test.step(`Given the hearing centre admin logs in to the Manage Cases application`, async () => {
          await clearBrowserSession(page, context);
          await performAction('navigateToUrl', `${process.env.MANAGE_CASE_BASE_URL}`);
          await page.context().pages()[0].bringToFront();
          await dismissCookieBanner(page, 'additional');
          await performAction('login', user.hearingCenterAdmin);
          await dismissCookieBanner(page, 'analytics');
        });

        await test.step(`And the user navigates to the case summary page`, async () => {
          await performAction('navigateToUrl', `${process.env.MANAGE_CASE_BASE_URL}/cases/case-details/PCS/${getCaseTypeId()}/${process.env.CASE_NUMBER}#Summary`);
          await performValidation('mainHeader', home.caseSummary);
        });

        await test.step(`When the user assigns the "Confirm order review" task created for the order to themselves`, async () => {
          await performAction('clickTab', home.tasks);
          await performAction('assignTaskToMe', 'Confirm order review');
        });

        await test.step(`Then the user reviews the outright possession order the judge sent`, async () => {
          await performAction('reviewOrderAndValidate', {
            taskName: 'Confirm order review',
            submitPayload: submitPayload
          });
        });
      }
    });

  test('Judicial Orders - Judge sees errors for missing or invalid answers on the Outright possession tab',
    {
      tag: ['@HO'],
      annotation: [
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-7447` },
        { type: 'ac', description: `Possession and grounds mandatory, possession date and time, grounds details character limit, judgment for arrears, payment options, currency validations (negative, 3 decimal places, over £1 billion), date validations, costs and staff message validations; possession forthwith` },
      ],
    },
    async () => {
      const errors = makeAnOrder.errors;
      const tab = makeAnOrder.outrightPossessionTab;
      await performAction('fetchCurrentUserAPI', { email: user.judicialJudgeUser.email });
      await test.step(`Given the user selects the "Make an Order" event from the event dropdown`, async () => {
        await performAction('selectAnEvent', { eventType: caseSummary.makeAnOrder });
        await performValidation('mainHeader', makeAnOrder.mainHeader);
      });

      await test.step(`And the user dismisses each application`, async () => {
        for (const [index] of defendantUserDetails.entries()) {
          await performAction('makeAnOrderApplicationsSection', {
            question: `${makeAnOrder.appDecisionHiddenQuestion} GA${index + 1}?`,
            option: makeAnOrder.decisionHiddenOptions[2],
            appType: `GA${index + 1}: Adjourn the hearing`,
            index: index
          });
        }
      });

      await test.step(`When the user answers neither possession nor grounds, ticks a money judgment, damages, Costs and Staff message without answering them`, async () => {
        await performAction('makeAnOrderOutrightPossession', {
          submitPayload: submitPayload,
          outright: {
            checkDefaultTab: true,
            moneyJudgment: {},
            useOccupation: { rate: '' },
          },
        });
        await performAction('check', makeAnOrder.costCheckBox);
        await performAction('makeAnOrderStaffMessage', { message: '' });
        await performAction('validateMakeAnOrderErrors', {
          reopenTab: tab,
          expected: [
            errors.outrightPossession, errors.groundsType, errors.judgmentForArrears,
            errors.useOccupationRate, errors.useOccupationDate, errors.costsOrder, errors.staffMessageEmpty,
          ],
        });
      });

      await test.step(`And the user clears the possession date, enters an invalid time, grounds details over 100 characters, negative arrears, interest with 3 decimal places, a daily rate over £1 billion, fixed costs without an amount and a staff message over 30,000 characters`, async () => {
        await performAction('makeAnOrderOutrightPossession', {
          outright: {
            possession: { time: '25:00' },
            grounds: { type: 'Mandatory', details: 'a'.repeat(makeAnOrder.groundsDetailsMaxLength + 1) },
            moneyJudgment: {
              arrears: { arrears: '-5', interest: '10.123' },
              paidBy: {},
            },
            useOccupation: { rate: '1000000000.01', from: calendarDaysFromToday(0) },
          },
        });
        await performAction('makeAnOrderCostsSection', {
          question: makeAnOrder.claimantCostsQuestion,
          option: makeAnOrder.claimantCostsRadioOption[0],
          amount: '',
        });
        await performAction('makeAnOrderStaffMessage', { message: 'a'.repeat(makeAnOrder.staffMessageMaxLength + 1) });
        // Cleared last: ticking a box fills an empty possession date with the 14 day default again
        await performAction('makeAnOrderOutrightPossession', { outright: { possession: { by: 'clear' } } });
        await performAction('validateMakeAnOrderErrors', {
          reopenTab: tab,
          expected: [
            errors.possessionDate, errors.possessionTime, errors.groundsDetailsTooLong, errors.arrearsAmount,
            errors.interestAmount, errors.paymentPlan, errors.useOccupationRateOverLimit, errors.costsAmount, errors.staffMessageTooLong,
          ],
          absent: [
            errors.outrightPossession, errors.groundsType, errors.judgmentForArrears,
            errors.useOccupationDate, errors.costsOrder, errors.staffMessageEmpty,
          ],
        });
      });

      await test.step(`And the user enters a historic possession date, ticks an initial payment, the balance and regular payments without amounts or dates, and enters a regular payment over £1 billion`, async () => {
        await performAction('makeAnOrderOutrightPossession', {
          outright: {
            possession: { by: calendarDaysFromToday(-30), time: '16:00' },
            grounds: { details: 'a'.repeat(makeAnOrder.groundsDetailsMaxLength) },
            moneyJudgment: {
              arrears: { arrears: '1250.5', interest: '' },
              paidBy: {
                initial: { amount: '', balance: {} },
                regular: { amount: '1000000000.01' },
              },
            },
            // £1 billion is the upper limit, so it is accepted
            useOccupation: { rate: '1000000000' },
          },
        });
        await performAction('makeAnOrderCostsSection', {
          question: makeAnOrder.claimantCostsQuestion,
          option: makeAnOrder.claimantCostsRadioOption[0],
          amount: '125.75',
        });
        await performAction('makeAnOrderStaffMessage', { message: 'a'.repeat(makeAnOrder.staffMessageMaxLength) });
        await performAction('validateMakeAnOrderErrors', {
          reopenTab: tab,
          expected: [errors.paymentAmount, errors.paymentDate, errors.balanceDate, errors.regularAmountOverLimit, errors.firstPaymentDate],
          absent: [
            errors.possessionDate, errors.possessionTime, errors.groundsDetailsTooLong, errors.arrearsAmount, errors.interestAmount,
            errors.paymentPlan, errors.useOccupationRateOverLimit, errors.costsAmount, errors.staffMessageTooLong,
          ],
        });
      });

      await test.step(`Then the user orders possession forthwith, corrects the payments, and sends the order for caseworker review`, async () => {
        await performAction('makeAnOrderOutrightPossession', {
          outright: {
            possession: 'forthwith',
            moneyJudgment: {
              paidBy: {
                initial: { amount: '250.50', date: calendarDaysFromToday(7), balance: { date: { pillDays: 14 } } },
                regular: { amount: '75', date: { pillDays: 28 } },
              },
            },
            useOccupation: false,
          },
        });
        await performAction('makeAnOrderNoticeSection', {
          question: makeAnOrder.noticeQuestion,
          option: makeAnOrder.noticeRadioOptions[2],
        });
        await performAction('validateOrderPreview', { judicialUser: user.judicialJudgeUser });
        await performAction('confirmMakeJudicialOrder', { submitPayload: submitPayload });
      });
    });


  test('Judicial Orders - Judge creates a strike out/dismiss order on the claim with costs and a staff message',
    {
      tag: ['@HO'],
      annotation: [
        { type: 'jira', description: `The corresponding jira ticket : https://hmcts.atlassian.net/browse/HDPI-7447` },
        { type: 'ac', description: `Strike out/dismiss tab, Claim checkbox and struck out/dismissed radios mandatory, costs optional but an option must be chosen, staff message mandatory once ticked with a 30,000 character limit and special characters, answers kept after unticking the claim and changing tab, order preview, send for caseworker review` },
      ],
    },
    async ({ page, context }) => {
      const errors = makeAnOrder.errors;
      const tab = makeAnOrder.strikeOutTab;
      const claimOutcome = makeAnOrder.strikeOutClaimOptions[Math.floor(Math.random() * makeAnOrder.strikeOutClaimOptions.length)];
      await performAction('fetchCurrentUserAPI', { email: user.judicialJudgeUser.email });
      await test.step(`Given the user selects the "Make an Order" event from the event dropdown`, async () => {
        await performAction('selectAnEvent', { eventType: caseSummary.makeAnOrder });
        await performValidation('mainHeader', makeAnOrder.mainHeader);
      });

      await test.step(`And the user dismisses each application`, async () => {
        for (const [index] of defendantUserDetails.entries()) {
          await performAction('makeAnOrderApplicationsSection', {
            question: `${makeAnOrder.appDecisionHiddenQuestion} GA${index + 1}?`,
            option: makeAnOrder.decisionHiddenOptions[2],
            appType: `GA${index + 1}: Adjourn the hearing`,
            index: index
          });
        }
      });

      await test.step(`When the user chooses to make an order on the claim and opens the Strike out/dismiss tab, the Claim is ticked with "Claim struck out" and "Claim dismissed" offered`, async () => {
        await performAction('makeAnOrderStrikeOut', { checkDefaults: true });
      });

      await test.step(`And the user unticks the Claim, ticks Costs and Staff message without answering them, and sends the order`, async () => {
        await performAction('makeAnOrderStrikeOut', { claim: false });
        await performAction('check', makeAnOrder.costCheckBox);
        await performAction('makeAnOrderStaffMessage', { message: '' });
        await performAction('validateMakeAnOrderErrors', {
          reopenTab: tab,
          expected: [errors.strikeOutSubject, errors.costsOrder, errors.staffMessageEmpty],
        });
      });

      await test.step(`And the user ticks the Claim without choosing an outcome, orders fixed costs and enters a staff message over 30,000 characters`, async () => {
        await performAction('makeAnOrderStrikeOut', { claim: '' });
        await performAction('makeAnOrderCostsSection', {
          question: makeAnOrder.claimantCostsQuestion,
          option: makeAnOrder.claimantCostsRadioOption[0],
          amount: randomAmount(),
        });
        await performAction('makeAnOrderStaffMessage', { message: 'a'.repeat(makeAnOrder.staffMessageMaxLength + 1) });
        await performAction('validateMakeAnOrderErrors', {
          reopenTab: tab,
          expected: [errors.strikeOutClaimOutcome, errors.staffMessageTooLong],
          absent: [errors.strikeOutSubject, errors.costsOrder, errors.staffMessageEmpty],
        });
      });

      await test.step(`And the user chooses "${claimOutcome}" and leaves a message for court staff with special characters, which is not part of the order`, async () => {
        await performAction('makeAnOrderStrikeOut', { claim: claimOutcome });
        await performAction('makeAnOrderStaffMessage', { message: makeAnOrder.staffMessageSpecialCharacters });
      });

      await test.step(`And the answers on the Strike out/dismiss tab are kept after unticking the Claim and changing tab`, async () => {
        await performAction('verifyAdjournmentAnswersRetained', {
          tab: tab,
          checkBox: makeAnOrder.strikeOutClaimCheckBox,
          otherTab: makeAnOrder.suspendedPossessionTab,
        });
      });

      await test.step(`And the user provides the notice details`, async () => {
        await performAction('makeAnOrderNoticeSection', {
          question: makeAnOrder.noticeQuestion,
          option: makeAnOrder.noticeRadioOptions[Math.floor(Math.random() * makeAnOrder.noticeRadioOptions.length)],
        });
      });

      await test.step(`Then the user validates the order preview and sends the order for caseworker review`, async () => {
        await performAction('validateOrderPreview', { judicialUser: user.judicialJudgeUser });
      });

      await test.step(`And the user sees the "Order sent to caseworker for review" confirmation`, async () => {
        await performAction('confirmMakeJudicialOrder', { submitPayload: submitPayload });
      });
      if (makeAnOrder.runE2E === 'YES') {
        await test.step(`Given the hearing centre admin logs in to the Manage Cases application`, async () => {
          await clearBrowserSession(page, context);
          await performAction('navigateToUrl', `${process.env.MANAGE_CASE_BASE_URL}`);
          await page.context().pages()[0].bringToFront();
          await dismissCookieBanner(page, 'additional');
          await performAction('login', user.hearingCenterAdmin);
          await dismissCookieBanner(page, 'analytics');
        });

        await test.step(`And the user navigates to the case summary page`, async () => {
          await performAction('navigateToUrl', `${process.env.MANAGE_CASE_BASE_URL}/cases/case-details/PCS/${getCaseTypeId()}/${process.env.CASE_NUMBER}#Summary`);
          await performValidation('mainHeader', home.caseSummary);
        });

        await test.step(`When the user assigns the "Confirm order review" task created for the order to themselves`, async () => {
          await performAction('clickTab', home.tasks);
          await performAction('assignTaskToMe', 'Confirm order review');
        });

        await test.step(`Then the user reviews the strike out/dismiss order the judge sent`, async () => {
          await performAction('reviewOrderAndValidate', {
            taskName: 'Confirm order review',
            submitPayload: submitPayload
          });
        });
      }
    });

});

async function clearBrowserSession(page: Page, context: BrowserContext): Promise<void> {
  await context.clearCookies();

  let storageInfo: { localStorageLength: number; sessionStorageLength: number } | undefined;
  try {
    storageInfo = await page.evaluate(() => {
      localStorage.clear();
      sessionStorage.clear();
      return {
        localStorageLength: localStorage.length,
        sessionStorageLength: sessionStorage.length,
      };
    });
  } catch (error) {
    // Storage is not accessible (page closed/crashed or on about:blank); cookies are still cleared
    console.warn(`clearBrowserSession: unable to clear web storage - ${(error as Error).message}`);
  }

  const cookies = await context.cookies();
  expect(cookies, 'Checking if all the cookies have cleared').toHaveLength(0);
  if (storageInfo) {
    expect(storageInfo.localStorageLength, 'Checking if local storage have cleared').toBe(0);
    expect(storageInfo.sessionStorageLength, 'Checking if session storage have cleared').toBe(0);
  }
}


