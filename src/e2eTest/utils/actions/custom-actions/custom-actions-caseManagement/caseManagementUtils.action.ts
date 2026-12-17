import { Page } from '@playwright/test';
export type actionData = string | number | boolean | object | string[] | object[];
export type actionRecord = Record<string, actionData>;
export type actionTuple = [string, actionData | actionRecord] | [string, actionData | actionRecord, actionData | actionRecord];

export class CaseManagementCommonUtils {

  public static async generateMoreThanMaxString(page: Page, label: string, input: string | number): Promise<string> {

    let length: number;

    if (input === 'MAXPLUS') {
      const hintText = await page
        .locator(`//span[text()="${label}"]/ancestor::div[contains(@class,'form-group')]//span[contains(@class,'form-hint')]`)
        .innerText();

      const limit = CaseManagementCommonUtils.retrieveLengthFromString(hintText);
      if (limit === 0) return '';

      length = limit + 1;

    } else if (typeof input === 'number') {
      length = input + 1;

    } else {
      return '';
    }

    const chars = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789';
    let finalString = '';
    for (let i = 0; i < length; i++) {
      finalString += chars.charAt(Math.floor(Math.random() * chars.length));
    }
    return finalString;
  }

  public static retrieveLengthFromString(input: string): number {
    const getCharCount = input.split('You can enter').map(str => str.trim()).filter(str => str.length > 0);
    const charLimitInfo = getCharCount[getCharCount.length - 1].match(/[-+]?(?:\d{1,3}(?:,\d{3})+|\d+)(?:\.\d+)?/);
    const amount = charLimitInfo ? Number(charLimitInfo[0].replace(/,/g, "")) : 0;
    return Number(amount.toFixed(2));
  }

  public static getRandomDate(type: string, format?: string): string {
    const formatDate = (date: Date): string => {
      const day = String(date.getDate()).padStart(2, '0');
      const month = String(date.getMonth() + 1).padStart(2, '0');
      const year = date.getFullYear();

      if (format) {
        const hours = String(date.getHours()).padStart(2, '0');
        const minutes = String(date.getMinutes()).padStart(2, '0');
        const seconds = String(date.getSeconds()).padStart(2, '0');

        return `${day}/${month}/${year}/${hours}/${minutes}/${seconds}`;
      }

      return `${day}/${month}/${year}`;
    };

    if (type === 'invalid') {
      return format
        ? '32/13/9999/25/61/61'
        : '32/13/9999';
    }

    const today = new Date();

    if (type === 'present') {
      return formatDate(today);
    }

    let minDate: Date;
    let maxDate: Date;

    if (type === 'future' || type === 'validFuture') {
      minDate = today;
      maxDate = new Date(
        today.getFullYear() + 10,
        today.getMonth(),
        today.getDate()
      );
    } else {
      minDate = new Date(
        today.getFullYear() - 10,
        today.getMonth(),
        today.getDate()
      );
      maxDate = today;
    }

    const randomTime =
      minDate.getTime() +
      Math.random() * (maxDate.getTime() - minDate.getTime());

    const randomDate = new Date(randomTime);

    return formatDate(randomDate);
  }

  /**
   * Yesterday at 10:30 as DD/MM/YYYY/HH/mm (the Record warrant return date-time fields), so a warrant return
   * outcome is in the past but after the warrant was issued.
   */
  public static getPastOutcomeDateTime(): string {
    const yesterday = new Date(Date.now() - 24 * 60 * 60 * 1000);
    return `${yesterday.getDate()}/${yesterday.getMonth() + 1}/${yesterday.getFullYear()}/10/30`;
  }

  /**
   * DD/MM/YYYY/HH/mm as pcs-frontend's formatDateTime shows it on Check your answers ('d MMM yyyy, h:mm a', en-US),
   * e.g. 13/12/2026/10/30 -> "13 Dec 2026, 10:30 AM".
   */
  public static formatOutcomeDateTimeForDisplay(dateTime: string): string {
    const [day, month, year, hour, minute] = dateTime.split('/').map(Number);
    const monthName = new Date(year, month - 1, day).toLocaleString('en-US', { month: 'short' });
    const hour12 = hour % 12 === 0 ? 12 : hour % 12;
    return `${day} ${monthName} ${year}, ${hour12}:${String(minute).padStart(2, '0')} ${hour < 12 ? 'AM' : 'PM'}`;
  }

  public static getRandomElementForAnArray<T>(arr: T[]): T | undefined {

    if (arr.length === 0) return undefined;
    const index = Math.floor(Math.random() * arr.length);
    return arr[index];

  }

  public static formatPayLoadData(input: string): string {

    let formattedOutput = "";
    const splitInput = input.toLowerCase().split("_");
    formattedOutput = splitInput
      .map((str, i) => (i === 0 ? str.charAt(0).toUpperCase() + str.slice(1) : str))
      .join(" ");
    return formattedOutput;

  }

