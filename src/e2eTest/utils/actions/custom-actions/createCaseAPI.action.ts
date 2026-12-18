import Axios from 'axios';
import { actionData, actionRecord, IAction } from '@utils/interfaces';
import { Page } from '@playwright/test';
import {
  createCaseApiData,
  createCaseEventTokenApiData,
  submitCaseApiData,
  submitCaseEventTokenApiData,
  caseUserRoleDeletionApiData,
  enforceOrderEventTokenApiData,
  enforceWarrantApiData,
  getCaseApiData,
  submitCaseEventTokenDynamicApiData,
  createCaseEventTokenDynamicApiData,
  makeAnApplicationEventTokenApiData,
  makeAnApplicationApiData,
  paymentApiData,
  manageHearingEventTokenApiData, manageHearingApiData,
  respondPossessionClaimSolicitorEventTokenApiData,
  submitPossessionClaimResponseApiDataForLR,
  respondPossessionClaimCitizenApiData,
  updateCaseStateApiData,
  updateCaseStateEventTokenApiData
} from '@data/api-data';
import { user } from '@data/user-data';
import { caseNumber } from './createCase.action';
import { performAction } from '@utils/controller';
import { fetchCurrentUserTokenApiData } from '@data/api-data/fetchCurrentUser.api.data';
import { enterBreathingSpaceApiData } from '@data/api-data/enterBreathingSpace.api.data';
import { formatDateTimeBST } from '@utils/common/string.utils';
import { resolveLdFlagged } from './launchDarkly.action';
import { IdamUtils } from '@hmcts/playwright-common';
import { actionRetries, LONG_TIMEOUT, SHORT_TIMEOUT, VERY_LONG_TIMEOUT, VERY_SHORT_TIMEOUT } from 'playwright.config';
import { midEventLRRespondPossessionClaimApiData } from '@data/api-data/respondPossessionClaimMidEventLR.api.data';
import { FeePaymentInfo } from '@utils/common/feePayment.utils';
import { withUploadedTestDocuments } from '@utils/common/uploadDocument.utils';

// Submit runs slow callbacks; with a 60s timeout, 5 attempts would block for ~6 minutes before failing.
const SUBMIT_RETRIES = 2;

export let caseInfo: { id: string; fid: string; state: string } = { id: '', fid: '', state: '' };

export let defendantUserDetails: { id: string; name: string }[] = [];

export class CreateCaseAPIAction implements IAction {
  private feePaymentReferencesByCase = new Map<string, Set<string>>();
  async execute(page: Page, action: string, fieldName: actionData | actionRecord, data?: actionData): Promise<void> {
    const actionsMap = new Map<string, () => Promise<void>>([
      ['createCaseAPI', () => this.createCaseAPI(fieldName)],
      ['submitCaseAPI', () => this.submitCaseAPI(fieldName)],
      ['deleteCaseRole', () => this.deleteCaseRole(fieldName)],
      ['enforceCaseAPI', () => this.enforceCaseAPI(fieldName)],
      ['fetchCurrentUserAPI', () => this.fetchCurrentUserAPI(fieldName as any)],
      ['getCaseAPI', () => this.getCaseAPI(fieldName)],
      ['getCaseAPIForLR', () => this.getCaseAPIForLR(fieldName)],
      ['getCaseAPIDynamic', () => this.getCaseAPIDynamic(fieldName as actionRecord)],
      ['createCaseAPIDynamicUsers', () => this.createCaseAPIDynamicUsers(fieldName as actionRecord)],
      ['submitCaseAPIDynamicUsers', () => this.submitCaseAPIDynamicUsers(fieldName as actionRecord)],
      ['makeAnApplicationAPI', () => this.makeAnApplicationAPI(fieldName)],
      ['makeAnApplicationAPIForLR', () => this.makeAnApplicationAPIForLR(fieldName)],
      ['updatePaymentAPI', () => this.updatePaymentAPI()],
      ['manageHearingAPI', () => this.manageHearingAPI(fieldName as actionRecord)],
      ['submitPossessionClaimResponseLRAPI', () => this.submitPossessionClaimResponseLRAPI(fieldName as actionRecord)],
      ['midEventRespondPossessionClaimLRAPI', () => this.midEventRespondPossessionClaimLRAPI(fieldName as actionRecord)],
      ['updatePaymentAPILRCC', () => this.updatePaymentAPILRCC(fieldName as actionRecord)],
      ['midEventRespondPossessionClaimCitizenAPI', () => this.midEventRespondPossessionClaimCitizenAPI(fieldName as actionRecord)],
      ['submitPossessionClaimResponseCitizenAPI', () => this.submitPossessionClaimResponseCitizenAPI()],
      ['updateCaseStateAPI', () => this.updateCaseStateAPI(fieldName as actionRecord)],
      ['enterBreathingSpaceAPI', () => this.enterBreathingSpaceAPI()],
    ]);
    const actionToPerform = actionsMap.get(action);
    if (!actionToPerform) throw new Error(`No action found for '${action}'`);
    await actionToPerform();
  }

  private async createCaseAPI(caseData: actionData): Promise<void> {
    const createCaseApi = Axios.create(createCaseEventTokenApiData.createCaseEventTokenApiInstance());
    try {
      const tokenResponse = await this.apiRetry(() => createCaseApi.get(createCaseEventTokenApiData.createCaseEventTokenApiEndPoint));
      process.env.CREATE_EVENT_TOKEN = tokenResponse.data.token;
      const createCasePayloadData = typeof caseData === "object" && "data" in caseData ? caseData.data : caseData;

      const createResponse = await this.apiRetry(() => createCaseApi.post(createCaseApiData.createCaseApiEndPoint, {
          data: createCasePayloadData,
          event: { id: createCaseApiData.createCaseEventName },
          event_token: process.env.CREATE_EVENT_TOKEN,
        })
      );
      process.env.CASE_NUMBER = createResponse.data.id;
      caseInfo.id = createResponse.data.id;
      caseInfo.fid = createResponse.data.id.replace(/(.{4})(?=.)/g, "$1-");
      caseInfo.state = createResponse.data.state;
      console.log(`\n✅ CASE CREATION SUCCESSFUL:Case #${caseInfo.fid}`);
    } catch (error: any) {
      const status = error?.response?.status;
      const responseBody = error?.response?.data;

      console.error("=== ERROR RESPONSE ===");
      console.error("HTTP Status:", status);
      console.error("Exception:", responseBody?.exception);
      console.error("Error:", responseBody?.error);
      console.error("Message:", responseBody?.message);
      console.error("Path:", responseBody?.path);
      console.error("Timestamp:", responseBody?.timestamp);
      console.error("Full response body:", JSON.stringify(responseBody, null, 2));

      if (!status) {
        throw new Error(`Case creation failed: no response from server`);
      }
      throw new Error(`Case creation failed with status ${status}.Response received is ${responseBody?.message}}`);
    }
  }

