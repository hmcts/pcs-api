import { test } from '@utils/test-fixtures';
import { createCaseApiData, submitCaseApiData } from '@data/api-data';
import { caseSummary, user } from '@data/page-data';
import { staff } from '@data/user-data/staff.user.data';
import { makeAnOrder, reviewTheOrder } from '@data/page-data-figma/page-data-caseManagement-figma';
import { dismissCookieBanner } from '@config/cookie-banner';
import { caseInfo } from '@utils/actions/custom-actions';
import { initializeExecutor } from '@utils/controller';
import { initializeCMExecutor, performAction } from '@utils/controller-caseManagement';
import { PageContentValidation } from '@utils/validations/element-validations/pageContent.validation';

/*
 * HDPI-8399: a caseworker reviews the order a judge sent them, then edits it, continues towards issue, returns it to
 * the judge with a query or cancels. Skipped where the make-order-enabled LaunchDarkly flag is off.
 */

const propertyAddress = createCaseApiData.createCasePayload.propertyAddress;
const judgesOrder = {
  staffMessage: makeAnOrder.staffMessageInput,
  addedWording: makeAnOrder.addedWordingInput,
};

test.use({ storageState: undefined });

test.beforeEach(async ({ page, context }) => {
  // Work Allocation creates the caseworker's task asynchronously, on top of a judge and a caseworker journey.
  test.setTimeout(15 * 60 * 1000);
  await context.clearCookies();
  initializeExecutor(page);
  initializeCMExecutor(page);
  await performAction('skipTestIfLdFlagDisabled', 'make-order-enabled');

  await test.step('Given an issued possession claim', async () => {
    await performAction('createCaseAPI', { data: createCaseApiData.createCasePayload });
    await performAction('submitCaseAPI', { data: submitCaseApiData.submitCasePayload() });
    await performAction('updatePaymentAPI');
  });

  await test.step('And a judge has sent a free form order with a message for court staff to a caseworker for review', async () => {
    await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
    await dismissCookieBanner(page, 'additional');
    await performAction('login', user.judicialJudgeUser);
    await dismissCookieBanner(page, 'analytics');
    await performAction('navigateToSummaryPage');
    await performAction('selectAnEvent', { eventType: caseSummary.makeAnOrder });
    await performAction('judgeSendsFreeFormOrderForReview', judgesOrder);
    await performAction('signOut');
  });

  await test.step('And a caseworker is signed in and viewing the case', async () => {
    await performAction('login', {
      email: staff.pcs_hearing_centre_team_leader_email,
      password: process.env.IDAM_PCS_USER_PASSWORD,
    });
    await dismissCookieBanner(page, 'analytics');
    await performAction('navigateToSummaryPage');
  });
});

test.afterEach(async () => {
  if (caseInfo.id) {
    await performAction('deleteCaseRole', '[CLAIMANTSOLICITOR]');
  }
  PageContentValidation.finaliseTest();
});

test.describe('Case management: caseworker reviews an order @nightly', () => {
  test(
    "Caseworker opens the review task and sees the case, the judge's order, its warnings and the judge's message",
    {
      tag: ['@CM', '@regression'],
      annotation: [
        { type: 'issue', description: 'HDPI-8399' },
        {
          type: 'ac',
          description:
            'HDPI-8399 Display case number, Display possession property address, Display claimant name vs defendant ' +
            'name, Open the submitted order, Show the applicable warnings, Accessibility and GDS requirements',
        },
        {
          type: 'note',
          description:
            'The "changed generated wording" warning is covered by pcs-frontend behaviour tests ' +
            '(src/test/behaviour/confirm-order-review.test.ts), not here',
        },
      ],
    },
    async () => {
      await test.step('When they open the confirm order review task', async () => {
        await performAction('openOrderReviewTask');
      });

      await test.step(
        'Then the case number, property address and claimant vs defendant are shown at the top and cannot be changed',
        async () => {
          await performAction('validateReviewCaseDetails', {
            caseReference: caseInfo.fid,
            addressLine1: propertyAddress.AddressLine1,
            postcode: propertyAddress.PostCode,
          });
        }
      );

      await test.step(
        "And the judge's order, the custom order warning, the judge's edits and their message to staff are shown",
        async () => {
          await performAction('validateJudgesOrderAndWarnings', judgesOrder);
        }
      );

      await test.step('And the page meets accessibility requirements', async () => {
        await performAction('auditReviewPageAccessibility');
      });
    }
  );

  test(
    "Caseworker edits the order wording, restores the judge's wording and continues to record the order",
    {
      tag: ['@CM', '@regression'],
      annotation: [
        { type: 'issue', description: 'HDPI-8399' },
        { type: 'ac', description: 'HDPI-8399 Review, edit or return the order' },
        {
          type: 'note',
          description:
            'Retain the submitted and issued versions needs the order issued, which is not covered here (issue: HDPI-8478)',
        },
      ],
    },
    async () => {
      await test.step('Given the caseworker has opened the order to review', async () => {
        await performAction('openOrderReviewTask');
      });

      await test.step('When they change the wording of the order', async () => {
        await performAction('editOrderWording', {
          paragraph: judgesOrder.addedWording,
          text: reviewTheOrder.caseworkerEditInput,
        });
      });

      await test.step("And they restore the judge's wording", async () => {
        await performAction('restoreJudgesWording', {
          caseworkerEdit: reviewTheOrder.caseworkerEditInput,
          judgesWording: judgesOrder.addedWording,
        });
      });

      await test.step('Then they can continue to record the answers needed to issue the order', async () => {
        await performAction('continueToRecordAndIssue');
      });
    }
  );

  test(
    'Caseworker returns the order to the judge with a query',
    {
      tag: ['@CM', '@regression'],
      annotation: [
        { type: 'issue', description: 'HDPI-8399' },
        { type: 'ac', description: 'HDPI-8399 Review, edit or return the order' },
      ],
    },
    async () => {
      await test.step('Given the caseworker has opened the order to review', async () => {
        await performAction('openOrderReviewTask');
      });

      await test.step('When they try to return the order without a query, they are told to enter one', async () => {
        await performAction('validateReturnToJudgeErrors');
      });

      await test.step('And they return the order with a query for the judge', async () => {
        await performAction('returnOrderToJudge', { text: reviewTheOrder.queryInput });
      });

      await test.step('Then they are told the order has been referred to the judge', async () => {
        await performAction('validateOrderReferredToJudge');
      });
    }
  );

  test(
    'Caseworker cancels the review without returning or issuing the order',
    {
      tag: ['@CM', '@regression'],
      annotation: [
        { type: 'issue', description: 'HDPI-8399' },
        { type: 'ac', description: 'HDPI-8399 Review, edit or return the order' },
      ],
    },
    async () => {
      await test.step('Given the caseworker has opened the order to review', async () => {
        await performAction('openOrderReviewTask');
      });

      await test.step('When they cancel the review', async () => {
        await performAction('cancelOrderReview');
      });

      await test.step('Then they are back on the case and the order is still waiting for their review', async () => {
        await performAction('validateOrderReviewTaskStillOpen');
      });
    }
  );
});
