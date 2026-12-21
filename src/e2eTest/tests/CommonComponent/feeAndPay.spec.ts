import {
  initializeExecutor,
  performAction,
  performValidation
} from '@utils/controller';
import { caseNumber } from '@utils/actions/custom-actions/createCase.action';
import { expect, test } from '@utils/test-fixtures';
import { createCaseApiData, submitCaseApiData } from '@data/api-data';
import { getCaseTypeId } from '@utils/common/caseType.utils';
import { waitForSpinner } from '@utils/common/locator.utils';
import { SHORT_TIMEOUT, VERY_LONG_TIMEOUT } from 'playwright.config';
import { paymentStatus, unpaidServiceRequestReferences } from '@utils/common/feePayment.utils';
import { user } from '@data/page-data';
import {
  cancelPayment,
  caseSummary,
  confirmYourPayment,
  enterPaymentDetails,
  history,
  home,
  serviceRequest
} from '@data/index.selector.commonComponent';
import {BrowserContext, Page} from "@playwright/test";
import {refundAndRemission} from "@data/user-data/staff.user.data";
import {dismissCookieBanner} from '@config/cookie-banner';
import { clearCookiesAfterSignOutIfWelsh, reloadAfterSessionClearIfWelsh, switchToWelshIfEnabled } from '@utils/common/welsh.utils';
import { PageContentValidation } from '@utils/validations/element-validations/pageContent.validation';

const CALLBACK_TIMEOUT = 5 * 60 * 1000;

test.use({ storageState: undefined });

async function clearBrowserSession(page: Page, context: BrowserContext): Promise<void> {
  await context.clearCookies();
  await page.evaluate(() => {
    try {
      localStorage.clear();
      sessionStorage.clear();
    } catch {
      // Ignore if storage is not accessible
    }
  });
  await reloadAfterSessionClearIfWelsh(page);
}

test.beforeEach(async ({ page, context }) => {
  initializeExecutor(page);
  await performAction('createCaseAPI', { data: createCaseApiData.createCasePayload });
  await performAction('submitCaseAPI', { data: submitCaseApiData.submitCasePayloadNoDefendants() });
  await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
  await clearBrowserSession(page, context);
  await dismissCookieBanner(page, 'additional');
  await performAction('login', user.localAuthorityOrg1Usr1);
  await dismissCookieBanner(page, 'analytics');
  await switchToWelshIfEnabled(page);
  const url = `${process.env.MANAGE_CASE_BASE_URL}/cases/case-details/PCS/${getCaseTypeId()}/${process.env.CASE_NUMBER}#Service%20Request`;
  await performAction('navigateToUrl', url );
  await expect(async () => {
    await page.waitForURL(`${process.env.MANAGE_CASE_BASE_URL}/**/**/**/**/**#Service%20Request`);
  }).toPass({
    timeout: VERY_LONG_TIMEOUT,
  });
});

test.afterEach(async () => {
  if (caseNumber) {
    await performAction('deleteCaseRole', '[CLAIMANTSOLICITOR]');
  }
  PageContentValidation.finaliseTest();
});

