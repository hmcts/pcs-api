// Pure helper functions for the Make an order preview validation (no Playwright calls).
import { normText } from '@utils/common/string.utils';
import {
  AdjournmentDetails,
  ClaimAdjournmentSelection,
  CostsSelection,
  ExpectedLine,
  LIBERTY_TO_RESTORE,
  ListedForHearingDetails,
  OutrightPossessionSelection,
  SuspendedPossessionSelection,
  TimeEstimate,
} from './hearingsAndOrder.constants'
import { escapeRe } from '@utils/common/string.utils';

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

/**
 * A clause the judge types in the order editor is tracked as an insertion: the editor prefixes it with a visually
 * hidden "Inserted clause." label (next to an undo button) that innerText still reads. Drops that label.
 */
export const withoutInsertedClauseMarker = (line: string): string => line.replace(/^\s*Inserted clause\.\s*/, '');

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

// ---------------------------------------------------------------------------------------------
// Claim Adjournment tab (HDPI-6375): field ids and the order wording the page builds from them.
// ---------------------------------------------------------------------------------------------

/** "Adjournment for further hearing conditions" label -> the value its row posts. */
export const ADJ_WHEN_VALUES: Record<string, 'next-list' | 'next-date' | 'specific'> = {
  'Adjourned to next available possession list after': 'next-list',
  'Adjourned to next available date (non-possession list) after': 'next-date',
  'Adjourned to specific date': 'specific',
};

/** Direction checkbox label -> its key, in the order the page adds them to the order. */
export const ADJ_DIRECTIONS: Record<string, 'defence' | 'counterclaim' | 'claimant-reply'> = {
  'The Defendant must submit a defence': 'defence',
  'The Defendant must submit a defence and any counterclaim': 'counterclaim',
  'The Claimant must submit a defence to the counterclaim and any reply to the defence': 'claimant-reply',
};

/** Id prefix of each date field on the Adjournment tab; the Day/Month/Year inputs are `${prefix}-day` etc. */
export const ADJ_DATE_IDS = {
  hearing: (when: string) => `adj-hearing-date-${ADJ_WHEN_VALUES[when]}`,
  direction: (option: string) => `adj-${ADJ_DIRECTIONS[option]}-date`,
  oneOff: 'adj-gen-oneoff-date',
  regular: 'adj-gen-instalment-date',
  restore: 'adj-gen-restore-date',
};

/** How the order words each "Hearing format" option: "The hearing will be <wording>." ("Not specified" leaves it out) */
export const HEARING_FORMAT_WORDING: Record<string, string | undefined> = {
  'In person': 'in person',
  'Video hearing': 'by video',
  'Telephone': 'by telephone',
  'Not specified': undefined,
};

const DIRECTION_WORDING: Record<string, { party: 'claimant' | 'defendant'; text: string; fees?: boolean }> = {
  defence: { party: 'defendant', text: 'a defence' },
  counterclaim: { party: 'defendant', text: 'a defence and any counterclaim', fees: true },
  'claimant-reply': { party: 'claimant', text: 'a defence to the counterclaim and any reply to the defence' },
};

const PERIODS: Record<string, string> = { Weekly: 'week', Fortnightly: 'fortnight', Monthly: 'month' };

/** "1250" -> "1,250.00", as the order shows amounts. */
export const formatOrderMoney = (amount: string): string =>
  Number(amount.replace(/,/g, '')).toLocaleString('en-GB', { minimumFractionDigits: 2, maximumFractionDigits: 2 });

/** Today plus a number of calendar days (bank holidays and weekends included), as { day, month, year }. */
export const calendarDaysFromToday = (days: number, today = new Date()): { day: string; month: string; year: string } => {
  const d = new Date(today.getFullYear(), today.getMonth(), today.getDate() + days);
  return { day: String(d.getDate()), month: String(d.getMonth() + 1), year: String(d.getFullYear()) };
};