  public static generateRandomString(length: string | number): string {
    if (typeof length !== 'number' || !Number.isInteger(length) || length <= 0) {
      return '';
    }
    const chars = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789';
    return Array.from({ length }, () => chars[Math.floor(Math.random() * chars.length)]).join('');
  }

  public static getRandomNumberAsString(min: number, max: number): string {
    return (Math.floor(Math.random() * (max - min + 1)) + min).toString();
  }

  public static getGenApplicationType(length: number, app?: string): string[] {
    const today = new Date().toLocaleDateString('en-GB', {
      day: 'numeric',
      month: 'long',
      year: 'numeric'
    });

    if(app && app === 'CC'){
      return Array.from(
      { length: length },
      (_, index) =>
        `Counter Claim CC${index + 1} - submitted ${today}`
    );
    }

    return Array.from(
      { length: length },
      (_, index) =>
        `General Application GA${index + 1} - submitted ${today}`
    );
  }

  public static renameDocument(fileName: string, fileDate?: string, app?: string, party?: string): string {
    const extension = fileName.match(/\.[^.]+$/)?.[0] ?? '';
    //const baseName = fileName.replace(/\.[^.]+$/, '').replace(/\s*-\s*(Claimant|Defendant)\s+\d+/i, '').replace(/\s+CC\d+/i, '');
    const baseName = fileName.replace(/\.[^.]+$/, '');
    const appNumber = app?.match(/\b(?:GA|CC)\d+\b|\b(?:Claimant|Defendant)\s+\d+\b/i)?.[0] ?? '';
    const formattedDate = fileDate ? (() => {
      const [day, month, year] = fileDate.split('/');
      return `${day.padStart(2, '0')}${month.padStart(2, '0')}${year}`;
    })() : '';
    const parts = [baseName];

    if (formattedDate) {
      parts.push(formattedDate);
    }

    if (appNumber) {
      parts.push(appNumber);
    }

    if (party) {
      parts.push(/^(GA|CC)\d*/i.test(party)
        ? party
        : `- ${party}`)
    }
    return `${parts.join(' ')}${extension}`;
  }

  /* returns notice documents based on party count and the sequence */
  public static getHearingNoticeFileDetails(party: string, partyCount: number, sequence: number): string[] {
    const today = new Date()
      .toLocaleString('en-GB', {
        day: '2-digit',
        month: 'short',
        year: 'numeric',
        hour: '2-digit',
        minute: '2-digit',
        hour12: false,
      })
      .replace(',', '');
      
    return Array.from(
      { length: partyCount },
      (_, index) =>
        `Notice of hearing ${sequence} - ${party} ${index + 1}.pdf ${today}`
    );
  }
  
  public static getAllGenApplicationFiles(length: number, fileName: string, party?: string): string[] {  

    const extension = fileName.match(/\.[^.]+$/)?.[0] ?? '.pdf';
    const baseName = fileName.replace(/\.[^.]+$/, '');

    return Array.from(
      { length: length },
      (_, index) =>
        `${baseName} GA${index + 1} - ${party} ${index + 1}${extension}`
    );
  }

  /**
   * An eviction date and time minutesFromNow from now, in UK time (the zone pcs-frontend reads the answers in),
   * with the values to type into the Day, Month, Year, Hour and Minute fields and the two ways the journey shows it:
   * on Check your answers (e.g. "25 Jun 2027, 4:20:00 PM") and on the confirmation (e.g. "Friday 25 June 2027 at 16:20pm").
   */
  public static getScheduledEvictionDateTime(minutesFromNow: number): {
    day: string; month: string; year: string; hour: string; minute: string; cyaDisplay: string; confirmationDisplay: string;
  } {
    const date = new Date(Date.now() + minutesFromNow * 60 * 1000);
    const parts = Object.fromEntries(
      new Intl.DateTimeFormat('en-GB', {
        timeZone: 'Europe/London', weekday: 'long', day: 'numeric', month: 'long', year: 'numeric',
        hour: '2-digit', minute: '2-digit', hourCycle: 'h23',
      }).formatToParts(date).map(part => [part.type, part.value])
    );
    const monthNumber = String(Number(new Intl.DateTimeFormat('en-GB', { timeZone: 'Europe/London', month: 'numeric' }).format(date)));
    const hour24 = Number(parts.hour);
    const hour12 = hour24 % 12 === 0 ? 12 : hour24 % 12;
    const amPm = hour24 < 12 ? 'am' : 'pm';
    return {
      day: String(Number(parts.day)),
      month: monthNumber,
      year: parts.year,
      hour: parts.hour,
      minute: parts.minute,
      cyaDisplay: `${Number(parts.day)} ${parts.month.slice(0, 3)} ${parts.year}, ${hour12}:${parts.minute}:00 ${amPm.toUpperCase()}`,
      confirmationDisplay: `${parts.weekday} ${Number(parts.day)} ${parts.month} ${parts.year} at ${parts.hour}:${parts.minute}${amPm}`,
    };
  }
}