test.describe('[Common Component Fee And Pay] @nightly @CC @feeAndPay' , async () => {
  test('Fee And Pay - Pay by account PBA', async ({ page, context }) => {
    await performAction('clickPayNowLink', serviceRequest.payNowLink);
    await performAction('selectPaymentTypePBA', {
      amountLabel: serviceRequest.amountToPayLabel,
      expectedAmount: serviceRequest.amount415,
      payByOption: serviceRequest.payByAccountRadioOption,
      pbaLabel: serviceRequest.selectPBALabel,
      pbaValue: serviceRequest.pbaIndex1,
      referenceLabel: serviceRequest.pbaReferenceLable,
      referenceText: serviceRequest.pbaReferenceInputText,
      confirmButton: serviceRequest.confirmPaymentButton,
    });
    await performValidation('mainHeader', serviceRequest.paymentSuccessMainHeader);
    await performAction('clickButton', serviceRequest.viewServiceRequestsLink);
    await clearBrowserSession(page, context);
    await performAction('login', { email: refundAndRemission.requesterEmail, password: process.env.IDAM_PCS_USER_PASSWORD });
    await switchToWelshIfEnabled(page);
    await performAction('verifyStatusInHistoryAndSummaryTab', {
      serviceReqTab: caseSummary.serviceRequestTab,
      historyTab: caseSummary.HistoryTab,
      status: serviceRequest.paidStatus,
      endState: history.endStateTableHeader,
      historyStatus: history.caseIssuedTableHeader
    });
  });

  test('Fee And Pay - Pay by Card', async ({ page, context, browser }) => {
    let unpaidReferences: string[] = [];
    await expect(async () => {
      unpaidReferences = await unpaidServiceRequestReferences();
      expect(unpaidReferences, 'the case has exactly one unpaid fee service request before paying').toHaveLength(1);
    }).toPass({ timeout: VERY_LONG_TIMEOUT });
    await performAction('clickPayNowLink', serviceRequest.payNowLink);
    await performAction('selectPaymentByCard', {
      amountLabel: serviceRequest.amountToPayLabel,
      payByOption: serviceRequest.payByCardRadioOption,
      continueButton: serviceRequest.continueButton
    });
    const browserName = browser.browserType().name();
    if (browserName === 'chromium') {
      await performValidation('mainHeader', enterPaymentDetails.mainHeader);
    } else {
      await performValidation('mainHeader', enterPaymentDetails.cardDetailsMainHeader);
    }
    await performAction('enterPaymentDetails', {
      cardInput: enterPaymentDetails.cardNoInputText,
      monthInput: enterPaymentDetails.monthTextInput,
      yearInput: enterPaymentDetails.yearTextInput,
      nameInput: enterPaymentDetails.nameOnCardTextInput,
      cardSecInput: enterPaymentDetails.cardSecurityCodeTextInput,
      address1Input: enterPaymentDetails.addressLine1TextInput,
      address2Input: enterPaymentDetails.addressLine2TextInput,
      townInput: enterPaymentDetails.TownOrCityTextInput,
      countryInput: enterPaymentDetails.countryTextInput,
      postCodeInput: enterPaymentDetails.postcodeTextInput,
      emailInput: enterPaymentDetails.emailTextInput
    });
    await performValidation('mainHeader', confirmYourPayment.mainHeader);
    await performAction('clickButton', confirmYourPayment.confirmButton);
    await performValidation('mainHeader', serviceRequest.paymentSuccessMainHeader);
    await expect.poll(() => paymentStatus(unpaidReferences[0]), {
      message: 'pcs-api never received the /payment-update callback from ccpay: check the service request callback ' +
        'URL, the ccpay-service-callback-topic subscription and the callback function URL allow-list and S2S',
      timeout: CALLBACK_TIMEOUT,
      intervals: [SHORT_TIMEOUT],
    }).toBe('PAID');
    await performAction('clickButton', serviceRequest.returnToServiceRequestLink);
    await page.waitForLoadState();
    await waitForSpinner(page);
    await clearBrowserSession(page, context);
    await performAction('login', { email: refundAndRemission.requesterEmail, password: process.env.IDAM_PCS_USER_PASSWORD });
    await switchToWelshIfEnabled(page);
    await performAction('verifyStatusInHistoryAndSummaryTab', {
      serviceReqLink: serviceRequest.returnToServiceRequestLink,
      serviceReqTab: caseSummary.serviceRequestTab,
      historyTab: caseSummary.HistoryTab,
      status: serviceRequest.paidStatus,
      endState: history.endStateTableHeader,
      historyStatus: history.caseIssuedTableHeader
    });
  });

  test('Fee And Pay - Cancel Payment from You Card Details Page', async ({ page, context, browser }) => {
    await performAction('clickPayNowLink', serviceRequest.payNowLink);
    await performAction('selectPaymentByCard', {
      amountLabel: serviceRequest.amountToPayLabel,
      payByOption: serviceRequest.payByCardRadioOption,
      continueButton: serviceRequest.continueButton
    });
    const browserName = browser.browserType().name();
    if (browserName === 'chromium') {
      await performValidation('mainHeader', enterPaymentDetails.mainHeader);
    } else {
      await performValidation('mainHeader', enterPaymentDetails.cardDetailsMainHeader);
    }
    await performAction('clickButton', enterPaymentDetails.cancelPaymentButton);
    await performValidation('mainHeader', cancelPayment.mainHeader);
    await performAction('clickButton', cancelPayment.continueButton);
    await performAction('clickButton', serviceRequest.returnToServiceRequestLink);
    await page.waitForLoadState();
    await waitForSpinner(page);
    await clearBrowserSession(page, context);
    await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
    await performAction('login', { email: refundAndRemission.requesterEmail, password: process.env.IDAM_PCS_USER_PASSWORD });
    await switchToWelshIfEnabled(page);
    await performAction('verifyStatusInHistoryAndSummaryTab', {
      serviceReqLink: cancelPayment.returnServiceReqLink,
      serviceReqTab: caseSummary.serviceRequestTab,
      historyTab: caseSummary.HistoryTab,
      status: serviceRequest.notPaidStatus,
      endState: history.endStateTableHeader,
      historyStatus: history.pendingCaseIssuedTableHeader
    });
  });

  test('Fee And Pay - Cancel Payment from Confirm Card Details Page', async ({ page, context, browser }) => {
    await performAction('clickPayNowLink', serviceRequest.payNowLink);
    await performAction('selectPaymentByCard', {
      amountLabel: serviceRequest.amountToPayLabel,
      payByOption: serviceRequest.payByCardRadioOption,
      continueButton: serviceRequest.continueButton
    });
    const browserName = browser.browserType().name();
    if (browserName === 'chromium') {
      await performValidation('mainHeader', enterPaymentDetails.mainHeader);
    } else {
      await performValidation('mainHeader', enterPaymentDetails.cardDetailsMainHeader);
    }
    await performAction('enterPaymentDetails', {
      cardInput: enterPaymentDetails.cardNoInputText,
      monthInput: enterPaymentDetails.monthTextInput,
      yearInput: enterPaymentDetails.yearTextInput,
      nameInput: enterPaymentDetails.nameOnCardTextInput,
      cardSecInput: enterPaymentDetails.cardSecurityCodeTextInput,
      address1Input: enterPaymentDetails.addressLine1TextInput,
      address2Input: enterPaymentDetails.addressLine2TextInput,
      townInput: enterPaymentDetails.TownOrCityTextInput,
      countryInput: enterPaymentDetails.countryTextInput,
      postCodeInput: enterPaymentDetails.postcodeTextInput,
      emailInput: enterPaymentDetails.emailTextInput
    });
    await performValidation('mainHeader', confirmYourPayment.mainHeader);
    await performAction('clickButton', confirmYourPayment.cancelPaymentButton);
    await performValidation('mainHeader', cancelPayment.mainHeader);
    await performAction('clickButton', cancelPayment.continueButton);
    await performAction('clickButton', serviceRequest.returnToServiceRequestLink);
    await page.waitForLoadState();
    await waitForSpinner(page);
    await clearBrowserSession(page, context);
    await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
    await performAction('login', { email: refundAndRemission.requesterEmail, password: process.env.IDAM_PCS_USER_PASSWORD });
    await switchToWelshIfEnabled(page);
    await performAction('verifyStatusInHistoryAndSummaryTab', {
      serviceReqLink: cancelPayment.returnServiceReqLink,
      serviceReqTab: caseSummary.serviceRequestTab,
      historyTab: caseSummary.HistoryTab,
      status: serviceRequest.notPaidStatus,
      endState: history.endStateTableHeader,
      historyStatus: history.pendingCaseIssuedTableHeader
    });
  });
});

