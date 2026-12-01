import { createCaseEventTokenApiData, fetchPINsApiData, getCaseApiData } from '@data/api-data';
import { expect, test } from '@playwright/test';
import axios from 'axios';
import { VERY_LONG_TIMEOUT } from 'playwright.config';

export async function waitForClaimIssuance(defendantCount: number): Promise<void> {
  await test.step('Wait for the claim form and defendant access codes', async () => {
    const caseApi = axios.create(createCaseEventTokenApiData.createCaseEventTokenApiInstance());
    const pinsApi = axios.create(fetchPINsApiData.fetchPINSApiInstance());

    // These outputs are saved by the system events that advance the case revision.
    await expect.poll(async () => {
      const [{ data: caseDetails }, { data: pins }] = await Promise.all([
        caseApi.get<{ data: { allDocuments?: { value: { document_filename: string } }[] } }>(
          getCaseApiData.getCaseApiEndPoint()
        ),
        pinsApi.get<Record<string, unknown>>(fetchPINsApiData.fetchPINsApiEndPoint())
      ]);

      return {
        claimFormAttached: caseDetails.data.allDocuments?.some(
          ({ value }) => value.document_filename === 'Claim - Claimant 1.pdf'
        ) ?? false,
        defendantAccessCodes: Object.keys(pins).length
      };
    }, { timeout: VERY_LONG_TIMEOUT, intervals: [2000] }).toEqual({
      claimFormAttached: true,
      defendantAccessCodes: defendantCount
    });
  });
}