/**
 * The numbered-list lines the order preview shows for the claim's Adjournment tab, worded as pcs-frontend
 * words them (assets/js/make-order/wording/adjournment.ts and listing.ts). Only the claim is adjourned.
 */
export const claimAdjournmentItems = (s: ClaimAdjournmentSelection): ExpectedLine[] => {
  const claimant = 'the Claimant';
  const defendant = s.defendants > 1 ? 'the Defendants' : 'the Defendant';
  const makes = s.defendants > 1 ? 'make' : 'makes';
  const cap = (t: string) => t.charAt(0).toUpperCase() + t.slice(1);
  const input = s.input;
  const lines: ExpectedLine[] = [];
  // What is adjourned, as the page words it: the claim unless the judge ticked otherwise
  const chosen = (s.subjects ?? []).filter(x => x === 'claim' || x === 'counterclaim');
  const subject = chosen.length ? chosen.map(x => `the ${x}`).join(' and ') : 'the claim';
  const is = chosen.length > 1 ? 'are' : 'is';

  if (input.type === 'Adjourned for further hearing') {
    const when = ADJ_WHEN_VALUES[input.when ?? ''];
    const date = s.dates[ADJ_DATE_IDS.hearing(input.when ?? '')];
    const whenText = when === 'next-list' ? `the next available possession list after ${date}`
      : when === 'next-date' ? `the next available date (non-possession list) after ${date}`
        : date;
    let text = `${chosen.includes('counterclaim') ? `The hearing of ${subject}` : 'The hearing'} is adjourned to ${whenText}`;
    if (when === 'specific' && input.time) {
      text += ` at ${formatHearingTime(input.time)}`;
    }
    text += ` with a time estimate of ${input.timeEstimate ? formatTimeEstimate(input.timeEstimate) : '[time not provided]'}.`;
    const held = HEARING_FORMAT_WORDING[input.hearingFormat ?? 'In person'];
    if (held) {
      text += ` The hearing will be ${held}.`;
    }
    if (when !== 'specific') {
      text += ' Further details of the hearing will be provided by the Court.';
    }
    lines.push({ text });

    // Directions come out in the page's order, whatever order the test ticked them in
    const directions = new Map((input.directions ?? []).map(d => [ADJ_DIRECTIONS[d.option], d.option]));
    for (const [key, wording] of Object.entries(DIRECTION_WORDING)) {
      const option = directions.get(key as 'defence');
      if (!option) continue;
      const must = `${cap(wording.party === 'claimant' ? claimant : defendant)} must`;
      lines.push({
        text: `${must}, by 4pm on ${s.dates[ADJ_DATE_IDS.direction(option)]}, submit to the Court ${wording.text}.` +
          (wording.fees ? ` ${must} pay any Court fees due.` : ''),
      });
    }
    return lines;
  }

  // Adjourned generally
  const rent = input.currentRent ?? true;
  const restoreDate = input.restore ? s.dates[ADJ_DATE_IDS.restore] : undefined;
  if (!rent && !input.oneOff && !input.regular) {
    let text = `${cap(subject)} ${is} adjourned generally ${LIBERTY_TO_RESTORE}.`;
    if (restoreDate) {
      text += ` If no application is made by 4pm on ${restoreDate} ${subject} shall automatically be struck out without the need for any further application or order.`;
    }
    return [{ text }];
  }

  const conditional = `${cap(subject)} ${is} adjourned generally on condition that ${defendant} ${makes} `;
  const rentDue = 'payment of current rent as it falls due';
  if (!input.oneOff && !input.regular) {
    lines.push({ text: `${conditional}${rentDue}.` });
  } else {
    // The payment terms are a nested list inside this item, so they are part of its text
    const terms: string[] = [];
    if (input.oneOff) {
      terms.push(`a payment to ${claimant} of £${formatOrderMoney(input.oneOff.amount ?? '')} by ${s.dates[ADJ_DATE_IDS.oneOff]};`);
    }
    if (input.regular) {
      terms.push(`${input.oneOff ? 'and the balance by ' : ''}payments to ${claimant} of £${formatOrderMoney(input.regular.amount ?? '')}` +
        ` every ${PERIODS[input.regular.frequency ?? 'Monthly']}, the first payment to be made on or before ${s.dates[ADJ_DATE_IDS.regular]};`);
    }
    lines.push({
      text: `${conditional}${rent ? `${rentDue} together with ` : ''}the following payments towards any arrears: ${terms.join(' ')}`,
    });
  }
  lines.push({
    text: `${cap(claimant)} may apply to restore ${subject} if there is a breach of such condition or conditions. This application shall be made on notice to all parties. ${cap(claimant)} shall set out in such application details of the alleged breach or breaches and attach any evidence relied upon in support.`,
  });
  if (restoreDate) {
    lines.push({
      text: `If no application to restore ${subject} is made by ${restoreDate} ${subject} shall stand as struck out without further application or order of the Court.`,
    });
  }
  return lines;
};

