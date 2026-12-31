import axios from 'axios';
import { expect } from '@playwright/test';
import {initializeExecutor, performAction, performValidation} from '@utils/controller';
import { test } from '@utils/test-fixtures';
import { createCaseApiData, createCaseEventTokenApiData, getCaseApiData, submitCaseApiData } from '@data/api-data';
import { dismissCookieBanner } from '@config/cookie-banner';
import { user } from '@data/user-data';
import { caseSummary, confirmDeleteDraftResponse, contactDetailsLR, deleteDraftResponse, home, isWelsh, startNow } from '@data/index.selector.lr';
import { home as welshHome } from '@data/page-data-cy';
import { waitForWelshSession } from '@utils/common/language.utils';
import { caseInfo, defendantUserDetails } from '@utils/actions/custom-actions';
import { PageContentValidation } from '@utils/validations/element-validations/pageContent.validation';
import { midEventLRRespondPossessionClaimApiData } from '@data/api-data/respondPossessionClaimMidEventLR.api.data';

const respondToClaimEvent = isWelsh ? 'Ymateb i hawliad' : 'Respond to claim';

test.beforeEach(async ({ page, context }, testInfo) => {
  await context.clearCookies();
  initializeExecutor(page);
  const manageCaseBaseUrl = process.env.MANAGE_CASE_BASE_URL;
  if (!manageCaseBaseUrl) {
    throw new Error('MANAGE_CASE_BASE_URL is not set.');
  }

  const isDeleteDraftResponse = testInfo.title.includes('Delete Draft Response');
  const isVerifyLink = testInfo.title.includes('verifyLink');

  await performAction('createCaseAPI', {data: createCaseApiData.createCasePayload});
  await performAction('submitCaseAPI', {
    data: isDeleteDraftResponse
      ? submitCaseApiData.submitCasePayloadDefault()
      : submitCaseApiData.submitCasePayload()
  });
  await performAction('getAddressInfo', { data: createCaseApiData.createCasePayload });

  if (!isDeleteDraftResponse) {
    await performAction('createCaseAPI', {data: createCaseApiData.createCasePayload});
    await performAction('submitCaseAPI', {
      data: isVerifyLink
        ? submitCaseApiData.submitCaseDefendantAddressKnown()
        : submitCaseApiData.submitCasePayload()
    });
  }
  await performAction('updatePaymentAPI');
  const caseApi = axios.create(createCaseEventTokenApiData.createCaseEventTokenApiInstance());
  await expect.poll(async () => {
    const { data } = await caseApi.get(getCaseApiData.getCaseApiEndPoint());
    return data.state;
  }, { message: `Case ${caseInfo.id} should be issued after payment confirmation` }).toBe('CASE_ISSUED');
  await performAction('getCaseAPI', 'Link Solicitor');

  await performAction('navigateToUrl', process.env.MANAGE_CASE_BASE_URL);
  await dismissCookieBanner(page, 'additional');
  await performAction('login', user.defendantSolicitor);
  await dismissCookieBanner(page, 'analytics');
  if (isWelsh) {
    await performAction('clickButton', welshHome.cymraegLink);
    await waitForWelshSession(page);
  }
  await performAction('navigateToSummaryPage');
});

test.afterEach(async () => {
  if (caseInfo.id) {
    await performAction('deleteCaseRole', '[CLAIMANTSOLICITOR]');
  }
  PageContentValidation.finaliseTest();
});

