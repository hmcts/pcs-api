import { Page, test } from '@playwright/test';
import { a11yEnabled } from '@config/a11y.config';
import { settleBeforeAudit } from '@utils/common/locator.utils';
import { actionData, actionRecord, actionTuple } from './interfaces/action.interface';
import { validationData, validationRecord, validationTuple } from './interfaces/validation.interface';
import { AxeUtils } from "@hmcts/playwright-common";
import { cyaStore } from '@utils/validations/custom-validations/CYA/cyaPage.validation';
import { logToBrowser } from './test-logger';
import { ActionCMRegistry } from './registry/registry-caseManagement/action-caseManagement.registry';
import { ValidationRegistry } from './registry/registry-caseManagement/validation-caseManagement.registry';
import { axe_Exclusions } from '@config/axe_exclusions.config';
import { CYA_CAPTURE_ACTIONS, CYA_EXCLUDED_ACTIONS, CYA_FLOW_EXCLUDED_ACTIONS } from './validations/custom-validations/CYA/cya-actions-constants';
import { resolveLdFlagged } from './actions/custom-actions/launchDarkly.action';

let testExecutor: { page: Page };
let previousUrl: string = '';
let errorValidationDepth = 0;


export function initializeCMExecutor(page: Page): void {
  testExecutor = { page };
  previousUrl = page.url();
}

function getExecutor(): { page: Page } {
  if (!testExecutor) {
    throw new Error('Test executor not initialized. Call initializeExecutor(page) first.');
  }
  return testExecutor;
}

async function detectPageNavigation(): Promise<boolean> {
  const executor = getExecutor();
  const currentUrl = executor.page.url();

  const pageNavigated = currentUrl !== previousUrl;

  if (pageNavigated) {
    previousUrl = currentUrl;
  }

  return pageNavigated;
}

async function validatePageIfNavigated(action: string): Promise<void> {
  if (action.includes('click')) {
    const pageNavigated = await detectPageNavigation();
    if (pageNavigated) {
      const executor = getExecutor();
      const currentUrl = executor.page.url();

      // Skip accessibility audit for login/auth pages
      if (currentUrl.includes('/login') || currentUrl.includes('/sign-in') ||
        currentUrl.includes('idam') || currentUrl.includes('auth') || currentUrl.includes('#Case%20File%20View') || currentUrl === `${process.env.MANAGE_CASE_BASE_URL}/cases` || currentUrl.includes('make-order')) {
        await performValidation('autoValidatePageContent');
        return;
      }

      await performValidation('autoValidatePageContent');
      try {
        if (a11yEnabled) {
          await settleBeforeAudit(executor.page);
          await test.step("Running Accessibility Scan", async () => {
            await new AxeUtils(executor.page).audit({
              exclude: axe_Exclusions,
            });
          });
        }
      } catch (error) {
        const errorMessage = String((error as Error).message || error).toLowerCase();
        if (errorMessage.includes('execution context was destroyed') ||
          errorMessage.includes('navigation')) {
          console.warn(`Accessibility audit skipped due to navigation: ${errorMessage}`);
        } else {
          throw error;
        }
      }
    }
  }
}

function captureDataForCYA(action: string, fieldName?: actionData | actionRecord, value?: actionData | actionRecord): void {

  const isExcluded = errorValidationDepth > 0 || action.includes('errorValidation') || CYA_EXCLUDED_ACTIONS.has(action);

  if (isExcluded) {
    return;
  }

  if (CYA_CAPTURE_ACTIONS.has(action)) {
    cyaStore.captureAnswer(action, fieldName, value);
  }
}

