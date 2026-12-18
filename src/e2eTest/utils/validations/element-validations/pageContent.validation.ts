import test, {Page} from '@playwright/test';
import {IValidation} from '@utils/interfaces';
import { escapeForRegex, exactTextWithOptionalWhitespaceRegex } from '@utils/common/string.utils';
import * as fs from 'fs';
import * as path from 'path';
import {CYAStore, cyaValidation} from '@utils/validations/custom-validations/CYA/cyaPage.validation';

const ELEMENT_TYPES = [
  'Button', 'Link', 'TableHeader', 'Header', 'Caption', 'Checkbox', 'Question',
  'RadioOption', 'SelectLabel', 'SelectOption', 'HintText',
  'TextLabel', 'Paragraph', 'Tab'
] as const;

type ValidationResult = { element: string; expected: string; status: 'pass' | 'fail' };

const PAGE_RENDER_TIMEOUT = 5000;

export class PageContentValidation implements IValidation {
  private static validationResults = new Map<string, ValidationResult[]>();
  private static validationExecuted = false;
  private static missingDataFiles = new Set<string>();
  private static testCounter = 0;
  private static pageToFileNameMap = new Map<string, string>();
  private static pageToHeaderTextMap = new Map<string, string>();

  private readonly locatorPatterns = {
    Button: (page: Page, value: string) => page.locator(`
                    button:text-is("${value}"),
                    [value="${value}"],
                    [role="link"]:text-is("${value}"),
                    a:text-is("${value}"),
                    button:has(:text-is("${value}"))`),
    Link: (page: Page, value: string) => page.locator(`
                    a:text-is("${value}"),
                    a.govuk-link:text-is("${value}"),
                    button.govuk-js-link:text-is("${value}"),
                    [role="link"]:text-is("${value}"),
                    [aria-label="${value}"],
                    summary>span:text-is("${value}")`),
    TableHeader: (page: Page, value: string) => page.locator(`
                th[scope="row"]:text-is("${value}"),
                th[scope="col"]:text-is("${value}"),
                th:text-is("${value}"),
                [role="rowheader"]:text-is("${value}"),
                [role="columnheader"]:text-is("${value}")`),
    Header: (page: Page, value: string) => page.getByRole('heading', {name: new RegExp(`^${escapeForRegex(value)}(\\s*\\([^)]*\\))?$`)})
      .or(page.locator(`h1:text-is("${value}"),
                    h2:text-is("${value}"),
                    h3:text-is("${value}"),
                    h4:text-is("${value}")`))
      .or(page.locator(`[class*="heading"]:text-is("${value}"), [class*="Heading"]:text-is("${value}")`)),
    Caption: (page: Page, value: string) => page.locator(`
                    caption:text-is("${value}"),
                    .caption:text-is("${value}"),
                    figcaption:text-is("${value}"),
                    .figcaption:text-is("${value}"),
                    span.govuk-caption-l:text-is("${value}"),
                    [aria-label="${value}"]`),
    Checkbox: (page: Page, value: string) => page.getByRole('checkbox', { name: new RegExp(`^${escapeForRegex(value)}$`) })
      .or(page.locator(`label:text-is("${value}") ~ input[type="checkbox"],
                    label:text-is("${value}") + input[type="checkbox"],
                    .checkbox:text-is("${value}") ~ input[type="checkbox"]`)),
    Question: (page: Page, value: string) => page.getByText(value, { exact: true })
      .or(page.getByRole('group', { name: new RegExp(`^${escapeForRegex(value)}$`) }))
      .or(page.locator(`legend:text-is("${value}"),
                    span:text-is("${value}"),
                    label:text-is("${value}") ~ input[type="radio"],
                    legend:text-is("${value}") ~ input[type="radio"],
                    .question:text-is("${value}") ~ input[type="radio"]`)),
    RadioOption: (page: Page, value: string) => page.getByRole('radio', { name: new RegExp(`^${escapeForRegex(value)}$`) })
      .or(page.locator(`label:text-is("${value}") ~ input[type="radio"],
                    label:text-is("${value}") + input[type="radio"],
                    .radio-option:text-is("${value}") ~ input[type="radio"]`)),
    SelectLabel: (page: Page, value: string) => page.locator(`
                    label:text-is("${value}") ~ select,
                    .select:text-is("${value}") ~ select`),
    SelectOption: (page: Page, value: string) => page.locator(`
                    option:text-is("${value}"),
                    select option:text-is("${value}")`),
    HintText: (page: Page, value: string) => page.locator(`
                    .hint:text-is("${value}"),
                    span:text-is("${value}")`),
    TextLabel: (page: Page, value: string) => page.locator(`
                    label:text-is("${value}"),
                    .label:text-is("${value}"),
                    span:text-is("${value}"),
                    div:text-is("${value}")`),
    Paragraph: (page: Page, value: string) => page.getByText(value, {exact: true})
      .or(page.getByText(exactTextWithOptionalWhitespaceRegex(value)))
      .or(page.locator(`p:text-is("${value}"),
                     .paragraph:text-is("${value}"),
                     li:text-is("${value}"),
                     markdown:text-is("${value}"),
                    .content:text-is("${value}"),
                    .body:text-is("${value}"),
                    .govuk-body:text-is("${value}"),
                    .govuk-list:text-is("${value}"),
                    span:text-is("${value}"),
                    dl > dt:text-is("${value}"),
                    strong:text-is("${value}")`)),
    Text: (page: Page, value: string) => page.locator(`:text-is("${value}")`),
    Tab: (page: Page, value: string) => page.getByRole('tab', {name: new RegExp(`^${escapeForRegex(value)}$`)})
      .or(page.locator(`[role="tab"]:text-is("${value}")`))
      .or(page.locator('[role="tab"]').filter({has: page.locator(`:text-is("${value}")`)})),
  };

