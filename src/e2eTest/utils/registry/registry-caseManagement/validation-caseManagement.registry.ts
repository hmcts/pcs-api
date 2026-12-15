import {IValidation} from '@utils/interfaces/validation.interface';
import {TextValidation} from '@utils/validations/element-validations/text.validation';
import {BannerAlertValidation} from '@utils/validations/element-validations/bannerAlert.validation';
import {VisibilityValidation} from '@utils/validations/element-validations/visibility.validation';
import {FormLabelValueValidation} from '@utils/validations/element-validations/formLabelValue.validation';
import {OptionListValidation} from '@utils/validations/element-validations/optionList.validation';
import {MainHeaderValidation} from '@utils/validations/element-validations/pageHeader.validation';
import {ErrorMessageValidation} from '@utils/validations/element-validations/error-message.validation';
import {RadioButtonValidation} from '@utils/validations/element-validations/radioButton.validation';
import {PageContentValidation} from "@utils/validations/element-validations/pageContent.validation";
import {InputErrorValidation} from "@utils/validations/element-validations/inputError.validation";
import {ValidatePrePopulatedValues} from '@utils/validations/element-validations/validatePrePopulatedValues.validation';
import { DropdownOptionValidation } from '@utils/validations/element-validations/dropdownOption.validation';

export class ValidationRegistry {
  private static validations: Map<string, IValidation> = new Map<string, IValidation>([
    ['text', new TextValidation()],
    ['bannerAlert', new BannerAlertValidation()],
    ['formLabelValue', new FormLabelValueValidation()],
    ['optionList', new OptionListValidation()],
    ['mainHeader', new MainHeaderValidation()],
    ['dropdownOption', new DropdownOptionValidation()],
    ['errorMessage', new ErrorMessageValidation()],
    ['radioButtonChecked', new RadioButtonValidation()],
    ['elementToBeVisible', new VisibilityValidation()],
    ['elementNotToBeVisible', new VisibilityValidation()],
    ['waitUntilElementDisappears', new VisibilityValidation()],
    ['buttonToBeDisabled', new VisibilityValidation()],
    ['autoValidatePageContent', new PageContentValidation()],
    ['inputError', new InputErrorValidation()],
    ['validateRadioButtonValues', new ValidatePrePopulatedValues()],
    ['validateInputTextValues', new ValidatePrePopulatedValues()],
    ['validateCheckBoxSelection', new ValidatePrePopulatedValues()],
    ['validateLabelledFieldValue', new ValidatePrePopulatedValues()],
  ]);

  static getValidation(validationType: string): IValidation {
    const validation = this.validations.get(validationType);
    if (!validation) {
      throw new Error(`Validation '${validationType}' is not registered. Available validations: ${Array.from(this.validations.keys()).join(', ')}`);
    }
    return validation;
  }

  static getAvailableValidations(): string[] {
    return Array.from(this.validations.keys());
  }
}