  private async submitCaseAPI(caseData: actionData): Promise<void> {
    // Axios defaults to no timeout, so a hung request would otherwise wait for the gateway to give up.
    const submitCaseApi = Axios.create({
      ...submitCaseEventTokenApiData.submitCaseEventTokenApiInstance(),
      timeout: LONG_TIMEOUT,
    });
    let submitCasePayloadData: any;
    try {
      submitCasePayloadData = await withUploadedTestDocuments(
        await resolveLdFlagged(typeof caseData === "object" && "data" in caseData ? caseData.data : caseData));
      // Fetch a fresh event token on every attempt: a token used by a timed-out submit cannot be reused.
      const submitResponse = await this.apiRetry(async () => {
        const tokenSubmitResponse = await submitCaseApi.get(submitCaseEventTokenApiData.submitCaseEventTokenApiEndPoint());
        process.env.SUBMIT_EVENT_TOKEN = tokenSubmitResponse.data.token;
        return submitCaseApi.post(submitCaseApiData.submitCaseApiEndPoint(), {
          data: submitCasePayloadData,
          event: { id: submitCaseApiData.submitCaseEventName },
          event_token: process.env.SUBMIT_EVENT_TOKEN,
        }, { timeout: LONG_TIMEOUT });
      }, SUBMIT_RETRIES);
      caseInfo.id = submitResponse.data.id;
      caseInfo.fid = submitResponse.data.id.replace(/(.{4})(?=.)/g, "$1-");
      caseInfo.state = submitResponse.data.state;
      console.log(`\n✅ CASE SUBMISSION SUCCESSFUL WITH STATUS: ${submitResponse.status}`);
    } catch (error: any) {
      const status = error?.response?.status;
      const responseBody = error?.response?.data;
      if (status === 404) {
        console.error(submitCasePayloadData);
        throw new Error(`Submission failed: endpoint not found (404).please check the payload below \n ${error}`);
      }
      console.error("=== ERROR RESPONSE ===");
      console.error("HTTP Status:", status);
      console.error("Exception:", responseBody?.exception);
      console.error("Error:", responseBody?.error);
      console.error("Message:", responseBody?.message);
      console.error("Path:", responseBody?.path);
      console.error("Timestamp:", responseBody?.timestamp);
      console.error("Full response body:", JSON.stringify(responseBody, null, 2));

      if (!status) {
        throw new Error('Submission failed: no response from server.');
      }
      throw new Error(`Submission failed with status ${status}.Response received is ${responseBody?.message}}`);
    }
  }

  private async enforceCaseAPI(caseData: actionData): Promise<void> {
    const enforceCaseApi = Axios.create(enforceOrderEventTokenApiData.submitCaseEventTokenApiInstance());
    try {
      process.env.ENFORCE_EVENT_TOKEN = (await this.apiRetry(() => enforceCaseApi.get(enforceOrderEventTokenApiData.enforceEventTokenApiEndPoint()))).data.token;
      const enforceCasePayloadData = typeof caseData === "object" && "data" in caseData ? caseData.data : caseData;
      const requestBody = {
        event: { id: enforceWarrantApiData.enforceCaseEventName },
        event_token: process.env.ENFORCE_EVENT_TOKEN,
        case_reference: process.env.CASE_NUMBER,
      };
      
      const draftResponse = await this.apiRetry(() => enforceCaseApi.post(enforceWarrantApiData.enforceCaseDraftApiEndPoint(), {
        event_data: enforceCasePayloadData,
        ...requestBody
      }));
      console.log(`\n✅ ENFORCEMENT DRAFT APPLICATION SUCCESSFUL WITH STATUS: ${draftResponse.status}`);

      const submitResponse = await this.apiRetry(() => enforceCaseApi.post(enforceWarrantApiData.enforceCaseSubmissionApiEndPoint(), {
        data: enforceCasePayloadData,
        ...requestBody
      }));
      console.log(`\n✅ ENFORCEMENT APPLICATION SUBMISSION SUCCESSFUL WITH STATUS: ${submitResponse.status}`);
    } catch (error: any) {
      const status = error?.response?.status;
      const responseBody = error?.response?.data;
      if (status === 404) {
        console.error(enforceWarrantApiData.enforceCasePayloadYesJourney);
        throw new Error(`Enforce the order failed: endpoint not found (404).please check the payload above \n ${error}`);
      }
      console.error("=== ERROR RESPONSE ===");
      console.error("HTTP Status:", status);
      console.error("Exception:", responseBody?.exception);
      console.error("Error:", responseBody?.error);
      console.error("Message:", responseBody?.message);
      console.error("Path:", responseBody?.path);
      console.error("Timestamp:", responseBody?.timestamp);
      console.error("Full response body:", JSON.stringify(responseBody, null, 2));

      if (!status) {
        throw new Error('Enforce the order failed: no response from server.');
      }
      console.error(enforceWarrantApiData.enforceCasePayloadYesJourney);
      throw new Error(`Enforce the order failed with status ${status}.Response received is ${responseBody?.message}}`);
    }
  }
  
  private async deleteCaseRole(roleData: actionData): Promise<void> {
    const userId = user.claimantSolicitor.uid;
    let caseId = (caseInfo.id || process.env.CASE_NUMBER || caseNumber || '').replace(/-/g, '');
    const caseRole = typeof roleData === 'string' ? roleData : String(roleData);

    if (!caseId) {
      console.warn('No case ID available for case user removal.');
      return;
    }

    if (!userId) {
      console.warn('No user ID available for case user removal.');
      return;
    }

    const deleteCaseUsersApi = Axios.create(caseUserRoleDeletionApiData.deleteCaseUsersApiInstance());

    try {
      const payload = caseUserRoleDeletionApiData.deleteCaseUsersPayload(caseId, userId, caseRole);
      await deleteCaseUsersApi.delete(caseUserRoleDeletionApiData.deleteCaseUsersApiEndPoint, { data: payload });
      console.log(`\n✅ CASE USER CLEANUP:`);
      console.log(`   Successfully removed case user: ${userId} with role ${caseRole} from case ${caseId}`);
    } catch (error: any) {
      const status = error?.response?.status;
      const errorMessage = `Case ID: ${caseId}, User ID: ${userId}`;

      if (status === 404) {
        console.warn(`Case user removal failed: case or user not found (404). ${errorMessage}`);
      } else if (status === 403) {
        console.warn(`Case user removal failed: insufficient permissions (403). ${errorMessage}`);
      } else if (!status) {
        console.warn('Case user removal failed: no response from server.');
      } else {
        console.warn(`Case user removal failed with status ${status}. ${errorMessage}`);
      }
    }
  }