  async validate(page: Page, validation: string, fieldName?: string, data?: any): Promise<void> {
    await this.validateCurrentPage(page);
  }

  async validateCurrentPage(page: Page): Promise<void> {
    await page.waitForLoadState('load');
    // Short wait for network to settle so hydrated/dynamically rendered content is present.
    // Capped + non-fatal so slow trackers don't block the run.
    await page.waitForLoadState('networkidle', { timeout: 3000 }).catch(() => {});
    await page.locator(':has-text("Translation in progress")').first()
      .waitFor({ state: 'hidden', timeout: 5000 }).catch(() => {});
    const pageUrl = page.url();

    if (PageContentValidation.isCYAPage(pageUrl)) {
      await cyaValidation.validateCYAPage(page);
      return;
    }

    // pcs-frontend Check your answers pages: validate the captured answers, then the page content as usual.
    if (PageContentValidation.isFrontendCYAPage(pageUrl)) {
      await cyaValidation.validateCYAPage(page);
    }

    const pageData = await this.getPageData(page, test.info().title);

    if (!pageData) return;

    await this.waitForPageToRender(page, pageData);

    const pageResults: ValidationResult[] = await Promise.all(
      Object.entries(pageData)
        .filter(([key, value]) =>
          !/Input|Hidden|Dynamic|errorValidation|ErrorMessageHeader|NewTab/.test(key) &&
          typeof value === 'string' && value.trim() !== '')
        .map(async ([key, value]) => ({
          element: key,
          expected: value as string,
          status: (await this.isElementVisible(page, value as string, this.getElementType(key)))
            ? 'pass' as const
            : 'fail' as const,
        }))
    );

    PageContentValidation.validationResults.set(pageUrl, pageResults);
  }

  private static readonly FRONTEND_CYA_PATHS = ['/record-warrant-return/check-your-answers'];

  private static isFrontendCYAPage(url: string): boolean {
    let pathname: string;
    try {
      pathname = new URL(url).pathname;
    } catch {
      pathname = url;
    }
    return PageContentValidation.FRONTEND_CYA_PATHS.some(path => pathname.replace(/\/$/, '').endsWith(path));
  }