// ---------------------------------------------------------------------------------------------
// Suspended possession tab (HDPI-7447), costs and the transfer to the High Court: the order wording the page builds,
// as pcs-frontend words it (assets/js/make-order/wording/suspended.ts, common.ts and enforcement-transfer.ts).
// ---------------------------------------------------------------------------------------------

/** "16:00" -> "4pm", "09:30" -> "9:30am", "12:00" -> "midday", "00:00" -> "midnight", as the possession deadline words it. */
export const formatPossessionTime = (time: string): string => {
  const m = /^(\d{1,2})[:.](\d{2})$/.exec(time.trim());
  if (!m) return time;
  const [hours, minutes] = [Number(m[1]), Number(m[2])];
  if (minutes === 0 && (hours === 0 || hours === 12)) return hours === 0 ? 'midnight' : 'midday';
  return formatHearingTime(time);
};

const parties = (defendants: number) => {
  const many = defendants > 1;
  return {
    claimant: 'the Claimant',
    defendant: many ? 'the Defendants' : 'the Defendant',
    verb: (singular: string, plural: string) => (many ? plural : singular),
  };
};

const sentenceCase = (t: string) => t.charAt(0).toUpperCase() + t.slice(1);

/** Costs the defendant pays the claimant, the only ones a suspended order can suspend on the same terms. */
const SUSPENDABLE_COSTS = [`Defendant pays claimant's fixed costs`, `Defendant pays claimant's summarily assessed costs`];

/** Whether a suspended order suspends its costs with possession. */
export const costsSuspended = (costs?: CostsSelection): boolean =>
  Boolean(costs && SUSPENDABLE_COSTS.includes(costs.option) && costs.sameTerms !== false);

/** The costs clause of an order on the claim, e.g. "The Defendant shall pay the Claimant's fixed costs of £50.00." */
export const costsItem = (costs: CostsSelection, defendants: number, suspendedOrder: boolean): string => {
  const { claimant, defendant, verb } = parties(defendants);
  const pays = (payer: string, payee: string) => `${sentenceCase(payer)} shall pay ${payee}'s`;
  const amount = `£${formatOrderMoney(costs.amount ?? '')}`;
  const wording: Record<string, string> = {
    [`Defendant pays claimant's fixed costs`]: `${pays(defendant, claimant)} fixed costs of ${amount}.`,
    [`Defendant pays claimant's summarily assessed costs`]: `${pays(defendant, claimant)} costs summarily assessed in the sum of ${amount}.`,
    [`Claimant pays defendant's summarily assessed costs`]: `${pays(claimant, defendant)} costs summarily assessed in the sum of ${amount}.`,
    [`Costs in the case`]: 'Costs in the case.',
    [`Costs reserved`]: 'Costs reserved.',
    [`No order as to costs`]: 'No order for costs.',
    [`Public funding assessment of the defendant's costs`]: `There shall be a detailed assessment of ${defendant}${defendant.endsWith('s') ? "'" : "'s"} publicly funded costs.`,
    [`Other`]: costs.otherText ?? '',
  };
  const text = wording[costs.option];
  if (text === undefined) throw new Error(`Costs option "${costs.option}" is not supported yet`);
  return suspendedOrder && costsSuspended(costs)
    ? `${text} This order for costs may not be enforced while ${defendant} ${verb('makes', 'make')} the required payments set out above.`
    : text;
};