  private async getCaseAPI(getDetails: actionData): Promise<void> {
    const getCaseApi = Axios.create(createCaseEventTokenApiData.createCaseEventTokenApiInstance());
    try {
      const createResponse = await this.apiRetry(() => getCaseApi.get(getCaseApiData.getCaseApiEndPoint()));
      if (typeof getDetails === 'string' && getDetails === 'Claim Submission Time') {
        process.env.Submission_TIME = formatDateTimeBST(createResponse.data.last_state_modified_on);
        console.log(`\n✅ The claim was submitted on "${process.env.Submission_TIME}"`)
        console.log(`ℹ️ getCaseAPI: 'Claim Submission Time' requested, linkSolicitorAPI not called for case ${process.env.CASE_NUMBER}`);
      } else {
        await this.generateSolicitorAccessToken(user.defendantSolicitor.email as string, user.defendantSolicitor.password as string);
        const allDefendants = createResponse.data.data.allDefendants;
        const defendantIds = allDefendants.map((d: any) => d.id);
        if (defendantIds.length === 0) throw new Error(`No Defendants ID retrieved and the status is ${createResponse.status}`);
        // Shared across every spec in this worker, so clear it or earlier cases' defendants
        // get submitted against this one.
        defendantUserDetails.length = 0;
        for (const defendant of allDefendants) {
          process.env.Defendant_ID = defendant.id;
          const defendantName =
            defendant.value?.nameKnown === 'YES'
              ? `${defendant.value.firstName} ${defendant.value.lastName}`
              : '';

          defendantUserDetails.push({
            id: defendant.id,
            name: defendantName,
          });
          await performAction('linkSolicitorAPI', user.defendantSolicitor.email as string);
        }
        console.log(`\n✅ GET DEFENDANT ID SUCCESSFUL : STATUS ${createResponse.status}`);
      }

    } catch (error: any) {
      const status = error?.response?.status;
      const responseBody = error?.response?.data;

      console.error("=== ERROR RESPONSE ===");
      console.error("HTTP Status:", status);
      console.error("Exception:", responseBody?.exception);
      console.error("Error:", responseBody?.error);
      console.error("Message:", responseBody?.message);
      console.error("Path:", responseBody?.path);
      console.error("Timestamp:", responseBody?.timestamp);
      console.error("Full response body:", JSON.stringify(responseBody, null, 2));

      if (!status) {
        // Not an HTTP error response: a network failure, or an error thrown after the GET
        // (IDAM token, linkSolicitorAPI, missing allDefendants). Keep the original message.
        throw new Error(`Defendant id not retrieved: ${error?.code ? `${error.code} ` : ''}${error?.message ?? error}`, { cause: error });
      }
      throw new Error(`Retrieving defendant id  failed with status ${status}.Response received is ${responseBody?.message}}`);
    }

  }

  private async getCaseAPIDynamic(getDetails: actionRecord): Promise<void> {
    const getCaseApi = Axios.create(createCaseEventTokenDynamicApiData.createCaseEventTokenApiInstance());
    try {
      const createResponse = await this.apiRetry(() => getCaseApi.get(getCaseApiData.getCaseApiEndPoint()));
      if (typeof getDetails.req === 'string' && getDetails.req === 'Claim Submission Time') {
        process.env.Submission_TIME = formatDateTimeBST(createResponse.data.last_state_modified_on);
        console.log(`\n✅ The claim was submitted on "${process.env.Submission_TIME}"`)
      } else {
        await this.generateSolicitorAccessToken(getDetails.email as string, getDetails.password as string);
        const allDefendants = createResponse.data.data.allDefendants;
        const defendantIds = allDefendants.map((d: any) => d.id);
        if (defendantIds.length === 0) throw new Error(`No Defendants ID retrieved and the status is ${createResponse.status}`);

        defendantUserDetails.length = 0;
        for (const defendant of allDefendants) {
          process.env.Defendant_ID = defendant.id;
          const defendantName =
            defendant.value?.nameKnown === 'YES'
              ? `${defendant.value.firstName} ${defendant.value.lastName}`
              : '';
          defendantUserDetails.push({
            id: defendant.id,
            name: defendantName,
          });
          await performAction('linkSolicitorAPI', user.defendantSolicitor.email as string);
        }
        console.log(`\n✅ GET DEFENDANT ID SUCCESSFUL : STATUS ${createResponse.status}`);
      }

    } catch (error: any) {
      const status = error?.response?.status;
      const responseBody = error?.response?.data;

      console.error("=== ERROR RESPONSE ===");
      console.error("HTTP Status:", status);
      console.error("Exception:", responseBody?.exception);
      console.error("Error:", responseBody?.error);
      console.error("Message:", responseBody?.message);
      console.error("Path:", responseBody?.path);
      console.error("Timestamp:", responseBody?.timestamp);
      console.error("Full response body:", JSON.stringify(responseBody, null, 2));

      if (!status) {
        // Not an HTTP error response: a network failure, or an error thrown after the GET
        // (IDAM token, linkSolicitorAPI, missing allDefendants). Keep the original message.
        throw new Error(`Defendant id not retrieved: ${error?.code ? `${error.code} ` : ''}${error?.message ?? error}`, { cause: error });
      }
      throw new Error(`Retrieving defendant id  failed with status ${status}.Response received is ${responseBody?.message}}`);
    }

  }

  private async generateSolicitorAccessToken(email: string, password: string): Promise<void> {
    const { IdamUtils } = await import('@hmcts/playwright-common');
    process.env.SOLICITOR_ACCESS_TOKEN = await new IdamUtils().generateIdamToken({
      username: email,
      password: password,
      grantType: 'password',
      clientId: 'pcs-api',
      clientSecret: process.env.PCS_API_IDAM_SECRET as string,
      scope: 'profile openid roles',
    });
  }

  private async fetchCurrentUserAPI(getUser: actionRecord): Promise<void> {
    const fetchUserCaseApi = Axios.create(fetchCurrentUserTokenApiData.fetchCurrentUserTokenApiInstance());
    
    try {

      if(typeof getUser === 'object' && getUser.email){
        const userResponse = await fetchUserCaseApi.get(fetchCurrentUserTokenApiData.fetchCurrentDynamicUserApiEndPoint(getUser.email as string));
        process.env.Display_NAME = await userResponse.data.displayName;
        console.log(`\n✅ FETCH CURRENT USER:`);
        console.log(`\n SUCCESSFULLY FETCHED THE CURRENT USER: "${process.env.Display_NAME}"`);
      }else{
      if (typeof getUser === 'string' && getUser === 'Claimant') {
        const userResponse = await this.apiRetry(() => fetchUserCaseApi.get(fetchCurrentUserTokenApiData.fetchCurrentUserApiEndPoint()));
        process.env.Display_NAME = await userResponse.data.displayName;
        console.log(`\n✅ FETCH CURRENT USER:`);
        console.log(`\n SUCCESSFULLY FETCHED THE CURRENT USER: "${process.env.Display_NAME}"`);
      } else if (typeof getUser === 'string' && getUser === 'CaseWorker') {
        const userResponse = await this.apiRetry(() => fetchUserCaseApi.get(fetchCurrentUserTokenApiData.fetchDefendantCaseWorkerUserApiEndPoint()));
        process.env.Display_NAME = await userResponse.data.displayName;
        console.log(`\n✅ FETCH CURRENT USER:`);
        console.log(`\n SUCCESSFULLY FETCHED THE CURRENT USER: "${process.env.Display_NAME}"`);
      } else {
        const userResponse = await this.apiRetry(() => fetchUserCaseApi.get(fetchCurrentUserTokenApiData.fetchDefendantSolicitorUserApiEndPoint()));
        process.env.Defendant_SOLICITOR = JSON.stringify(await userResponse.data);
        process.env.Display_NAME = await userResponse.data.displayName;
        console.log(`\n✅ FETCH CURRENT USER:`);
        console.log(`\n SUCCESSFULLY FETCHED THE CURRENT USER: "${process.env.Display_NAME}"`);
      }
    }
    } catch (error: any) {
      const status = error?.response?.status;
      const responseBody = error?.response?.data;

      console.error("=== ERROR RESPONSE ===");
      console.error("HTTP Status:", status);
      console.error("Exception:", responseBody?.exception);
      console.error("Error:", responseBody?.error);
      console.error("Message:", responseBody?.message);
      console.error("Path:", responseBody?.path);
      console.error("Timestamp:", responseBody?.timestamp);
      console.error("Full response body:", JSON.stringify(responseBody, null, 2));

      if (!status) {
        throw new Error('Current user not fetched: no response from server.');
      }
      throw new Error(`Fetching current user failed with status ${status}.Response received is ${responseBody?.message}}`);
    }

  }

