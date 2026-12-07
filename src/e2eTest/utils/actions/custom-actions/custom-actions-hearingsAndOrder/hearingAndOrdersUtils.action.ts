// Pure helper functions for the Make an order preview validation (no Playwright calls).
import { normText } from '@utils/common/string.utils';
import {
  AdjournmentDetails,
  ExpectedLine,
  LIBERTY_TO_RESTORE,
  ListedForHearingDetails,
  TimeEstimate,
} from './hearingsAndOrder.constants'

/** 18 / 12 / 2026 -> "18 December 2026" */
export const formatOrderDate = (day: string, month: string, year: string): string =>
  new Date(Date.UTC(Number(year), Number(month) - 1, Number(day)))
    .toLocaleDateString('en-GB', { day: 'numeric', month: 'long', year: 'numeric', timeZone: 'UTC' });

/** "09:15" -> "9:15am", "13:45" -> "1:45pm", "11:00" -> "11am", "12:30" -> "12:30pm" */
export const formatHearingTime = (time: string): string => {
  const m = /^(\d{1,2}):(\d{2})$/.exec(time.trim());
  if (!m) return time; // not HH:mm – leave as entered
  const h = Number(m[1]);
  const suffix = h < 12 ? 'am' : 'pm';
  const h12 = h % 12 === 0 ? 12 : h % 12;
  return `${h12}${m[2] === '00' ? '' : `:${m[2]}`}${suffix}`;
};

/** {1,1,12} -> "1 day, 1 hour and 12 minutes" */
export const formatTimeEstimate = (t: TimeEstimate): string => {
  const parts = ([[t.days, 'day'], [t.hours, 'hour'], [t.minutes, 'minute']] as const)
    .map(([v, unit]) => ({ n: Number(v || 0), unit }))
    .filter(p => p.n > 0) // assumption: zero parts are left out
    .map(p => `${p.n} ${p.unit}${p.n === 1 ? '' : 's'}`);
  return parts.length <= 1 ? parts.join('') : `${parts.slice(0, -1).join(', ')} and ${parts[parts.length - 1]}`;
};

/** Builds the numbered-list line for one adjournment block. */
export const adjournmentItem = (subject: 'claim' | 'hearing', d: AdjournmentDetails): string => {
  if (d.generally) {
    return `The ${subject} is adjourned generally ${LIBERTY_TO_RESTORE}.`;
  }
  let text = `The hearing is adjourned to the next available possession list after ${d.listDate}` +
    ` with a time estimate of ${formatTimeEstimate(d.timeEstimate!)}.`;
  if (d.hearingFormat) {
    text += ` The hearing will be ${d.hearingFormat}.`;
  }
  return `${text} Further details of the hearing will be provided by the Court.`;
};

/**
 * Builds the numbered-list line for a "Listed for a hearing" application, e.g.
 * "The First Defendant's application dated 7 December 2026 shall be listed for a hearing on notice to all
 *  parties on the next available possession list after 4 January 2027 with a time estimate of 6 hours and
 *  25 minutes. Further details of the hearing will be provided by the Court."
 * @param application e.g. "First Defendant's application dated 7 December 2026"
 */
export const listedForHearingItem = (application: string, d: ListedForHearingDetails): string => {
  let when: string;
  switch (d.option) {
    case 'Next available possession list after':
      when = `on the next available possession list after ${d.listDate}`;
      break;
    case 'Next available date (non-possession list) after':
      when = `on the next available date (non-possession list) after ${d.listDate}`;
      break;
    default: // 'Specific date'
      when = `on ${d.listDate}${d.hearingTime ? ` at ${formatHearingTime(d.hearingTime)}` : ''}`;
  }
  const notice = d.withoutNotice ? 'without notice to the other parties' : 'on notice to all parties';
  let text = `The ${application} shall be listed for a hearing ${notice} ${when}` +
    ` with a time estimate of ${formatTimeEstimate(d.timeEstimate)}.`;
  if (d.hearingFormat) {
    // TODO: hearing-format wording not yet seen on the preview – confirm.
    text += ` The hearing will be ${d.hearingFormat}.`;
  }
  // A specific date is already fixed, so the preview only adds "Further details…" for the "next available" options.
  return d.option === 'Specific date' ? text : `${text} Further details of the hearing will be provided by the Court.`;
};

export const lineMatches = (actual: string, exp: ExpectedLine): boolean => {
  const a = normText(actual);
  const t = normText(exp.text);
  const base = (exp.match ?? 'exact') === 'exact' ? a === t : a.startsWith(t);
  return base && (!exp.pattern || exp.pattern.test(a));
};

export const describeLine = (exp: ExpectedLine): string =>
  `${exp.match === 'startsWith' ? 'starts with ' : ''}"${exp.text}"${exp.pattern ? ` + ${exp.pattern}` : ''}`;

/** Positional compare. Returns readable errors (empty = pass). */
export const compareOrderLines = (section: string, expected: ExpectedLine[], actual: string[]): string[] => {
  const errors: string[] = [];
  if (expected.length !== actual.length) {
    errors.push(`${section}: expected ${expected.length} lines, found ${actual.length}`);
  }
  for (let i = 0; i < Math.max(expected.length, actual.length); i++) {
    const exp = expected[i];
    const act = actual[i];
    if (!exp) errors.push(`${section} [${i + 1}] unexpected line: "${normText(act)}"`);
    else if (act === undefined) errors.push(`${section} [${i + 1}] missing: ${describeLine(exp)}`);
    else if (!lineMatches(act, exp)) {
      errors.push(`${section} [${i + 1}]\n    Expected: ${describeLine(exp)}\n    Actual:   "${normText(act)}"`);
    }
  }
  return errors;
};
