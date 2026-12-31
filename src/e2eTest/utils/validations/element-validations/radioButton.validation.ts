import { Page, expect } from '@playwright/test';
import { IValidation, validationData } from '../../interfaces/validation.interface';

export class RadioButtonValidation implements IValidation {
  async validate(page: Page, validation: string, fieldName?: string, status?: validationData): Promise<void> {
    // Welsh labels can contain each other ("Ydw" is part of "Nac ydw"), so match exactly in Welsh runs.
    const exact = process.env.RUN_E2E_IN_WELSH?.toLowerCase() === 'true';
    const radio = page.getByRole('radio', { name: String(fieldName), exact });
    if (status) {
      await expect(radio).toBeChecked();
    } else {
      await expect(radio).not.toBeChecked();
    }
  }
}