  private async createCaseAPIDynamicUsers(caseData: actionRecord): Promise<void> {
    await this.getAccessToken(caseData.email as string, caseData.password as string);
    const createCaseApi = Axios.create(createCaseEventTokenDynamicApiData.createCaseEventTokenApiInstance());
    try {
      process.env.CREATE_EVENT_TOKEN = (await this.apiRetry(() => createCaseApi.get(createCaseEventTokenDynamicApiData.createCaseEventTokenApiEndPoint))).data.token;
      const createCasePayloadData = typeof caseData === "object" && "data" in caseData ? caseData.data : caseData;

      const createResponse = await this.apiRetry(() => createCaseApi.post(createCaseApiData.createCaseApiEndPoint, {
        data: createCasePayloadData,
        event: { id: createCaseApiData.createCaseEventName },
        event_token: process.env.CREATE_EVENT_TOKEN,
      }));
      process.env.CASE_NUMBER = createResponse.data.id;
      caseInfo.id = createResponse.data.id;
      caseInfo.fid = createResponse.data.id.replace(/(.{4})(?=.)/g, "$1-");
      caseInfo.state = createResponse.data.state;
    } catch (error: any) {
      const status = error?.response?.status;
      const responseBody = error?.response?.data;

      console.error("=== ERROR RESPONSE ===");
      console.error("HTTP Status:", status);
      console.error("Exception:", responseBody?.exception);
      console.error("Error:", responseBody?.error);
      console.error("Message:", responseBody?.message);
      console.error("Path:", responseBody?.path);
      console.error("Timestamp:", responseBody?.timestamp);
      console.error("Full response body:", JSON.stringify(responseBody, null, 2));

      if (!status) {
        throw new Error(`Case creation failed: no response from server`);
      }
      throw new Error(`Case creation failed with status ${status}.Response received is ${responseBody?.message}}`);
    }
  }

  private async submitCaseAPIDynamicUsers(caseData: actionRecord): Promise<void> {
    await this.getAccessToken(caseData.email as string, caseData.password as string);
    const submitCaseApi = Axios.create(submitCaseEventTokenDynamicApiData.submitCaseEventTokenApiInstance());
    let submitCasePayloadData: unknown;
    try {
      process.env.SUBMIT_EVENT_TOKEN = (await this.apiRetry(() => submitCaseApi.get(submitCaseEventTokenDynamicApiData.submitCaseEventTokenApiEndPoint()))).data.token;
      submitCasePayloadData = await withUploadedTestDocuments(
        await resolveLdFlagged(typeof caseData === "object" && "data" in caseData ? caseData.data : caseData));
      const submitResponse = await this.apiRetry(() => submitCaseApi.post(submitCaseApiData.submitCaseApiEndPoint(), {
        data: submitCasePayloadData,
        event: { id: submitCaseApiData.submitCaseEventName },
        event_token: process.env.SUBMIT_EVENT_TOKEN,
      }));
      caseInfo.id = submitResponse.data.id;
      caseInfo.fid = submitResponse.data.id.replace(/(.{4})(?=.)/g, "$1-");
      caseInfo.state = submitResponse.data.state;
    } catch (error: any) {
      const status = error?.response?.status;
      const responseBody = error?.response?.data;
      if (status === 404) {
        console.error(submitCasePayloadData);
        throw new Error(`Submission failed: endpoint not found (404).please check the payload below \n ${error}`);
      }
      console.error("=== ERROR RESPONSE ===");
      console.error("HTTP Status:", status);
      console.error("Exception:", responseBody?.exception);
      console.error("Error:", responseBody?.error);
      console.error("Message:", responseBody?.message);
      console.error("Path:", responseBody?.path);
      console.error("Timestamp:", responseBody?.timestamp);
      console.error("Full response body:", JSON.stringify(responseBody, null, 2));

      if (!status) {
        throw new Error('Submission failed: no response from server.');
      }
      throw new Error(`Submission failed with status ${status}.Response received is ${responseBody?.message}}`);
    }
  }

  private async getAccessToken(userName: string, password: string): Promise<void> {
    if (!process.env.IDAM_WEB_URL || !process.env.IDAM_TESTING_SUPPORT_URL) {
      throw new Error(
        'IDAM_WEB_URL and IDAM_TESTING_SUPPORT_URL are not set (set ENVIRONMENT to aat|demo|perftest|ithc, preview defaults AAT, or export both URLs)'
      );
    }
    process.env.BEARER_TOKEN_USER = await new IdamUtils().generateIdamToken({
      username: userName,
      password: password,
      grantType: 'password',
      clientId: 'pcs-api',
      clientSecret: process.env.PCS_API_IDAM_SECRET as string,
      scope: 'profile openid roles'
    });
  };

  private async makeAnApplicationAPI(caseData: actionData): Promise<void> {
    const makeAnApplicationApi = Axios.create(makeAnApplicationEventTokenApiData.makeAnApplicationEventTokenApiInstance());
    let makeAnApplicationPayloadData = typeof caseData === "object" && "data" in caseData ? caseData.data : caseData;
    try {
      const tokenGenAppResponse = await this.apiRetry(() => makeAnApplicationApi.get(makeAnApplicationEventTokenApiData.makeAnApplicationEventTokenApiEndPoint()));
      process.env.MAA_EVENT_TOKEN = tokenGenAppResponse.data.token;
      makeAnApplicationPayloadData = await withUploadedTestDocuments(
        typeof caseData === "object" && "data" in caseData ? caseData.data : caseData);
      const genAppResponse = await this.apiRetry(() => makeAnApplicationApi.post(makeAnApplicationApiData.makeAnApplicationApiEndPoint(), {
          data: makeAnApplicationPayloadData,
          event: { id: makeAnApplicationApiData.makeAnApplicationEventName },
          event_token: process.env.MAA_EVENT_TOKEN,
        })
      );
      caseInfo.id = genAppResponse.data.id;
      caseInfo.fid = genAppResponse.data.id.replace(/(.{4})(?=.)/g, "$1-");
      caseInfo.state = genAppResponse.data.state;
      console.log(`\n✅ MAKE AN APPLICATION API CALL SUCCESSFUL WITH STATUS :` + genAppResponse.status)
    } catch (error: any) {
      const status = error?.response?.status;
      const responseBody = error?.response?.data;
      if (status === 404) {
        console.error(makeAnApplicationPayloadData);
        throw new Error(`Make an application failed: endpoint not found (404).please check the payload above \n ${error}`);
      }
      console.error("=== ERROR RESPONSE ===");
      console.error("HTTP Status:", status);
      console.error("Exception:", responseBody?.exception);
      console.error("Error:", responseBody?.error);
      console.error("Message:", responseBody?.message);
      console.error("Path:", responseBody?.path);
      console.error("Timestamp:", responseBody?.timestamp);
      console.error("Full response body:", JSON.stringify(responseBody, null, 2));

      if (!status) {
        throw new Error('Make an application: no response from server.');
      }
      throw new Error(`Make an application failed with status ${status}.Response received is ${responseBody?.message}}`);
    }
  }

