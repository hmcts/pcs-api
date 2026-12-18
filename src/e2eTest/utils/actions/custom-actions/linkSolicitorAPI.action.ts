import { Page } from '@playwright/test';
import Axios from 'axios';


import { actionData, IAction } from '../../interfaces';
import { linkSolicitorTokenApiData } from '@data/api-data/linkSolicitorEventToken.api.data';
import { user } from '@data/user-data';
import { actionRetries, VERY_SHORT_TIMEOUT } from 'playwright.config';

// The API answers an already-linked party with a generic 500 ("Failed to create CCD case"), not a 409,
// so remember what this worker has linked and skip repeats (e.g. getCaseAPI called twice for one case).
const linkedParties = new Set<string>();

export class LinkSolicitorAPIAction implements IAction {
  async execute(page: Page, action: string,data?: actionData): Promise<void> {
    const actionsMap = new Map<string, () => Promise<void>>([
      ['linkSolicitorAPI', () => this.linkSolicitorAPI(data as string)],

    ]);
    const actionToPerform = actionsMap.get(action);
    if (!actionToPerform) {
      throw new Error(`No action found for '${action}'`);
    }
    await actionToPerform();
  }

  private async linkSolicitorAPI(userEmail:string): Promise<void> {
    const linkSolicitorApi = Axios.create(
      linkSolicitorTokenApiData.linkSolicitorTokenApiInstance()
    );

    const linkKey = `${process.env.CASE_NUMBER}:${process.env.Defendant_ID}:${userEmail}`;
    if (linkedParties.has(linkKey)) {
      console.log(`\n✅ LINK SOLICITOR TO DEFENDANT: ${userEmail} already linked to defendant ${process.env.Defendant_ID}, skipping`);
      return;
    }

    const maxRetries = actionRetries;

    for (let attempt = 1; attempt <= maxRetries; attempt++) {
      try {
        await linkSolicitorApi.post(
          linkSolicitorTokenApiData.linkSolicitorApiEndPoint()
        );

        console.log(`\n✅ LINK SOLICITOR TO DEFENDANT:`);
        console.log(`Successfully Linked Solicitor: ${userEmail} with Defendant with id ${process.env.Defendant_ID}`);
        linkedParties.add(linkKey);
        break;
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

        if (status === 409) {
          // The solicitor's organisation already represents this defendant (e.g. an earlier
          // attempt or an earlier getCaseAPI call linked it), which is the state we want.
          console.log(`\n✅ LINK SOLICITOR TO DEFENDANT: already linked (${responseBody?.message})`);
          linkedParties.add(linkKey);
          return;
        }

        if (status && status >= 400 && status < 500) {
          // A client error will not change on retry: the case or party is wrong, or the token is bad.
          throw new Error(
            `Linking Solicitor failed. Status: ${status}, Message: ${responseBody?.message ?? error?.message}`
          );
        }

        if (attempt === maxRetries) {
          throw new Error(
            `Linking Solicitor failed after ${attempt} attempts. Status: ${status}, Message: ${responseBody?.message}`
          );
        }

        console.warn(`⚠️ Retry attempt ${attempt} failed. Retrying...`);

        await new Promise((res) => setTimeout(res, VERY_SHORT_TIMEOUT));
      }
    }
  }
}
