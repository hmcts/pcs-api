import { Page, expect } from '@playwright/test';
import { IValidation } from '@utils/interfaces';

export class ElementToBeDisabledValidation implements IValidation {
  async validate(page: Page, validation: string, fieldName?: string): Promise<void> {
    const button = page.getByRole('button', { name: String(fieldName), exact: true });
    await expect(button).toBeDisabled();
  }
}