test.describe('XUI - Respond to a claim - e2e Journey @nightly', () => {
  async function openRespondToClaim(): Promise<void> {
    await performAction('selectEventAndGo', {
      eventType: respondToClaimEvent,
      // This event opens pcs-frontend, which has its own language setting and starts in English.
      nextPage: isWelsh ? undefined : startNow.mainHeader
    });
    if (isWelsh) {
      await performAction('clickButton', welshHome.cymraegLink);
    }
    await performValidation('mainHeader', startNow.mainHeader);
  }

  test('Trigger respond event @healthCheck', async () => {
    await performAction('selectEventAndGo', {
      eventType: caseSummary.amendRepresentativeDetails,
      nextPage: contactDetailsLR.mainHeader
    });
    await performAction('selectRespondToClaimContactPreferences', {
      representativeReference: contactDetailsLR.defendantLegalRepresentativeReferenceTextInput,
      notifications: contactDetailsLR.yesRadioOption,
      correspondenceAddress: contactDetailsLR.noRadioOption,
      phoneNumber: contactDetailsLR.noRadioOption
    });
    await performAction('clickButton', confirmDeleteDraftResponse.closeAndReturnToCaseDetailsButton);
    await openRespondToClaim();
  });

  test('Update LR Details @regression', async () => {
    await performAction('selectEventAndGo', {
      eventType: caseSummary.amendRepresentativeDetails,
      nextPage: contactDetailsLR.mainHeader
    });
    await performAction('selectRespondToClaimContactPreferences', {
      representativeReference: contactDetailsLR.defendantLegalRepresentativeReferenceTextInput,
      notifications: contactDetailsLR.yesRadioOption,
      correspondenceAddress: contactDetailsLR.yesRadioOption,
      phoneNumber: contactDetailsLR.yesRadioOption
    });
    await performAction('clickButton', confirmDeleteDraftResponse.closeAndReturnToCaseDetailsButton);
    await performValidation('mainHeader', home.caseParties);
    await performValidation('bannerAlert', `Case #.* has been updated with event: ${caseSummary.amendRepresentativeDetails}`);
  });

  async function deleteDraftResponsePrerequisite(): Promise<void> {
    await performAction('selectEventAndGo', {
      eventType: caseSummary.amendRepresentativeDetails
    });
    await performAction('selectRespondToClaimContactPreferences', {
      representativeReference: contactDetailsLR.defendantLegalRepresentativeReferenceTextInput,
      notifications: contactDetailsLR.yesRadioOption,
      correspondenceAddress: contactDetailsLR.noRadioOption,
      phoneNumber: contactDetailsLR.noRadioOption
    });
    await performAction('clickButton', confirmDeleteDraftResponse.closeAndReturnToCaseDetailsButton);
    await openRespondToClaim();
    await performAction('clickButton', startNow.startNowButton);
    await performAction('clickButton', home.saveForLater);
  }

  test('Trigger Delete Draft Response event - Yes option selected', async () => {
    await deleteDraftResponsePrerequisite();
    await performAction('selectEventAndGo', {
      eventType: caseSummary.deleteDraftResponse
    });
    await performAction('deleteDraftResponseOption', {
      question: deleteDraftResponse.areYouSureToDeleteQuestion,
      option: deleteDraftResponse.yesRadioOption,
    });
    await performAction('confirmDeleteDraftResponse');
    await performValidation('bannerAlert', `Case #.* has been updated with event: ${caseSummary.deleteDraftResponse}`);
    await performValidation('dropdownOption', caseSummary.nextStepEventList, {
      text: caseSummary.deleteDraftResponse,
      shouldBeAvailable: false
    });
  });

  test('Trigger Delete Draft Response event - No option selected', async () => {
    await deleteDraftResponsePrerequisite();
    await performAction('selectEventAndGo', {
      eventType: caseSummary.deleteDraftResponse
    });
    await performAction('deleteDraftResponseOption', {
      question: deleteDraftResponse.areYouSureToDeleteQuestion,
      option: deleteDraftResponse.noRadioOption,
    });
    await performValidation('bannerAlert', `Case #.* has been updated with event: ${caseSummary.deleteDraftResponse}`);
    await performValidation('dropdownOption', caseSummary.nextStepEventList, {
      text: caseSummary.deleteDraftResponse,
      shouldBeAvailable: true
    });
  });

  test('As a Defendant Solicitor I should not see the Respond to a claim event from event drop down after successful response submission @verifyLink @regression', async () => {
    await performAction('selectEventAndGo', {
      eventType: caseSummary.amendRepresentativeDetails
    });
    await performAction('selectRespondToClaimContactPreferences', {
      representativeReference: contactDetailsLR.defendantLegalRepresentativeReferenceTextInput,
      notifications: contactDetailsLR.yesRadioOption,
      correspondenceAddress: contactDetailsLR.noRadioOption,
      phoneNumber: contactDetailsLR.noRadioOption
    });
    await performAction('clickButton', confirmDeleteDraftResponse.closeAndReturnToCaseDetailsButton);
    await performAction('select', caseSummary.nextStepEventList, respondToClaimEvent);
    await performAction('midEventRespondPossessionClaimLRAPI', { data: midEventLRRespondPossessionClaimApiData.midEventLRCounterClaimClaimPaymentPayload(), defendantID: defendantUserDetails[0].id })
    await performAction('submitPossessionClaimResponseLRAPI', { defendantID: defendantUserDetails[0].id })

    await performAction('clickTab', caseSummary.summaryTab);
    await performValidation('elementNotToBeVisible', {
          elementType: 'text',
          text: 'Respond to the claim.',
        });
    await performAction('validateTabAccess', { user: user, tabs: ['Case Parties', 'Case Details', 'Case File View', 'Summary', 'Service Request', 'Support'] });
    await performAction('validateDropDownValues', [isWelsh ? 'Dewis cam gweithredu' : 'Select action', caseSummary.amendRepresentativeDetails, caseSummary.makeAnApplication, caseSummary.manageSupport, caseSummary.requestSupport, 'Submit draft order', caseSummary.uploadAdditionalDocuments]);
  });
});