  private static isCYAPage(url: string): boolean {
    try {
      const urlObj = new URL(url);
      const segments = urlObj.pathname.split('/').filter(Boolean);
      const lastSegment = segments[segments.length - 1];
      return lastSegment === 'submit';
    } catch {
      const segments = url.split('/').filter(Boolean);
      const lastSegment = segments[segments.length - 1];
      return lastSegment === 'submit';
    }
  }

  private async getPageData(page: Page,testTitle: string): Promise<any> {
    const urlSegment = this.getUrlSegment(page.url());
    const fileName = await this.getFileName(urlSegment, page);

    if (!fileName) {
      PageContentValidation.missingDataFiles.add(urlSegment);
      return null;
    }

    PageContentValidation.pageToFileNameMap.set(page.url(), fileName);

    const pageData = await this.loadPageDataFile(fileName, page, testTitle);
    if (!pageData) {
      PageContentValidation.missingDataFiles.add(fileName);
    }
    return pageData;
  }

  private getUrlSegment(url: string): string {
    try {
      const urlObj = new URL(url);
      const segments = urlObj.pathname.split('/').filter(Boolean);
      const lastSegment = segments.at(-1);
      // pcs-frontend events reuse page names (check-your-answers, confirmed), so key those pages by event path too.
      const frontendEventPaths = ['record-warrant-return', 'schedule-eviction'];
      if (lastSegment === 'confirm' || frontendEventPaths.includes(segments.at(-2) ?? '')) {
        return segments.slice(-2).join('/');
      }
      return lastSegment || 'home';
    } catch {
      const segments = url.split('/').filter(Boolean);
      return segments[segments.length - 1] || 'home';
    }
  }

