/**
 * Escapes special regex characters in a string so it can be used safely in RegExp.
 */
export function escapeForRegex(s: string): string {
  return s.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
}

/**
 * Matches `text` the way toHaveText does: outer whitespace ignored, inner runs collapsed. `text`
 * is trimmed because page data can carry a trailing space that would become a mandatory literal.
 */
export function exactTextWithOptionalWhitespaceRegex(text: string): RegExp {
  const collapsed = text.trim().split(/\s+/).map(escapeForRegex).join('\\s+');
  return new RegExp('^\\s*' + collapsed + '\\s*$');
}

export function generateRandomString(length: string | number): string {
  if (typeof length !== 'number' || !Number.isInteger(length) || length <= 0) {
    return '';
  }
  const chars = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789';
  return Array.from({ length }, () => chars[Math.floor(Math.random() * chars.length)]).join('');
}

export function stringToCamelCase(input: string): string {
  return input
    .toLowerCase()
    .replace(/[^a-z0-9\s]/gi, '')
    .split(/\s+/)
    .map((word, index) => (index === 0 ? word : word.charAt(0).toUpperCase() + word.slice(1)))
    .join('');

}
/**
 * Returns a formatted British standard time
 */
export function getCurrentBSTTime(now: Date = new Date()): string {

  const day = now.toLocaleString("en-GB", {
    timeZone: "Europe/London",
    day: "numeric",
  });

  const month = new Intl.DateTimeFormat("en-GB", {
    timeZone: "Europe/London",
    month: "long",
  }).format(now).slice(0, 3);

  const year = now.toLocaleString("en-GB", {
    timeZone: "Europe/London",
    year: "numeric",
  });

  const time = now.toLocaleString("en-GB", {
    timeZone: "Europe/London",
    hour: "numeric",
    minute: "2-digit",
    second: "2-digit",
    hour12: true,
  });

  const currentTime = `${day} ${month} ${year}, ${time}`.replace(/am|pm/i,match => match.toUpperCase());

  return currentTime;
}

/**
 * Returns every BST time (to the minute, e.g. "9 Dec 2026, 4:35 PM") between start and end inclusive.
 * Useful for asserting UI timestamps that may roll over to the next minute during a test.
 */
export function getBSTMinutesBetween(start: Date, end: Date = new Date()): string[] {
  const times: string[] = [];
  const cursor = new Date(start);
  cursor.setSeconds(0, 0);
  while (cursor.getTime() <= end.getTime()) {
    times.push(getCurrentBSTTime(cursor).replace(/(\d{1,2}:\d{2}):\d{2}/, '$1'));
    cursor.setMinutes(cursor.getMinutes() + 1);
  }
  return times;
}

/* convert YYY-MM-DD to DD/MM/YYYY format or DD MONTH YYYY */
export function formatDate(dateStr: string, formatType: string): string {

  let date: Date;

  if (/^\d{2}[/-]\d{2}[/-]\d{4}$/.test(dateStr)) {
    const [day, month, year] = dateStr.split(/[/-]/).map(Number);
    date = new Date(year, month - 1, day);
  } else {
    date = new Date(dateStr);
  };

  let finalDate: string = '';
  if (formatType === 'DD/MM/YYYY') {
    finalDate = date.toLocaleDateString("en-GB");
  } else if (formatType === 'DD/MONTH/YYYY') {
    const day = date.getDate();
    const month = date.toLocaleString("en-GB", { month: "long" });
    const year = date.getFullYear();
    finalDate = `${day} ${month} ${year}`;
  } else if (formatType === 'DD/MON/YYYY') {
    const day = date.getDate();
    const month = date.toLocaleString('en-GB', { month: 'long' }).slice(0, 3);
    const year = date.getFullYear();
    finalDate = `${day} ${month} ${year}`;
  }
  return finalDate;
}

/* convert string for ex RENT_ARREARS to Rent arrears */
export function formatText(input: string): string {
  return input
    .toLowerCase()
    .replace(/_/g, " ")
    .replace(/^\w/, c => c.toUpperCase());
}

/* covert string 100000 to £1000 */
export function formatCurrency(value: string): string {
  const numberValue = Number(value) / 100;
  return `£${numberValue}`;
}

/* convert EXAMPLE to Example */
export function formatWord(input: string): string {
  return input.charAt(0).toUpperCase() + input.slice(1).toLowerCase();
}

/* convert date and time 2025-12-11T14:20:59 to 11/12/2025, 2:20:59PM */
export function formatDateTime(dateStr: string): string {
  const date = new Date(dateStr);

  const day = String(date.getDate()).padStart(2, '0');
  const month = String(date.getMonth() + 1).padStart(2, '0');
  const year = date.getFullYear();

  let hours = date.getHours();
  const minutes = String(date.getMinutes()).padStart(2, '0');
  const seconds = String(date.getSeconds()).padStart(2, '0');

  const ampm = hours >= 12 ? 'PM' : 'AM';

  hours = hours % 12;
  hours = hours === 0 ? 12 : hours; // convert 0 → 12

  return `${day}/${month}/${year}, ${hours}:${minutes}:${seconds}${ampm}`;
}

