import { Page } from '@playwright/test';
import { performAction } from '@utils/controller-caseManagement';
import { IAction, actionData, actionRecord } from '@utils/interfaces/action.interface';
import {  
  addJudicialNotes
} from '@data/page-data-figma/page-data-caseManagement-figma';

export class ErrorValidationHOAction implements IAction {
  async execute(page: Page, action: string, errorFlag: string | actionRecord, roles?: actionData): Promise<void> {
    const actionsMap = new Map<string, () => Promise<void>>([
      
      ['errorValidationAddJudicialNotes', () => this.errorValidationAddJudicialNotes(errorFlag as string)],
    ]);
    const actionToPerform = actionsMap.get(action);
    if (!actionToPerform) throw new Error(`No action found for '${action}'`);
    await actionToPerform();
  }

  private async errorValidationAddJudicialNotes(validationReq: string) {
    if (validationReq === 'YES') {
      await performAction('inputErrorValidation', {
        validationType: addJudicialNotes.errorValidationType.one,
        inputArray: addJudicialNotes.errorValidationField.errorTextField,
        header: addJudicialNotes.eventCouldNotBeCreatedErrorMessageHeader,
        label: addJudicialNotes.notesAboutThisCaseTextLabel,
        button: addJudicialNotes.continueButton
      });
    }
  }
}