  private async manageHearingAPI(caseData: actionRecord): Promise<void> {
    await this.getAccessToken(caseData.email as string, caseData.password as string);
    const manageHearingApi = Axios.create(manageHearingEventTokenApiData.manageHearingEventTokenApiInstance());
    let manageHearingPayloadData = typeof caseData === "object" && "data" in caseData ? caseData.data : caseData;
    try {
      process.env.Hearing_EVENT_TOKEN = (await this.apiRetry(() => manageHearingApi.get(manageHearingEventTokenApiData.manageHearingEventTokenApiEndPoint()))).data.token;
      manageHearingPayloadData = typeof caseData === "object" && "data" in caseData ? caseData.data : caseData;
      const hearingResponse = await this.apiRetry(() => manageHearingApi.post(manageHearingApiData.manageHearingApiEndPoint(), {
        data: manageHearingPayloadData,
        event: { id: manageHearingApiData.manageHearingEventName },
        event_token: process.env.Hearing_EVENT_TOKEN,
      }));
      caseInfo.id = hearingResponse.data.id;
      caseInfo.fid = hearingResponse.data.id.replace(/(.{4})(?=.)/g, "$1-");
      caseInfo.state = hearingResponse.data.state;
      console.log(`\n✅ NEW HEARING DATE ADDED SUCCESSFUL : STATUS ${hearingResponse.status}`);
    }
    catch (error: any) {
      const status = error?.response?.status;
      const responseBody = error?.response?.data;
      if (status === 404) {
        console.error(manageHearingPayloadData);
        throw new Error(`Add a hearing: endpoint not found (404).please check the payload above \n ${error}`);
      }
      console.error("=== ERROR RESPONSE ===");
      console.error("HTTP Status:", status);
      console.error("Exception:", responseBody?.exception);
      console.error("Error:", responseBody?.error);
      console.error("Message:", responseBody?.message);
      console.error("Path:", responseBody?.path);
      console.error("Timestamp:", responseBody?.timestamp);
      console.error("Full response body:", JSON.stringify(responseBody, null, 2));

      if (!status) {
        throw new Error('Add a hearing: no response from server.');
      }
      throw new Error(`Add a hearing failed with status ${status}.Response received is ${responseBody?.message}}`);
    }
  }

  private async updatePaymentAPI(): Promise<void> {
    const paymentApi = Axios.create(paymentApiData.paymentApiInstance());
    const caseNumber = process.env.CASE_NUMBER;
    if (!caseNumber) {
      throw new Error('Cannot update payment because CASE_NUMBER is not set.');
    }
    // The scheduled fee task can take a full scheduler poll before creating the record.
    const feePaymentDeadline = Date.now() + LONG_TIMEOUT;
    const feePaymentEndpoint = paymentApiData.getFeePaymentInfoApiEndPoint();
    const maxRetries = actionRetries + actionRetries;
    const delayMs = SHORT_TIMEOUT;
    for (let attempt = 1; attempt <= maxRetries; attempt++) {
      try {
        let { data: paymentInfo } = await paymentApi.get<FeePaymentInfo[]>(feePaymentEndpoint);
        while (Array.isArray(paymentInfo) && paymentInfo.length === 0 && Date.now() < feePaymentDeadline) {
          await new Promise(resolve => setTimeout(resolve, delayMs));
          ({ data: paymentInfo } = await paymentApi.get<FeePaymentInfo[]>(feePaymentEndpoint));
        }
        if (!Array.isArray(paymentInfo)) {
          throw new Error('Fee payment information was not an array.');
        }
        if (paymentInfo.length === 0) break;
        const uniqueFeeRequests = [...new Map(paymentInfo
          .filter((fee): fee is FeePaymentInfo & { serviceRequestReference: string; amount: number } =>
            Boolean(fee.serviceRequestReference) && Number.isFinite(Number(fee.amount)) && Number(fee.amount) > 0)
          .map(fee => [fee.serviceRequestReference, fee] as const)).values()];
        const previousReferences = this.feePaymentReferencesByCase.get(caseNumber);
        const unpaidFeeRequests = uniqueFeeRequests.filter(fee => fee.paymentStatus !== 'PAID');
        const payableFeeRequests = previousReferences
          ? unpaidFeeRequests.filter(fee => !previousReferences.has(fee.serviceRequestReference))
          : unpaidFeeRequests;
        if (payableFeeRequests.length === 0) throw new Error('No unpaid fee service request found.');
        if (payableFeeRequests.length > 1) {
          throw new Error(`Expected one unpaid fee service request but found ${payableFeeRequests.length}.`);
        }
        const selectedPayment = payableFeeRequests[0];
        const requestReference = selectedPayment.serviceRequestReference;
        const updateResponse = await paymentApi.put(
          paymentApiData.updatePaymentApiEndPoint,
          paymentApiData.paymentUpdatePayload(requestReference, Number(selectedPayment.amount))
        );
        if (updateResponse.status !== 200 && updateResponse.status !== 204) throw new Error(`Payment update failed with status ${updateResponse.status}`);
        let paymentConfirmed = false;
        for (let statusAttempt = 1; statusAttempt <= maxRetries; statusAttempt++) {
          const statusResponse = await paymentApi.get(feePaymentEndpoint);
          const updatedFee = (statusResponse.data as FeePaymentInfo[]).find(fee =>
            fee.serviceRequestReference === requestReference && fee.paymentStatus === 'PAID');
          if (updatedFee) { paymentConfirmed = true; break; }
          await new Promise(res => setTimeout(res, delayMs));
        }
        if (!paymentConfirmed) throw new Error(`Payment status was not updated to PAID for ${requestReference}.`);
        this.feePaymentReferencesByCase.set(caseNumber, new Set(uniqueFeeRequests.map(fee => fee.serviceRequestReference)));
        console.log(`\n✅ PAYMENT SUCCESSFUL AND THE RESPONSE IS : ${updateResponse.status}\n`);
        return;
      } catch (error: any) {
        const status = error?.response?.status;
        if (attempt === maxRetries) {
          if (Axios.isAxiosError(error)) {
            throw new Error(`Payment API failed after retries: ${status}`);
          }
          throw new Error(`Payment API failed unexpectedly after retries.${error}`);
        }
        await new Promise(res => setTimeout(res, delayMs));
      }
    }
    throw new Error(`No fee payment information found within ${LONG_TIMEOUT} ms.`);
  }

