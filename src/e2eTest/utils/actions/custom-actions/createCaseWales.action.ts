import {actionData, actionRecord, IAction} from '@utils/interfaces';
import test, {Page} from '@playwright/test';
import {performAction, performActions, performValidation} from '@utils/controller';
import {addressInfo, caseNumber, CreateCaseAction} from "@utils/actions/custom-actions/createCase.action";
import {
  // migration (page-data → page-data-figma)
  contactPreferences,
  documentsYouVeUploadedCheckListWales,
  exemptLandlord,
  occupationLicenceDetailsWales,
  prohibitedConductWales,
} from '@data/page-data-figma';
import {asbQuestionsWales} from '@data/page-data/asbQuestionsWales.page.data';
import {RELEASE_1_4_ENABLED, resolveLdFlagged, whenLdFlag} from '@utils/actions/custom-actions/launchDarkly.action';

export class CreateCaseWalesAction extends CreateCaseAction implements IAction {
  async execute(page: Page, action: string, fieldName: actionData | actionRecord, data?: actionData): Promise<void> {
    const actionsMap = new Map<string, () => Promise<void>>([
      ['selectClaimantDetails', () => this.selectClaimantDetails(fieldName as actionRecord)],
      ['validateExemptLandlordCaseDetails', () => this.validateExemptLandlordCaseDetails(fieldName as actionRecord)],
      ['selectProhibitedConductStandardContract', () => this.selectProhibitedConductStandardContract(fieldName as actionRecord)],
      ['selectOccupationContractOrLicenceDetails', () => this.selectOccupationContractOrLicenceDetails(fieldName as actionRecord)],
      ['selectAsb', () => this.selectAsb(fieldName as actionRecord)],
      ['requiredDocumentsUpload', () => this.requiredDocumentsUpload(fieldName as actionRecord)],
      ['selectDocumentsYouVeUploadedCheckList', () => this.selectDocumentsYouVeUploadedCheckList(fieldName as actionRecord)]
    ]);
    const actionToPerform = actionsMap.get(action);
    if (!actionToPerform) throw new Error(`No action found for '${action}'`);
    await actionToPerform();
  }

  // HDPI-7998: the Exempt landlord page is removed from the Wales journey when release 1.4 is ON.
  private async selectClaimantDetails(claimant: actionRecord) {
    const release1dot4Enabled = await resolveLdFlagged(whenLdFlag(RELEASE_1_4_ENABLED, {on: true, off: false}));
    await test.step(`Exempt landlord page is shown only when feature flag ${RELEASE_1_4_ENABLED} is OFF - It is ${release1dot4Enabled} for current run`, async () => {
      if (release1dot4Enabled) {
        await performValidation('mainHeader', contactPreferences.mainHeader);
        await performValidation('elementNotToBeVisible', exemptLandlord.wereYouRegisteredUnderPart1Question);
        return;
      }
      await performValidation('mainHeader', exemptLandlord.mainHeader);
      await performValidation('text', {elementType: 'paragraph', text: 'Case number: ' + caseNumber});
      await performValidation('text', {elementType: 'paragraph', text: 'Property address: '+addressInfo.buildingStreet+', '+addressInfo.townCity+', '+addressInfo.engOrWalPostcode});
      await performAction('clickRadioButton', {question: claimant.question1, option: claimant.option1});
      await performAction('clickButtonAndVerifyPageNavigation', exemptLandlord.continueButton, contactPreferences.mainHeader);
    });
  }

  // HDPI-7998: the Case Details tab drops the exempt landlord question when release 1.4 is ON.
  private async validateExemptLandlordCaseDetails(caseSummaryData: actionRecord) {
    const release1dot4Enabled = await resolveLdFlagged(whenLdFlag(RELEASE_1_4_ENABLED, {on: true, off: false}));
    await test.step(`Claimant registration and licensing is shown only when feature flag ${RELEASE_1_4_ENABLED} is OFF - It is ${release1dot4Enabled} for current run`, async () => {
      if (release1dot4Enabled) {
        await performValidation('elementNotToBeVisible', exemptLandlord.wereYouRegisteredUnderPart1Question);
        return;
      }
      await performAction('validateCaseSummaryDetails', {
        ...caseSummaryData,
        section: 'Claimant registration and licensing',
        table: 'Claimant registration and licensing'
      });
    });
  }