  private async getFileName(urlSegment: string, page: Page): Promise<string | null> {
    try {
      let mappingPath;
      if(page.url().includes("enforceTheOrder")){
        mappingPath = path.join(__dirname, '../../../data/page-data-figma/page-data-enforcement-figma/urlToFileMappingEnforcement.ts');
      }
      else if(page.url().includes("makeAnApplication")){
        mappingPath = path.join(__dirname, '../../../data/page-data-figma/page-data-genApps-figma/urlToFileMappingGenApps.ts');
      }
      else if(page.url().includes("claimantMakeAnApplication")){
        mappingPath = path.join(__dirname, '../../../data/page-data-figma/page-data-genApps-claimant-figma/urlToFileMappingGenAppsClaimant.ts');
      }
      else if(page.url().includes("legalRepDocumentUpload")){
        mappingPath = path.join(__dirname, '../../../data/page-data-figma/page-data-legalRepresentative/urlToFileMappingLegalRep.ts');
      }
      else if(page.url().includes("make-order")){
        mappingPath = path.join(__dirname, '../../../data/page-data-figma/page-data-judicialOrders-figma/urlToFileMappingJudicialOrders.ts');
      }
      else if(
      ["amendDocuments", "changeCaseState", "addCaseReviewDate", "enterGenApp", "caseworkerUploadDocuments", "manageHearing", "manageParties", "addJudicialNote", "enterBreathingSpace", "decideEnforcement", "record-warrant-return", "schedule-eviction", "sendReplyMessage"].some(str =>
        page.url().includes(str)
      )) {
        mappingPath = path.join(__dirname, '../../../data/page-data-figma/page-data-caseManagement-figma/urlToFileMappingCM.ts');
      }
      else if(page.url().includes("legalRepresentative")) {
        mappingPath = path.join(__dirname, '../../../data/page-data-figma/page-data-legalRepresentative-figma/urlToFileMappingLegalRepresentative.ts');
      }
      else{
        mappingPath = path.join(__dirname, '../../../data/page-data-figma/urlToFileMapping.ts');
      }
      if (!fs.existsSync(mappingPath)) return null;
      const mappingContent = fs.readFileSync(mappingPath, 'utf8');
      const match = mappingContent.match(/export default\s*({[\s\S]*?});/);
      if (!match) return null;
      const objectString = match[1].replace(/\s+/g, ' ').replace(/,\s*}/g, '}');
      const mapping = eval(`(${objectString})`);

      if (/^\d+$/.test(urlSegment)) {
        const headerText = await this.getHeaderText(page);
        if (headerText && mapping[headerText]) {
          PageContentValidation.pageToHeaderTextMap.set(page.url(), headerText);
          return mapping[headerText];
        }
        return null;
      }

      return mapping[urlSegment] || null;
    } catch {
      return null;
    }
  }

  private async getHeaderText(page: Page): Promise<string | null> {
    try {
      // This resolves which page-data file to validate against; losing the race validates nothing.
      await page
        .locator('h1, h2')
        .first()
        .waitFor({ state: 'visible', timeout: PAGE_RENDER_TIMEOUT })
        .catch(() => undefined);

      // textContent() with no timeout inherits the 40s actionTimeout and waits for an element that
      // may not exist, so a page with no h1 pays it in full. The wait above has already given the
      // page PAGE_RENDER_TIMEOUT to render a heading, so a count of 0 now means absent rather than
      // late, and reading is bounded to the same budget.
      for (const selector of ['h1', 'h2']) {
        const locator = page.locator(selector).first();
        if ((await locator.count()) === 0) {
          continue;
        }
        const text = await locator
          .textContent({ timeout: PAGE_RENDER_TIMEOUT })
          .catch(() => null);
        if (text && text.trim() !== '') {
          return text.trim();
        }
      }

      return null;
    } catch {
      return null;
    }
  }

  private async loadPageDataFile(fileName: string, page: Page, testTitle = ''): Promise<any> {
    const isWelsh = process.env.RUN_E2E_IN_WELSH === 'true';
    const isEnforcement = testTitle.includes('@enforcement');
    const suffix = isWelsh ? 'page.data.cy.ts' : 'page.data.ts';
    const cyBaseDir = isEnforcement
      ? path.join(__dirname, '../../../data/page-data-cy/page-data-enforcement-cy')
      : path.join(__dirname, '../../../data/page-data-cy');

    let filePath;
    if (isWelsh) {
      filePath = path.join(cyBaseDir, `${fileName}.${suffix}`);
    } else if (page.url().includes("enforceTheOrder")) {
      filePath = path.join(__dirname, '../../../data/page-data-figma/page-data-enforcement-figma', `${fileName}.${suffix}`);
    } else if (page.url().includes("makeAnApplication")) {
      filePath = path.join(__dirname, '../../../data/page-data-figma/page-data-genApps-figma', `${fileName}.${suffix}`);
    }else if (page.url().includes("claimantMakeAnApplication")) {
      filePath = path.join(__dirname, '../../../data/page-data-figma/page-data-genApps-claimant-figma', `${fileName}.page.data.ts`);
    } else if (page.url().includes("legalRepDocumentUpload")) {
      filePath = path.join(__dirname, '../../../data/page-data-figma/page-data-legalRepresentative', `${fileName}.page.data.ts`);
      filePath = path.join(__dirname, '../../../data/page-data-figma/page-data-genApps-claimant-figma', `${fileName}.${suffix}`);
    } else if (page.url().includes("legalRepDocumentUpload")  || page.url().includes("deleteDraftResponse")) {
      filePath = path.join(__dirname, '../../../data/page-data-figma/page-data-legalRepresentative', `${fileName}.${suffix}`);
    }
    else if (page.url().includes("globalSearch")) {
      filePath = path.join(__dirname, '../../../data/page-data-figma/page-data-common-component', `${fileName}.${suffix}`);
    }
    else if (
      ["amendDocuments", "changeCaseState", "addCaseReviewDate", "enterGenApp", "caseworkerUploadDocuments", "manageHearing", "manageParties", "addJudicialNote", "enterBreathingSpace", "decideEnforcement", "record-warrant-return", "schedule-eviction", "sendReplyMessage"].some(str =>
        page.url().includes(str)
      )) {
      filePath = path.join(__dirname, '../../../data/page-data-figma/page-data-caseManagement-figma', `${fileName}.${suffix}`);
    }
    else {
      filePath = path.join(__dirname, '../../../data/page-data-figma', `${fileName}.${suffix}`);
    }
    if (!fs.existsSync(filePath)) return null;
    try {
      delete require.cache[require.resolve(filePath)];
      const module = require(filePath);
      const pageData = module.default || module[fileName] || module[Object.keys(module)[0]]
      return typeof pageData === 'function' ? pageData(testTitle) : pageData;
    } catch {
      return null;
    }
  }

  /**
   * Waits for the page's own heading before probing its elements: `isVisible` does not poll, so
   * the probes would race the render. One wait covers every element on the page.
   */
  private async waitForPageToRender(page: Page, pageData: Record<string, unknown>): Promise<void> {
    const heading = pageData.mainHeader;
    if (typeof heading !== 'string' || heading.trim() === '') {
      return;
    }
    await page
      .getByRole('heading', { name: exactTextWithOptionalWhitespaceRegex(heading) })
      .first()
      .waitFor({ state: 'visible', timeout: PAGE_RENDER_TIMEOUT })
      .catch(() => undefined);
  }

  private async isElementVisible(page: Page, expectedValue: string, elementType: string): Promise<boolean> {
    const pattern = this.locatorPatterns[elementType as keyof typeof this.locatorPatterns];
    if (!pattern) return false;
    try {
      const locator = pattern(page, expectedValue);
      const firstVisible = locator.filter({ visible: true }).first();
      return await firstVisible.isVisible();
    } catch {
      return false;
    }
  }

  private getElementType(key: string): string {
    for (const type of ELEMENT_TYPES) {
      if (key.includes(type)) return type;
    }
    return 'Text';
  }

  static finaliseTest(): void {
    PageContentValidation.testCounter++;

    if (this.validationExecuted && this.validationResults.size === 0 && this.missingDataFiles.size === 0) {
      // CYAStore is a process-wide singleton with a sticky failure flag, so clear it even when
      // there is no page-content state to report.
      const cyaFailed = cyaValidation.hasValidationFailed();
      CYAStore.getInstance().clearAll();
      if (cyaFailed) {
        throw new Error('CYA page validation failed');
      }
      return;
    }

    this.validationExecuted = true;

    const failedPages = new Map<string, Map<string, string[]>>();
    const passedPages = new Set<string>();
    const validatedPages = new Set<string>();

    for (const [pageUrl, results] of Array.from(this.validationResults.entries())) {
      if (this.isCYAPage(pageUrl)) continue;

      const pageName = this.getPageNameForLogging(pageUrl);
      validatedPages.add(pageName);

      const failedResults = results.filter(r => r.status === 'fail');

      if (failedResults.length === 0) {
        passedPages.add(pageName);
        continue;
      }

      const pageFailuresByType = new Map<string, string[]>();
      for (const result of failedResults) {
        const elementType = this.getElementType(result.element);
        const elements = pageFailuresByType.get(elementType) || [];
        pageFailuresByType.set(elementType, [...elements, result.expected]);
      }
      failedPages.set(pageName, pageFailuresByType);
    }

    const totalValidated = validatedPages.size;
    const passedCount = passedPages.size;
    const failedCount = failedPages.size;
    const missingFilesCount = this.missingDataFiles.size;

    console.log(`\n📊 PAGE CONTENT VALIDATION SUMMARY (Test #${this.testCounter}):`);
    console.log(`   Total regular pages validated: ${totalValidated}`);
    console.log(`   Number of pages passed: ${passedCount}`);
    console.log(`   Number of pages failed: ${failedCount}`);
    console.log(`   Missing data files: ${missingFilesCount}`);

    if (passedCount > 0) console.log(`   Passed pages: ${Array.from(passedPages).join(', ') || 'None'}`);
    if (failedCount > 0) console.log(`   Failed pages: ${Array.from(failedPages.keys()).join(', ') || 'None'}`);
    if (missingFilesCount > 0) console.log(`   Page files not found: ${Array.from(this.missingDataFiles).join(', ') || 'None'}`);

    let shouldThrowError = false;
    let errorMessages: string[] = [];

    if (failedPages.size > 0) {
      shouldThrowError = true;
      console.log(`\n❌ VALIDATION FAILED:\n`);
      for (const [pageName, pageFailures] of failedPages) {
        console.log(`   Page: ${pageName}`);
        let pageFailureCount = 0;
        for (const [elementType, elements] of pageFailures) {
          pageFailureCount += elements.length;
          console.log(`     ${elementType} elements (${elements.length}):`);
          elements.forEach(element => console.log(`       - ${element}`));
        }
        console.log(`     Total missing on this page: ${pageFailureCount}\n`);
      }
      errorMessages.push(`Page content validation failed: ${failedPages.size} pages have missing elements`);
    }

    const cyaFailed = cyaValidation.hasValidationFailed();
    if (cyaFailed) {
      shouldThrowError = true;
      errorMessages.push(`CYA page validation failed`);
    }

    if (totalValidated > 0 && failedPages.size === 0 && !cyaFailed) {
      console.log(`\n✅ VALIDATION PASSED: All intended pages validated successfully!`);
    } else if (missingFilesCount > 0 && totalValidated === 0) {
      console.log(`\n⚠️  NO VALIDATION: Missing data files for all pages`);
    }

    this.clearValidationResults();
    CYAStore.getInstance().clearAll();

    if (shouldThrowError) {
      throw new Error(errorMessages.join(' | '));
    }
  }

  private static getPageNameForLogging(url: string): string {
    const headerText = this.pageToHeaderTextMap.get(url);
    if (headerText) {
      return headerText.replace(/\s+/g, '');
    }

    const segments = url.split('/').filter(Boolean);
    const segment = segments[segments.length - 1] || 'home';

    try {
      let mappingPath;
      if(url.includes("enforceTheOrder")){
        mappingPath = path.join(__dirname, '../../../data/page-data-figma/page-data-enforcement-figma/urlToFileMappingEnforcement.ts');
      } else if(url.includes("makeAnApplication")){
        mappingPath = path.join(__dirname, '../../../data/page-data-figma/page-data-genApps-figma/urlToFileMappingGenApps.ts');
      } else if(url.includes("claimantMakeAnApplication")) {
        mappingPath = path.join(__dirname, '../../../data/page-data-figma/page-data-genApps-claimant-figma/urlToFileMappingGenAppsClaimant.ts');
      } else if(url.includes("make-order")) {
        mappingPath = path.join(__dirname, '../../../data/page-data-figma/page-data-judicialOrders/urlToFileMappingJudicialOrders.ts');
      } else if (
        ["amendDocuments", "changeCaseState", "addCaseReviewDate", "enterGenApp", "caseworkerUploadDocuments", "manageHearing", "manageParties", "addJudicialNote", "enterBreathingSpace", "decideEnforcement", "record-warrant-return", "schedule-eviction", "sendReplyMessage"].some(str =>
          url.includes(str)
        )) {
        mappingPath = path.join(__dirname, '../../../data/page-data-figma/page-data-caseManagement-figma/urlToFileMappingCM.ts');
      }
      else if (url.includes("legalRepDocumentUpload")) {
        mappingPath = path.join(__dirname, '../../../data/page-data-figma/page-data-legalRepresentative/urlToFileMappingLegalRep.ts');
      }
      else {
        mappingPath = path.join(__dirname, '../../../data/page-data-figma/urlToFileMapping.ts');
      }
      if (!fs.existsSync(mappingPath)) return segment;
      const mappingContent = fs.readFileSync(mappingPath, 'utf8');
      const match = mappingContent.match(/export default\s*({[\s\S]*?});/);
      if (!match) return segment;
      const objectString = match[1].replace(/\s+/g, ' ').replace(/,\s*}/g, '}');
      const mapping = eval(`(${objectString})`);
      return mapping[segment] || segment;
    } catch {
      return segment;
    }
  }

  private static getElementType(key: string): string {
    for (const type of ELEMENT_TYPES) {
      if (key.includes(type)) return type;
    }
    return 'Text';
  }

  static getValidationResults() {
    return this.validationResults;
  }

  static clearValidationResults(): void {
    this.validationResults.clear();
    this.missingDataFiles.clear();
    this.pageToFileNameMap.clear();
    this.pageToHeaderTextMap.clear();
    this.validationExecuted = false;
  }
}