/** The clauses transferring enforcement to the High Court, which follow the claim's own clauses and costs. */
export const transferToHighCourtItems = (t: { limitToBailiffsFees: boolean }): ExpectedLine[] => {
  const lines: ExpectedLine[] = [{
    text: 'Enforcement of the Order of Possession is transferred to the High Court pursuant to section 42 of the County Courts Act 1984.',
  }];
  if (t.limitToBailiffsFees) {
    lines.push({
      text: 'But the Claimant shall not be entitled to recover from the Defendant any costs of enforcement by a High Court Enforcement Officer insofar as they exceed the costs of enforcement by a County Court bailiff.',
    });
  }
  return lines;
};

/**
 * The numbered-list lines the order preview shows for the Suspended possession tab: possession, the condition it is
 * suspended on (with the payments as sub-items, one-off first), any money clause, any costs, when enforcement ends,
 * then any warrant on notice.
 */
export const suspendedPossessionItems = (s: SuspendedPossessionSelection, costs?: CostsSelection): ExpectedLine[] => {
  const { claimant, defendant, verb } = parties(s.defendants);
  const lines: ExpectedLine[] = [];
  const judgment = Boolean(s.moneyJudgment) && !s.moneyClaimAdjourned;
  const costsSusp = costsSuspended(costs);

  // The address is the case's, as the page formats it, so only the words around it are checked
  const deadline = `${s.time ? `${formatPossessionTime(s.time)} on ` : ''}${s.possessionByDate}`;
  lines.push({
    text: `${sentenceCase(defendant)} must leave and give up possession of `,
    match: 'startsWith',
    pattern: new RegExp(` to ${escapeRe(claimant)} on or before ${escapeRe(deadline)}\\.$`),
  });

  const condition = `${sentenceCase(claimant)} may not enforce the possession order for as long as ${defendant} ${verb('pays', 'pay')} the current rent when it is due`;
  const terms: string[] = [];
  if (s.oneOff) {
    terms.push(`payment of £${formatOrderMoney(s.oneOff.amount)} to ${claimant} by ${s.oneOff.date};`);
  }
  if (s.instalments) {
    terms.push(`${s.oneOff ? 'and the balance by ' : ''}payments of £${formatOrderMoney(s.instalments.amount)} to ${claimant}` +
      ` every ${PERIODS[s.instalments.frequency]}, the first payment to be made on or before ${s.instalments.date};`);
  }
  if (terms.length) {
    // Arrears given without a judgment for them are named in the condition, as nothing else orders them
    const arrears = !judgment && s.arrears ? ` of £${formatOrderMoney(s.arrears)}` : '';
    // The payment terms are a nested list inside this item, so they are part of its text
    lines.push({
      text: `${condition} and ${verb('makes', 'make')} the following payments${costsSusp ? ', first' : ''} towards the arrears${arrears}` +
        `${costsSusp ? ' and then towards the costs order:' : ':'} ${terms.join(' ')}`,
    });
  } else {
    const debts = [
      ...(judgment && s.moneyJudgment && s.moneyJudgment.sameTerms ? ['the money judgment'] : []),
      ...(costsSusp ? ['the costs order'] : []),
    ];
    const owed = debts.length === 2 ? `${debts[0]} and ${debts[1]}` : debts[0];
    lines.push({ text: `${condition}${owed ? ` and ${verb('pays', 'pay')} ${owed}` : ''}.` });
  }

  if (s.moneyClaimAdjourned) {
    lines.push({ text: 'The money claim is adjourned generally.' });
  } else if (judgment) {
    lines.push({
      text: `Judgment is entered for ${claimant} against ${defendant} in the sum of £${formatOrderMoney(s.arrears ?? '')}.` +
        (s.moneyJudgment && s.moneyJudgment.sameTerms ? ` The judgment may not be enforced while ${defendant} ${verb('makes', 'make')} the required payments set out above.` : ''),
    });
  }

  if (costs) {
    lines.push({ text: costsItem(costs, s.defendants, true) });
  }
  lines.push({ text: `Once ${defendant} ${verb('has', 'have')} paid all the sums ordered, ${claimant} may no longer enforce this order.` });
  if (s.warrantOnNotice) {
    lines.push({ text: 'Any application for a warrant of possession must be heard on notice to all parties unless the Court orders otherwise.' });
  }
  return lines;
};