  private defendantIds: string[] = [];
  private def1Details: { id: string; name: string } | null = null;
  private solicitor1Details: { email: string; password: string } | null = null;
  private async getCaseAPIForLR(getDetails: actionData): Promise<void> {
    const getCaseApi = Axios.create(createCaseEventTokenApiData.createCaseEventTokenApiInstance());
    try {
      const createResponse = await this.apiRetry(() => getCaseApi.get(getCaseApiData.getCaseApiEndPoint()));
      if (typeof getDetails === 'string' && getDetails === 'Claim Submission Time') {
        process.env.Submission_TIME = formatDateTimeBST(createResponse.data.last_state_modified_on);
        console.log(`\n✅ The claim was submitted on "${process.env.Submission_TIME}"`)
      } else {
        const allDefendants = createResponse.data.data.allDefendants;
        const defendantIds = allDefendants.map((d: any) => d.id);
        if (defendantIds.length === 0) throw new Error(`No Defendants ID retrieved and the status is ${createResponse.status}`);

        const solicitor1 = user.defendantSolicitor;
        const solicitor2 = user.defendantSolicitor2;

        if (!solicitor1?.email || !solicitor1?.password) {
          throw new Error('Solicitor 1 credentials are missing.');
        }
        if (!solicitor2?.email || !solicitor2?.password) {
          throw new Error('Solicitor 2 credentials are missing.');
        }

        // Clear the shared list before recording this case's defendants.
        defendantUserDetails.length = 0;
        for (let index = 0; index < allDefendants.length; index++) {
          const defendant = allDefendants[index];
          process.env.Defendant_ID = defendant.id;

          const defendantName =
            defendant.value?.nameKnown === 'YES'
              ? `${defendant.value.firstName} ${defendant.value.lastName}`
              : '';

          defendantUserDetails.push({
            id: defendant.id,
            name: defendantName,
          });

          // Defendants 1 & 2 -> Solicitor 1, Defendant 3 -> Solicitor 2
          const solicitor = index < 2 ? solicitor1 : solicitor2;

          // Store def1 + solicitor1 details for reuse in makeAnApplicationAPI
          if (index === 0) {
            this.def1Details = { id: defendant.id, name: defendantName };
            this.solicitor1Details = {
              email: solicitor.email as string,
              password: solicitor.password as string,
            };
          }

          await this.generateSolicitorAccessToken(
            solicitor.email as string,
            solicitor.password as string
          );

          await performAction('linkSolicitorAPI', solicitor.email as string);

          console.log(`✅ Defendant ${index + 1} (${defendant.id}) linked to ${solicitor.email}`);
        }
        console.log(`\n✅ GET DEFENDANT ID SUCCESSFUL : STATUS ${createResponse.status}`);
      }

    } catch (error: any) {
      const status = error?.response?.status;
      const responseBody = error?.response?.data;

      console.error("=== ERROR RESPONSE ===");
      console.error("HTTP Status:", status);
      console.error("Exception:", responseBody?.exception);
      console.error("Error:", responseBody?.error);
      console.error("Message:", responseBody?.message);
      console.error("Path:", responseBody?.path);
      console.error("Timestamp:", responseBody?.timestamp);
      console.error("Full response body:", JSON.stringify(responseBody, null, 2));

      if (!status) {
        // Not an HTTP error response: a network failure, or an error thrown after the GET
        // (IDAM token, linkSolicitorAPI, missing allDefendants). Keep the original message.
        throw new Error(`Defendant id not retrieved: ${error?.code ? `${error.code} ` : ''}${error?.message ?? error}`, { cause: error });
      }
      throw new Error(`Retrieving defendant id failed with status ${status}. Response received is ${responseBody?.message}`);
    }
  }
  private async makeAnApplicationAPIForLR(caseData: actionData): Promise<void> {
    const solicitor1 = user.defendantSolicitor;
    const solicitor2 = user.defendantSolicitor2;

    if (!solicitor1?.email || !solicitor1?.password) {
      throw new Error('Solicitor 1 credentials are missing.');
    }
    if (!solicitor2?.email || !solicitor2?.password) {
      throw new Error('Solicitor 2 credentials are missing.');
    }

    let makeAnApplicationPayloadData = typeof caseData === "object" && "data" in caseData ? caseData.data : caseData;

    // Determine which defendant this payload belongs to by matching any value
    // in the payload against known defendant IDs
    const payloadValues = Object.values(makeAnApplicationPayloadData ?? {});
    const defendantIndex = defendantUserDetails.findIndex(d => payloadValues.includes(d.id));

    if (defendantIndex === -1) {
      throw new Error('Could not determine defendant for this application payload. Ensure getCaseAPIForLR has run first.');
    }

    // Def1 & Def2 -> Solicitor 1, Def3 -> Solicitor 2
    const solicitor = defendantIndex < 2 ? solicitor1 : solicitor2;

    await this.generateSolicitorAccessToken(
      solicitor.email as string,
      solicitor.password as string
    );

    const makeAnApplicationApi = Axios.create(makeAnApplicationEventTokenApiData.makeAnApplicationEventTokenApiInstance());
    try {
      process.env.MAA_EVENT_TOKEN = (await this.apiRetry(() => makeAnApplicationApi.get(makeAnApplicationEventTokenApiData.makeAnApplicationEventTokenApiEndPoint()))).data.token;
      makeAnApplicationPayloadData = await withUploadedTestDocuments(
        typeof caseData === "object" && "data" in caseData ? caseData.data : caseData);
      const genAppResponse = await this.apiRetry(() => makeAnApplicationApi.post(makeAnApplicationApiData.makeAnApplicationApiEndPoint(), {
        data: makeAnApplicationPayloadData,
        event: { id: makeAnApplicationApiData.makeAnApplicationEventName },
        event_token: process.env.MAA_EVENT_TOKEN,
      }));
      caseInfo.id = genAppResponse.data.id;
      caseInfo.fid = genAppResponse.data.id.replace(/(.{4})(?=.)/g, "$1-");
      caseInfo.state = genAppResponse.data.state;
      console.log(`\n✅ MAKE AN APPLICATION API CALL SUCCESSFUL`)
    } catch (error: any) {
      const status = error?.response?.status;
      const responseBody = error?.response?.data;
      if (status === 404) {
        console.error(makeAnApplicationPayloadData);
        throw new Error(`Make an application failed: endpoint not found (404).please check the payload above \n ${error}`);
      }
      console.error("=== ERROR RESPONSE ===");
      console.error("HTTP Status:", status);
      console.error("Exception:", responseBody?.exception);
      console.error("Error:", responseBody?.error);
      console.error("Message:", responseBody?.message);
      console.error("Path:", responseBody?.path);
      console.error("Timestamp:", responseBody?.timestamp);
      console.error("Full response body:", JSON.stringify(responseBody, null, 2));

      if (!status) {
        throw new Error('Make an application: no response from server.');
      }
      throw new Error(`Make an application failed with status ${status}.Response received is ${responseBody?.message}}`);
    }
  }