  private async selectOccupationContractOrLicenceDetails(occupationContractData: actionRecord) {
    await performValidation('mainHeader', occupationLicenceDetailsWales.mainHeader);
    await performValidation('text', {elementType: 'paragraph', text: 'Case number: ' + caseNumber});
    await performValidation('text', {elementType: 'paragraph', text: 'Property address: '+addressInfo.buildingStreet+', '+addressInfo.townCity+', '+addressInfo.engOrWalPostcode});
    await performAction('clickRadioButton', {
      question: occupationContractData.occupationContractQuestion,
      option: occupationContractData.occupationContractType
    });
    if (occupationContractData.occupationContractType === occupationLicenceDetailsWales.otherRadioOption) {
      await performAction('inputText', occupationLicenceDetailsWales.GiveDetailsAboutHiddenTextLabel, occupationLicenceDetailsWales.GiveDetailsAboutHiddenTextInput);
    }
    if (occupationContractData.day && occupationContractData.month && occupationContractData.year) {
      await performActions(
        'Enter Date',
        ['inputText', occupationLicenceDetailsWales.dayTextLabel, occupationContractData.day],
        ['inputText', occupationLicenceDetailsWales.monthTextLabel, occupationContractData.month],
        ['inputText', occupationLicenceDetailsWales.yearTextLabel, occupationContractData.year]);
    }
    if (occupationContractData.files) {
      await performAction('uploadFile', occupationContractData.files);
    }
    await performAction('clickButton', occupationLicenceDetailsWales.continueButton);
  }

  private async selectProhibitedConductStandardContract(prohibitedConduct: actionRecord) {
    await performValidation('text', {elementType: 'paragraph', text: 'Case number: ' + caseNumber});
    await performValidation('text', {elementType: 'paragraph', text: 'Property address: '+addressInfo.buildingStreet+', '+addressInfo.townCity+', '+addressInfo.engOrWalPostcode});
    await performAction('clickRadioButton', {question: prohibitedConduct.question1, option: prohibitedConduct.option1});
    if (prohibitedConduct.option1 == prohibitedConductWales.yesRadioOption) {
      await performAction('inputText', prohibitedConduct.label1, prohibitedConduct.input1);
      await performAction('clickRadioButton', {question: prohibitedConduct.question2, option: prohibitedConduct.option2});
      if (prohibitedConduct.option2 == prohibitedConductWales.yesRadioOption) {
        await performAction('inputText', prohibitedConduct.label2, prohibitedConduct.input2);
      }
    }
    await performAction('clickButton', prohibitedConductWales.continueButton);
  }

  private async selectAsb(asbQuestions: actionRecord) {
    await performValidation('text', {elementType: 'paragraph', text: 'Case number: ' + caseNumber});
    await performValidation('text', {
      elementType: 'paragraph',
      text: `Property address: ${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}`
    });
    await performAction('clickRadioButton', {
      question: asbQuestionsWales.isThereActualOrThreatenedAsbQuestion,
      option: asbQuestions.asbChoice
    });
    if (asbQuestions.asbChoice == asbQuestionsWales.yesRadioOption) {
      await performAction('inputText', asbQuestionsWales.giveDetailsOfAsbHiddenTextLabel, asbQuestions.giveDetailsOfAsb);
    }
    await performAction('clickRadioButton', {
      question: asbQuestionsWales.isThereActualIllegalPurposesQuestion,
      option: asbQuestions.illegalPurposesChoice
    });
    if (asbQuestions.illegalPurposesChoice === asbQuestionsWales.yesRadioOption) {
      await performAction('inputText', asbQuestionsWales.giveDetailsOfIllegalHiddenTextLabel, asbQuestions.giveDetailsOfIllegal);
    }
    await performAction('clickRadioButton', {
      question: asbQuestionsWales.hasThereBeenOtherProhibitedQuestion,
      option: asbQuestions.prohibitedConductChoice
    });
    if (asbQuestions.prohibitedConductChoice === asbQuestionsWales.yesRadioOption) {
      await performAction('inputText', asbQuestionsWales.giveDetailsOfTheOtherHiddenTextLabel, asbQuestions.giveDetailsOfTheOther);
    }
    await performAction('clickButton', asbQuestionsWales.continueButton);
  }

  private async requiredDocumentsUpload(reqDocs: actionRecord){
    await performValidation('text', { elementType: 'paragraph', text: 'Case number: ' + caseNumber });
    await performValidation('text', {
      elementType: 'paragraph',
      text: `Property address: ${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}`
    });
    await performAction('clickRadioButton', {
      question: reqDocs.question,
      option: reqDocs.option
    });
    if (reqDocs.option === 'Yes') {
      await performAction('uploadFile', reqDocs.file);
    } else {
      await performAction('inputText', reqDocs.label, reqDocs.input);
    }   

  }

  private async selectDocumentsYouVeUploadedCheckList(documents: actionRecord) {
    await performValidation('text', { elementType: 'paragraph', text: 'Case number: ' + caseNumber });
    await performValidation('text', {
      elementType: 'paragraph',
      text: `Property address: ${addressInfo.buildingStreet}, ${addressInfo.townCity}, ${addressInfo.engOrWalPostcode}`
    });

    if (Array.isArray(documents.uploadedDocuments)) {
      for (const document of documents.uploadedDocuments) {
        await performAction('check', { label: document });
      }
    } else {
      throw new Error('uploadedDocuments must be an array');
    }

    await performAction('clickButton', documentsYouVeUploadedCheckListWales.continueButton);
  }
}