test.describe('[Common Component Fee And Pay Refund and Remission] @release @CC @feeAndPay' , async () => {
  test('Fee And Pay - Remission Process', async ({ page, context }) => {
    await performAction('clickPayNowLink', serviceRequest.payNowLink);
    await performAction('selectPaymentTypePBA', {
      amountLabel: serviceRequest.amountToPayLabel,
      expectedAmount: serviceRequest.amount415,
      payByOption: serviceRequest.payByAccountRadioOption,
      pbaLabel: serviceRequest.selectPBALabel,
      pbaValue: serviceRequest.pbaIndex1,
      referenceLabel: serviceRequest.pbaReferenceLable,
      referenceText: serviceRequest.pbaReferenceInputText,
      confirmButton: serviceRequest.confirmPaymentButton,
    });
    await performValidation('mainHeader', serviceRequest.paymentSuccessMainHeader);
    await performAction('signOut');
    await clearCookiesAfterSignOutIfWelsh(page);
    //The Refund button is enabled only when the payment is at least 6 days old.
    //Therefore, the following API is used to backdate a payment made today.
    await performAction('backDateTheCasePaymentAPI');
    await performAction('login', { email: refundAndRemission.requesterEmail, password: process.env.IDAM_PCS_USER_PASSWORD });
    await switchToWelshIfEnabled(page);
    await performAction('clickButton', home.globalSearchTab);
    await performAction('searchByCaseReference', process.env.CASE_NUMBER);
    await performAction('requestRemission');
    await performValidation('mainHeader', serviceRequest.refundSubmittedHeader);
    await performAction('signOut');
    await clearCookiesAfterSignOutIfWelsh(page);
    await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
    await performAction('login', { email: refundAndRemission.approverEmail, password: process.env.IDAM_PCS_USER_PASSWORD });
    await switchToWelshIfEnabled(page);
    await performAction('clickButton', home.globalSearchTab);
    await performAction('searchByCaseReference', process.env.CASE_NUMBER);
    await performAction('approveRefund');
  });

  test('Fee And Pay - Refund Process', async ({ page, context }) => {
    await performAction('clickPayNowLink', serviceRequest.payNowLink);
    await performAction('selectPaymentTypePBA', {
      amountLabel: serviceRequest.amountToPayLabel,
      expectedAmount: serviceRequest.amount415,
      payByOption: serviceRequest.payByAccountRadioOption,
      pbaLabel: serviceRequest.selectPBALabel,
      pbaValue: serviceRequest.pbaIndex1,
      referenceLabel: serviceRequest.pbaReferenceLable,
      referenceText: serviceRequest.pbaReferenceInputText,
      confirmButton: serviceRequest.confirmPaymentButton,
    });
    await performValidation('mainHeader', serviceRequest.paymentSuccessMainHeader);
    await performAction('signOut');
    await clearCookiesAfterSignOutIfWelsh(page);
    //The Refund button is enabled only when the payment is at least 6 days old.
    //Therefore, the following API is used to backdate a payment made today.
    await performAction('backDateTheCasePaymentAPI');
    await performAction('login', { email: refundAndRemission.requesterEmail, password: process.env.IDAM_PCS_USER_PASSWORD });
    await switchToWelshIfEnabled(page);
    await performAction('clickButton', home.globalSearchTab);
    await performAction('searchByCaseReference', process.env.CASE_NUMBER);
    await performAction('requestRefund');
    await performValidation('mainHeader', serviceRequest.refundSubmittedHeader);
    await performAction('signOut');
    await clearCookiesAfterSignOutIfWelsh(page);
    await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
    await performAction('login', { email: refundAndRemission.approverEmail, password: process.env.IDAM_PCS_USER_PASSWORD });
    await switchToWelshIfEnabled(page);
    await performAction('clickButton', home.globalSearchTab);
    await performAction('searchByCaseReference', process.env.CASE_NUMBER);
    await performAction('approveRefund');
  });

  test('Fee And Pay - Refund Reject Process', async ({ page, context }) => {
    await performAction('clickPayNowLink', serviceRequest.payNowLink);
    await performAction('selectPaymentTypePBA', {
      amountLabel: serviceRequest.amountToPayLabel,
      expectedAmount: serviceRequest.amount415,
      payByOption: serviceRequest.payByAccountRadioOption,
      pbaLabel: serviceRequest.selectPBALabel,
      pbaValue: serviceRequest.pbaIndex1,
      referenceLabel: serviceRequest.pbaReferenceLable,
      referenceText: serviceRequest.pbaReferenceInputText,
      confirmButton: serviceRequest.confirmPaymentButton,
    });
    await performValidation('mainHeader', serviceRequest.paymentSuccessMainHeader);
    await performAction('signOut');
    await clearCookiesAfterSignOutIfWelsh(page);
    //The Refund button is enabled only when the payment is at least 6 days old.
    //Therefore, the following API is used to backdate a payment made today.
    await performAction('backDateTheCasePaymentAPI');
    await performAction('login', { email: refundAndRemission.requesterEmail, password: process.env.IDAM_PCS_USER_PASSWORD });
    await switchToWelshIfEnabled(page);
    await performAction('clickButton', home.globalSearchTab);
    await performAction('searchByCaseReference', process.env.CASE_NUMBER);
    await performAction('requestRefund');
    await performValidation('mainHeader', serviceRequest.refundSubmittedHeader);
    await performAction('signOut');
    await clearCookiesAfterSignOutIfWelsh(page);
    await performAction('login', { email: refundAndRemission.approverEmail, password: process.env.IDAM_PCS_USER_PASSWORD });
    await switchToWelshIfEnabled(page);
    await performAction('clickButton', home.globalSearchTab);
    await performAction('searchByCaseReference', process.env.CASE_NUMBER);
    await performAction('rejectRefund');
  });
});