  private async midEventRespondPossessionClaimLRAPI(midEvent: actionRecord): Promise<void> {

    // Axios defaults to no timeout; without one each hung attempt waits for the gateway, and 5 retries took ~3 minutes.
    const validateApi = Axios.create({
      ...midEventLRRespondPossessionClaimApiData.midEventLRRespondPossessionClaimApiInstance(midEvent.defendantID),
      timeout: LONG_TIMEOUT,
    });

    const midEventPayload = await withUploadedTestDocuments(
      typeof midEvent === "object" && "data" in midEvent ? midEvent.data : midEvent);

    try {
      // Start the event first so CCD has an event context for the mid-event validate call.
      await this.apiRetry(() =>
        validateApi.get(`/cases/${process.env.CASE_NUMBER}/event-triggers/respondPossessionClaim`), SUBMIT_RETRIES);
      const response = await this.apiRetry(() =>
        validateApi.post(
          midEventLRRespondPossessionClaimApiData.midEventLRRespondPossessionClaimApiEndPoint(),
          midEventPayload
        ), SUBMIT_RETRIES
      );
      console.log(`\n✅ MID EVENT LEGAL REPRESENTATIVE RESPONSE SUCCESSFUL:${response.status}`);
    } catch (error: any) {
      const status = error?.response?.status;
      const responseBody = error?.response?.data;
      console.error("=== ERROR RESPONSE ===");
      console.error("HTTP Status:", status);
      console.error("Exception:", responseBody?.exception);
      console.error("Error:", responseBody?.error);
      console.error("Message:", responseBody?.message);
      console.error("Path:", responseBody?.path);
      console.error("Timestamp:", responseBody?.timestamp);
      console.error("Full response body:", JSON.stringify(responseBody, null, 2));

      if (!status) {
        throw new Error(`MID EVENT LEGAL REPRESENTATIVE RESPONSE FAILED: NO RESPONSE FROM SERVER`);
      }
      throw new Error(`MID EVENT LEGAL REPRESENTATIVE RESPONSE FAILED${status}.RESPONSE RECEIVED IS ${responseBody?.message}}`);

    }
  }

  private async midEventRespondPossessionClaimCitizenAPI(midEvent: actionRecord): Promise<void> {
    const api = Axios.create(respondPossessionClaimCitizenApiData.eventTokenApiInstance());
    await api.get(`/cases/${process.env.CASE_NUMBER}/event-triggers/respondPossessionClaim`);
    await api.post(
      respondPossessionClaimCitizenApiData.midEventApiEndPoint(),
      await withUploadedTestDocuments(typeof midEvent === 'object' && 'data' in midEvent ? midEvent.data : midEvent)
    );
  }

  private async submitPossessionClaimResponseCitizenAPI(): Promise<void> {
    const api = Axios.create(respondPossessionClaimCitizenApiData.eventTokenApiInstance());
    const startEvent = (await api.get(respondPossessionClaimCitizenApiData.eventTokenApiEndPoint())).data;
    await api.post(`/cases/${process.env.CASE_NUMBER}/events`,
      await withUploadedTestDocuments(respondPossessionClaimCitizenApiData.submitPayload(startEvent.token, startEvent.case_details?.case_data?.possessionClaimResponse?.draftVersion ?? 1)));
  }

  private async submitPossessionClaimResponseLRAPI(rtac: actionRecord): Promise<void> {
    // Axios defaults to no timeout, so a hung request would otherwise wait for the gateway to give up.
    const api = Axios.create({
      ...submitPossessionClaimResponseApiDataForLR.submitPossessionClaimResponseApiInstance(),
      timeout: LONG_TIMEOUT,
    });

    try {
      // Fetch a fresh event token (and draftVersion) on every attempt: a token used by a timed-out submit cannot be reused.
      await this.apiRetry(async () => {
        const startEvent = (await api.get(respondPossessionClaimSolicitorEventTokenApiData.respondPossessionClaimSolicitorApiEndPoint())).data;
        const draftVersion = startEvent.case_details?.case_data?.possessionClaimResponse?.draftVersion ?? 1;
        const response = await api.post(submitPossessionClaimResponseApiDataForLR.submitPossessionClaimResponseApiEndPoint(),
          submitPossessionClaimResponseApiDataForLR.submitPossessionClaimResponsePayload(startEvent.token, rtac.defendantID as string, draftVersion),
          { timeout: VERY_LONG_TIMEOUT });

        console.log(`\n✅ SUBMIT LEGAL REPRESENTATIVE RESPONSE SUCCESSFUL FOR CASE NUMBER ${process.env.CASE_NUMBER} : STATUS ${response.status}`);
        return response;
      }, SUBMIT_RETRIES);
    } catch (error: any) {
      const status = error?.response?.status;
      const responseBody = error?.response?.data;
      console.error("=== ERROR RESPONSE ===");
      console.error("HTTP Status:", status);
      console.error("Exception:", responseBody?.exception);
      console.error("Error:", responseBody?.error);
      console.error("Message:", responseBody?.message);
      console.error("Path:", responseBody?.path);
      console.error("Timestamp:", responseBody?.timestamp);
      console.error("Full response body:", JSON.stringify(responseBody, null, 2));

      if (!status) {
        throw new Error(`Submitting possession claim response failed: no response from server`);
      }
      throw new Error(`Submitting possession claim response failed ${status}.Response received is ${responseBody?.message}}`);

    }

  };
  private async updatePaymentAPILRCC(payType?: actionRecord): Promise<void> {
    const isCounterClaim = Boolean(payType?.app);
    // Only read the marker for counterclaim payments; other callers are unaffected
    const before = isCounterClaim ? await this.readCaseLastModified() : undefined;

    const paymentApi = Axios.create(paymentApiData.paymentApiInstance());
    const maxRetries = actionRetries + actionRetries;
    const delayMs = VERY_SHORT_TIMEOUT;
    const payLoad = paymentApiData.paymentUpdatePayload;
    let paid = false;

    for (let attempt = 1; attempt <= maxRetries; attempt++) {
      try {
        const response = await paymentApi.get(paymentApiData.getFeePaymentInfoApiEndPoint());
        const paymentInfo = response.data;
        if (!paymentInfo?.length) {
          throw new Error('No payment information found.');
        }

        let selected = paymentInfo[0]; // unchanged for non-counterclaim payments

        if (isCounterClaim) {
          const amt = Number(payType?.amt);
          const escapeRegExp = (s: string) => s.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
          const amountPatterns = [...new Set([String(amt), String(amt / 100), (amt / 100).toFixed(2)])].map(
            v => new RegExp(`(^|[^\\d.])${escapeRegExp(v)}(?!\\d)(?!\\.\\d*[1-9])`)
          );
          const matchesAmount = (p: any) => amountPatterns.some(r => r.test(JSON.stringify(p)));

          const matchIndex = [...paymentInfo].reverse().findIndex(matchesAmount);
          if (matchIndex === -1) {
            throw new Error(
              `No service request matching amount ${amt} (or ${amt / 100}) yet. Payment info: ${JSON.stringify(paymentInfo)}`
            );
          }
          selected = paymentInfo[paymentInfo.length - 1 - matchIndex];
        }

        const requestReference = selected.serviceRequestReference;
        const updateResponse = await paymentApi.put(
          paymentApiData.updatePaymentApiEndPoint,
          payLoad(requestReference, payType?.amt as number)
        );
        if (updateResponse.status === 200 || updateResponse.status === 204) {
          console.log(`\n✅ PAYMENT SUCCESSFUL AND THE RESPONSE IS : ${updateResponse.status}\n`);
          paid = true;
          break; // leave the retry loop; the settle wait happens below, outside the try/catch
        }
        throw new Error(`Payment update failed with status ${updateResponse.status}`);
      } catch (error: any) {
        const status = error?.response?.status;
        if (attempt === maxRetries) {
          if (Axios.isAxiosError(error)) {
            throw new Error(`Payment API failed after retries: ${status}`);
          }
          throw new Error(`Payment API failed unexpectedly after retries.${error}`);
        }
        await new Promise(res => setTimeout(res, delayMs));
      }
    }

    if (!paid) {
      throw new Error('Payment API failed after multiple retries');
    }

    // Replaces the fixed 90s sleep: returns as soon as the case changes
    if (isCounterClaim) {
      await this.waitForCaseUpdate(before);
    }
  }