export async function performAction(action: string, flaggedFieldName?: actionData | actionRecord, flaggedValue?: actionData | actionRecord): Promise<void> {
  const fieldName = await resolveLdFlagged(flaggedFieldName);
  const value = await resolveLdFlagged(flaggedValue);
  const executor = getExecutor();
  const actionInstance = ActionCMRegistry.getAction(action);
  const isExcludedFlowAction = CYA_FLOW_EXCLUDED_ACTIONS.has(action) || action.includes('errorValidation');

  if (isExcludedFlowAction) {

    errorValidationDepth++;
  }

  captureDataForCYA(action, fieldName, value);

  let displayFieldName = fieldName;
  let displayValue = value ?? fieldName;

  if (typeof fieldName === 'string' && fieldName.toLowerCase() === 'password' && typeof value === 'string') {
    displayValue = '*'.repeat(value.length);
  } else if (typeof fieldName === 'object' && fieldName !== null && 'password' in fieldName) {
    const obj = fieldName as Record<string, any>;
    displayValue = { ...obj, password: '*'.repeat(String(obj.password).length) };
    displayFieldName = displayValue;
  } else if (typeof fieldName === 'object' && fieldName !== null && Object.keys(fieldName).some(key => key.includes('Payload'))) {
    const obj = fieldName as Record<string, any>;
    displayValue = Object.fromEntries(
      Object.entries(obj).map(([key, value]) =>
        key.includes('Payload')
          ? [key, 'Payload is Input']
          : [key, value]
      )
    );
    displayFieldName = displayValue;
  }
  let errorValidationRequired = false;

  if (action.includes('errorValidation') && fieldName === 'NO') {
    errorValidationRequired = true;
  }

  if (typeof displayFieldName === "object" && displayFieldName !== null) {
    errorValidationRequired = (
      readValuesFromInputObjects(displayFieldName as actionRecord)
    ).includes("validationReq: NO");
  }

  try {
    if (!errorValidationRequired) {
      const stepText = `${action}${displayFieldName !== undefined ? ` - ${typeof displayFieldName === 'object' ? readValuesFromInputObjects(displayFieldName) : displayFieldName}` : ''}${displayValue !== undefined ? ` with value '${typeof displayValue === 'object' ? readValuesFromInputObjects(displayValue) : displayValue}'` : ''}`;

      await test.step(stepText, async () => {
        await actionInstance.execute(executor.page, action, fieldName, value);
        await logToBrowser(executor.page, stepText);
      });

      await validatePageIfNavigated(action);
    }
  } finally {
    if (isExcludedFlowAction) {
      //isErrorValidationFlow = false;
      errorValidationDepth--;
    }
  }
}

export async function performValidation(validation: string, inputFieldName?: validationData | validationRecord, inputData?: validationData | validationRecord): Promise<void> {
  const executor = getExecutor();
  let fieldName: any;
  let data: any;
  if (typeof inputFieldName === 'object' && inputFieldName !== null && !Array.isArray(inputFieldName) && inputData !== null && typeof inputData === 'object') {
    [fieldName, data] = [inputFieldName, inputData];
  } else if (typeof inputFieldName === 'string') {
    [fieldName, data] = [inputFieldName, inputData];
  } else {
    [fieldName, data] = ['', inputFieldName];
  }
  const validationInstance = ValidationRegistry.getValidation(validation);
  await test.step(`Validated ${validation}${fieldName ? ` - '${typeof fieldName === 'object' ? readValuesFromInputObjects(fieldName) : fieldName}'` : ''}${data !== undefined ? ` with value '${typeof data === 'object' ? readValuesFromInputObjects(data) : data}'` : ''}`, async () => {
    await validationInstance.validate(executor.page, validation, fieldName, data);
  });
}

export async function performActions(groupName: string, ...actions: actionTuple[]): Promise<void> {
  getExecutor();
  await test.step(`Performed action group: ${groupName}`, async () => {
    for (const action of actions) {
      const [actionName, fieldName, value] = action;
      await performAction(actionName, fieldName, value);
    }
  });
}

export async function performValidations(groupName: string, ...validations: validationTuple[]): Promise<void> {
  getExecutor();
  await test.step(`Performed validation group: ${groupName}`, async () => {
    for (const validation of validations) {
      const [validationType, fieldName, data] = validation;
      await performValidation(validationType, fieldName, data);
    }
  });
}

function readValuesFromInputObjects(obj: object): string {
  const keys = Object.keys(obj);
  const formattedPairs = keys.map(key => {
    const value = (obj as actionRecord)[key];
    let valueString: string;
    if (Array.isArray(value)) {
      valueString = `[${value.map(item =>
        typeof item === 'object'
          ? `{ ${readValuesFromInputObjects(item)} }`
          : String(item)
      ).join(', ')}]`;
    } else if (typeof value === 'object' && value !== null) {
      valueString = `{ ${readValuesFromInputObjects(value)} }`;
    } else {
      valueString = String(value);
    }
    return `${key}: ${valueString}`;
  });
  return `${formattedPairs.join(', ')}`;
}