/* covert 2026-06-03T16:31:23.063194 to 3 June 2026, 5:31:23PM */
export function formatDateTimeBST(dataTime: string): string {
  const date = new Date(`${dataTime}Z`);

  return new Intl.DateTimeFormat('en-GB', {
    timeZone: 'Europe/London',
    day: 'numeric',
    month: 'long',
    year: 'numeric',
    hour: 'numeric',
    minute: '2-digit',
    second: '2-digit',
    hour12: true
  })
    .format(date)
    .replace(' at ', ', ')
    .replace(' am', 'AM')
    .replace(' pm', 'PM');
}

export function formatDateTimeNonBST(dataTime: string): string {
  const date = new Date(dataTime);

  return new Intl.DateTimeFormat('en-GB', {
    day: 'numeric',
    month: 'long',
    year: 'numeric',
    hour: 'numeric',
    minute: '2-digit',
    second: '2-digit',
    hour12: true
  })
    .format(date)
    .replace(' at ', ', ')
    .replace(' am', 'AM')
    .replace(' pm', 'PM');
}

export const getFormattedDate = (date = new Date()): string =>
  new Intl.DateTimeFormat('en-GB', {
    weekday: 'long',
    day: 'numeric',
    month: 'long',
    year: 'numeric',
  })
    .format(date)
    .replace(',', '');

/* Formats a numeric case number by inserting a hyphen after every 4 digits.
Example: "1781518470935861" -> "1781-5184-7093-5861"
*/
export function formatTheCaseNumber(caseNumber: string): string {
  return caseNumber.replace(/(\d{4})(?=\d)/g, '$1-');
}

/* format document name for eg "rentStatement.pdf" to rentStatement - Claimant 1.pdf */
export function formatUploadDocName(docName: string): string {
  const fileExtension = docName.lastIndexOf('.');
  const newFilename =
    fileExtension !== -1
      ? `${docName.substring(0, fileExtension)} - Claimant 1${docName.substring(fileExtension)}`
      : `${docName} - Claimant 1`;

  return newFilename;
}

/* convert string for ex RENT_ARREARS to Rent Arrears */
export function formatCaseStateText(input: string): string {
  return input
    .toLowerCase()
    .replace(/_/g, " ")
    .replace(/\b\w/g, c => c.toUpperCase());
}

export function randomPostcode()
{
  const postcodes = ['M1 1AE', 'B1 1AA', 'CF10 1EP'];
  return postcodes[Math.floor(Math.random() * postcodes.length)];
}

export const getCurrentDate = (
  daysToAdd = 0,
  date = new Date(),
): string =>
  new Intl.DateTimeFormat('en-GB', {
    day: 'numeric',
    month: 'long',
    year: 'numeric',
  }).format(
    new Date(date.getTime() + daysToAdd * 24 * 60 * 60 * 1000),
  );

/** Today in UK time as DD/MM/YY, the format of the case list date filters. */
export const getCurrentShortDate = (date = new Date()): string =>
  new Intl.DateTimeFormat('en-GB', {
    day: '2-digit',
    month: '2-digit',
    year: '2-digit',
    timeZone: 'Europe/London',
  }).format(date);

// England and Wales bank holidays (yyyy-mm-dd), the same GOV.UK source the backend's BankHolidays uses.
// Fetched once per worker.
let bankHolidaysCache: Promise<Set<string>> | undefined;
const getEnglandAndWalesBankHolidays = (): Promise<Set<string>> =>
  (bankHolidaysCache ??= fetch('https://www.gov.uk/bank-holidays.json')
    .then(res => {
      if (!res.ok) throw new Error(`HTTP ${res.status}`);
      return res.json();
    })
    .then((json: any) => new Set<string>(json['england-and-wales'].events.map((e: { date: string }) => e.date)))
    .catch(err => {
      console.warn(`⚠️ Could not load bank holidays, only weekends will be skipped: ${err}`);
      return new Set<string>();
    }));

const toIsoDate = (d: Date): string =>
  `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;

/**
 * Today plus daysToAdd calendar days, moved forward to the next working day if it falls on
 * a weekend or an England and Wales bank holiday. Formatted like getCurrentDate (e.g. "9 December 2026").
 */
export const getWorkingDate = async (daysToAdd = 0, date = new Date()): Promise<string> => {
  const holidays = await getEnglandAndWalesBankHolidays();
  const target = new Date(date.getFullYear(), date.getMonth(), date.getDate() + daysToAdd);
  while (target.getDay() === 0 || target.getDay() === 6 || holidays.has(toIsoDate(target))) {
    target.setDate(target.getDate() + 1);
  }
  return getCurrentDate(0, target);
};

  export const normText = (s: string): string =>
  s.replace(/ /g, ' ').replace(/[‘’]/g, "'").replace(/\s+/g, ' ').trim();

export const escapeRe = (s: string): string => s.replace(/[.*+?^${}()|[\]\\]/g, '\\$&');