  private async readCaseLastModified(): Promise<string | undefined> {
    const getCaseApi = Axios.create(createCaseEventTokenApiData.createCaseEventTokenApiInstance());
    const { data } = await getCaseApi.get(getCaseApiData.getCaseApiEndPoint());
    return data?.last_modified;
  }

  private async waitForCaseUpdate(before: string | undefined): Promise<void> {
    if (!before) {
      console.warn('⚠️ Case GET has no "last_modified"; cannot detect payment processing, skipping wait.');
      return;
    }
    const timeoutMs = Number(process.env.PAYMENT_SETTLE_TIMEOUT_MS ?? 90_000);
    const intervalMs = 3_000;
    const deadline = Date.now() + timeoutMs;
    let current: string | undefined = before;

    while (Date.now() < deadline) {
      current = await this.readCaseLastModified();
      if (current && current !== before) {
        console.log(`✅ Counterclaim payment processed: last_modified ${before} -> ${current}`);
        return;
      }
      await new Promise(resolve => setTimeout(resolve, intervalMs));
    }
    throw new Error(
      `Counterclaim payment accepted but the case did not change within ${timeoutMs}ms ` +
      `(last_modified stayed ${current}).`
    );
  }

  private async apiRetry<T>(
    fn: () => Promise<T>,
    retries = actionRetries,
    delay = 2000
  ): Promise<T> {
    try {
      return await fn();
    } catch (error: any) {
      const status = error?.response?.status;

      const shouldRetry =
        !status ||
        [429, 500, 502, 503, 504].includes(status);

      const target = [error?.config?.method?.toUpperCase(), error?.config?.url]
        .filter(Boolean).join(' ') || '<unknown endpoint>';
      if (!shouldRetry || retries <= 1) {
        console.warn(`[apiRetry] giving up on ${target} after status ${status ?? '<none>'}`
          + `${shouldRetry ? ' — retries exhausted' : ' — status not retryable'}`);
        throw error;
      }
      console.warn(`[apiRetry] ${target} failed with status ${status}, retrying in ${delay}ms `
        + `(${retries - 1} left)`);
      await new Promise((resolve) => setTimeout(resolve, delay));

      return this.apiRetry(fn, retries - 1, delay * 2);
    }
  }

  private async updateCaseStateAPI(caseData: actionRecord): Promise<void> {
    await this.getAccessToken(caseData.email as string, caseData.password as string);
    const changeCaseStateApi = Axios.create(updateCaseStateEventTokenApiData.updateCaseStateEventTokenApiInstance());
    let updateStatePayloadData = typeof caseData === "object" && "data" in caseData ? caseData.data : caseData;
    try {
      process.env.CaseStateChange_EVENT_TOKEN = (await changeCaseStateApi.get(updateCaseStateEventTokenApiData.updateCaseStateEventTokenApiEndPoint())).data.token;
      updateStatePayloadData = typeof caseData === "object" && "data" in caseData ? caseData.data : caseData;
      const changeStateResponse = await changeCaseStateApi.post(updateCaseStateApiData.updateCaseStateApiEndPoint(), {
        data: updateStatePayloadData,
        event: { id: updateCaseStateApiData.changeStateEventName },
        event_token: process.env.CaseStateChange_EVENT_TOKEN,
        case_reference: process.env.CASE_NUMBER,
      });
      console.log(`\n✅ CASE STATE CHANGED SUCCESSFUL : STATUS ${changeStateResponse.status}`);
    }
    catch (error: any) {
      const status = error?.response?.status;
      const responseBody = error?.response?.data;
      if (status === 404) {
        console.error(updateStatePayloadData);
        throw new Error(`Add a hearing: endpoint not found (404).please check the payload above \n ${error}`);
      }
      console.error("=== ERROR RESPONSE ===");
      console.error("HTTP Status:", status);
      console.error("Exception:", responseBody?.exception);
      console.error("Error:", responseBody?.error);
      console.error("Message:", responseBody?.message);
      console.error("Path:", responseBody?.path);
      console.error("Timestamp:", responseBody?.timestamp);
      console.error("Full response body:", JSON.stringify(responseBody, null, 2));

      if (!status) {
        throw new Error('Case State Change: no response from server.');
      }
      throw new Error(`Case State Change failed with status ${status}.Response received is ${responseBody?.message}}`);
    }
  }

  // Enters a Standard breathing space as the hearing centre admin (the user the breathing space UI spec uses; the plain
  // caseworker account gets "No case type found" from CCD). pcs-api then moves a paid warrant from CASE_PROGRESSION to
  // BREATHING_SPACE, a state in which bailiff events such as "Add a bailiff note" are available.
  private async enterBreathingSpaceAPI(): Promise<void> {
    await this.getAccessToken(user.hearingCenterAdmin.email as string, user.hearingCenterAdmin.password as string);
    const breathingSpaceApi = Axios.create(enterBreathingSpaceApiData.enterBreathingSpaceApiInstance());
    try {
      const eventToken = (await this.apiRetry(() =>
        breathingSpaceApi.get(enterBreathingSpaceApiData.enterBreathingSpaceEventTokenApiEndPoint()))).data.token;
      // Not retried: a retried submit could enter breathing space twice.
      const response = await breathingSpaceApi.post(enterBreathingSpaceApiData.enterBreathingSpaceApiEndPoint(), {
        data: enterBreathingSpaceApiData.enterStandardBreathingSpacePayload(),
        event: { id: enterBreathingSpaceApiData.enterBreathingSpaceEventName },
        event_token: eventToken,
      });
      console.log(`\n✅ ENTER BREATHING SPACE SUCCESSFUL WITH STATUS: ${response.status}`);
    } catch (error: any) {
      const status = error?.response?.status;
      const responseBody = error?.response?.data;
      console.error('Full response body:', JSON.stringify(responseBody, null, 2));
      throw new Error(`Enter breathing space failed with status ${status}. Response received is ${responseBody?.message}`);
    }
  }

  private async sleep(ms: number): Promise<void> {
    return new Promise(resolve => setTimeout(resolve, ms));
  }
}