/**
 * The numbered-list lines the order preview shows for the Outright possession tab, worded as pcs-frontend words them
 * (assets/js/make-order/wording/outright.ts): possession, grounds, the judgment for arrears (arrears plus any interest),
 * damages for use and occupation, any costs, then how the sums must be paid.
 */
export const outrightPossessionItems = (s: OutrightPossessionSelection, costs?: CostsSelection): ExpectedLine[] => {
  const { claimant, defendant } = parties(s.defendants);
  const lines: ExpectedLine[] = [];
  const amount = (raw?: string) => Number((raw ?? '').replace(/,/g, '') || 0);

  if (s.possession) {
    const deadline = s.possession === 'forthwith'
      ? 'immediately'
      : `on or before ${s.time ? `${formatPossessionTime(s.time)} on ` : ''}${s.possessionByDate}`;
    // The address is the case's, as the page formats it, so only the words around it are checked
    lines.push({
      text: `${sentenceCase(defendant)} must leave and give up possession of `,
      match: 'startsWith',
      pattern: new RegExp(` to ${escapeRe(claimant)} ${escapeRe(deadline)}\\.$`),
    });
  }
  if (s.grounds) {
    lines.push({ text: `This order for possession was made on ${s.grounds} grounds${s.groundsDetails ? `, namely ${s.groundsDetails}` : ''}.` });
  }
  const mj = s.moneyJudgment;
  if (mj?.arrears) {
    const total = amount(mj.arrears.arrears) + amount(mj.arrears.interest);
    lines.push({ text: `There is judgment for ${claimant} against ${defendant} in the sum of £${formatOrderMoney(String(total))}.` });
  }
  if (s.useOccupation) {
    lines.push({
      text: `${sentenceCase(defendant)} must pay to ${claimant} £${formatOrderMoney(s.useOccupation.rate)} per day for damages for use and occupation` +
        ` from ${s.useOccupation.from} until possession of the property is given to ${claimant}.`,
    });
  }
  if (costs) {
    lines.push({ text: costsItem(costs, s.defendants, false) });
  }
  const initial = mj?.paidBy?.initial;
  const regular = mj?.paidBy?.regular;
  if (initial || regular) {
    let text = `The sums ordered above are to be paid by ${defendant} to ${claimant} `;
    if (initial) {
      text += `by a payment of £${formatOrderMoney(initial.amount)} by ${initial.date}`;
      if (initial.balanceDate) text += ` and the balance by ${initial.balanceDate}`;
    }
    if (initial && regular) text += ', and ';
    if (regular) {
      text += `by payments of £${formatOrderMoney(regular.amount)} every ${PERIODS[regular.frequency]}, the first payment to be made on or before ${regular.date}`;
    }
    lines.push({ text: `${text}.` });
  }
  return lines;
};
