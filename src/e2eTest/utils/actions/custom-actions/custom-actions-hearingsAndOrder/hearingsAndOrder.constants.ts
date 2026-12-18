// Constants and types used by the Make an order preview validation.

export const ORDER_JUDGE = 'Chief Insolvency and Companies Court Judge Kenneth Nichols';
export const ORDER_COURT = 'the Central London County Court Central London';
export const LIBERTY_TO_RESTORE = 'with liberty to restore by application by any party on notice to all other parties';
export const POSSESSION_LIST_OPTION = 'Adjourned to next available possession list after';
export const ORDINALS = ['First', 'Second', 'Third', 'Fourth', 'Fifth', 'Sixth', 'Seventh', 'Eighth', 'Ninth', 'Tenth'];

export interface TimeEstimate {
  days: string;
  hours: string;
  minutes: string;
}

export interface ApplicationSelection {
  appType: string;
  defendantIndex: number;       // position in defendantUserDetails of the defendant who made the application
  decision: string;
  hearingDays?: number;
  timeEstimate?: TimeEstimate;
  listedForHearing?: string;    // which "When the hearing is" option was chosen
  hearingTime?: string;         // "Time of hearing" – only set for "Specific date"
  hearingFormat?: string;       // "Hearing format" label chosen – only set for an adjournment to a further hearing
  freeformWording?: string;     // the judge's own wording – only set for a "Freeform" decision
}

/** The quick-date pills offered on date fields. */
export const PILL_DAYS = [14, 28, 42] as const;
export type PillDays = (typeof PILL_DAYS)[number];

/** Picks one of the quick-date pills at random. */
export const randomPillDays = (): PillDays => PILL_DAYS[Math.floor(Math.random() * PILL_DAYS.length)];

/** Picks a random money amount (2 decimal places) between min and max inclusive, as a string. */
export const randomAmount = (min = 100, max = 1000): string => (Math.random() * (max - min) + min).toFixed(2);

/** The quick-date pills offered on order date fields. */
export const ORDER_PILL_DAYS = [10, 14, 28] as const;
export type OrderPillDays = (typeof ORDER_PILL_DAYS)[number];

/** Picks one of the order quick-date pills at random. */
export const randomOrderPillDays = (): OrderPillDays =>
  ORDER_PILL_DAYS[Math.floor(Math.random() * ORDER_PILL_DAYS.length)];

/** A date field filled from a quick-date pill (10/14/28/42 days) or typed in. */
export type DateEntry = { pillDays: PillDays | OrderPillDays } | { day: string; month: string; year: string };

/**
 * What the judge enters on the claim's Adjournment tab. Labels are as the page shows them. A field left out is left
 * as it is, so error validation can fill the tab a little at a time.
 */
export type ClaimAdjournmentInput =
  | {
    type: 'Adjourned for further hearing';
    // when: one of makeAnOrder.furtherHearingConditionOptions
    when?: string;
    date?: DateEntry;
    time?: string;                                 // only for "Adjourned to specific date", e.g. "10:30"
    timeEstimate?: TimeEstimate;
    hearingFormat?: string;                        // omitted keeps the default "In person"
    directions?: { option: string; date?: DateEntry }[];
  }
  | {
    type: 'Adjourned generally';
    currentRent?: boolean;                         // ticked by default on the page
    oneOff?: { amount?: string; date?: DateEntry };
    regular?: { amount?: string; frequency?: string; date?: DateEntry };   // frequency defaults to Monthly
    restore?: { date?: DateEntry };
  };

/** The claim adjournment as entered, with dates resolved to "1 October 2026", for the order preview. */
export interface ClaimAdjournmentSelection {
  input: ClaimAdjournmentInput;
  dates: Record<string, string>;                   // keyed by the date field's id prefix
  defendants: number;
  subjects?: string[];                             // what is adjourned, as ticked: 'claim' and/or 'counterclaim'
}

/**
 * What the judge enters on the claim's Suspended possession tab. Labels are as the page shows them. A field left out
 * is left as it is, so error validation can fill the tab a little at a time; `false` unticks an option.
 */
export interface SuspendedPossessionInput {
  possessionBy?: DateEntry | 'clear';              // the tab opens with +14 days from the hearing (today without one)
  checkPossessionByPills?: boolean;                // step through +14/+28/+42 and typed dates before entering possessionBy
  time?: string;                                   // "Time (optional)", e.g. "16:00"; '' clears it
  arrears?: string;                                // '' clears it (the page may fill it from the case)
  oneOff?: false | { amount?: string; date?: DateEntry };
  instalments?: false | { amount?: string; frequency?: string; date?: DateEntry };  // frequency defaults to Monthly
  moneyJudgment?: false | { sameTerms?: boolean }; // sameTerms is ticked by default
  checkMoneyOptionsExclusive?: boolean;            // money judgment and money claim adjourned clear each other
  moneyClaimAdjourned?: boolean;
  warrantOnNotice?: boolean;
  transferToHighCourt?: false | { limitToBailiffsFees?: boolean };
}

/** The suspended possession order as entered, with dates resolved to "1 October 2026", for the order preview. */
export interface SuspendedPossessionSelection {
  possessionByDate: string;
  time?: string;
  arrears?: string;
  oneOff?: { amount: string; date: string };
  instalments?: { amount: string; frequency: string; date: string };
  moneyJudgment?: { sameTerms: boolean };
  moneyClaimAdjourned: boolean;
  warrantOnNotice: boolean;
  defendants: number;
}

/**
 * What the judge enters on the claim's Outright possession tab. Labels are as the page shows them. A field left out is
 * left as it is, so error validation can fill the tab a little at a time; `false` unticks an option.
 */
export interface OutrightPossessionInput {
  checkDefaultTab?: boolean;                       // the tab is the one open when the claim's order types are shown
  possession?: 'forthwith' | {
    by?: DateEntry | 'clear';                      // "on or before" opens with +14 days from the hearing (today without one); 'clear' empties it last
    checkPills?: boolean;                          // step through +14/+28/+42 and typed dates before entering `by`
    time?: string;                                 // "Time (optional)", e.g. "16:00"; '' clears it
  };
  grounds?: { type?: 'Mandatory' | 'Discretionary'; details?: string };
  moneyJudgment?: false | {
    arrears?: false | { arrears?: string; interest?: string };
    paidBy?: false | {
      initial?: false | { amount?: string; date?: DateEntry; balance?: false | { date?: DateEntry } };
      regular?: false | { amount?: string; frequency?: string; date?: DateEntry };   // frequency defaults to Monthly
    };
  };
  useOccupation?: false | { rate?: string; from?: DateEntry };
  transferToHighCourt?: false | { limitToBailiffsFees?: boolean };
}

/** The outright possession order as entered, with dates resolved to "1 October 2026", for the order preview. */
export interface OutrightPossessionSelection {
  possession?: 'forthwith' | 'by';
  possessionByDate?: string;
  time?: string;
  grounds?: string;                                // as the order words it: "mandatory" or "discretionary"
  groundsDetails?: string;
  moneyJudgment?: {
    arrears?: { arrears: string; interest?: string };
    paidBy?: {
      initial?: { amount: string; date: string; balanceDate?: string };
      regular?: { amount: string; frequency: string; date: string };
    };
  };
  useOccupation?: { rate: string; from: string };
  defendants: number;
}

/** The costs order chosen on the form. */
export interface CostsSelection {
  option: string;
  amount?: string;
  sameTerms?: boolean;      // only asked by a suspended order, for the defendant paying the claimant's costs
  otherText?: string;
}

export interface CommonOrderSelections {
  claimRecital?: string;
  claimDecision?: string;
  claimAdjournOption?: string;
  claimAdjournment?: ClaimAdjournmentSelection;
  costsDecision?: string;
  costs?: CostsSelection;
  suspendedPossession?: SuspendedPossessionSelection;
  outrightPossession?: OutrightPossessionSelection;
  transferToHighCourt?: { limitToBailiffsFees: boolean };
  strikeOutClaim?: string;      // the claim's outcome on the Strike out/dismiss tab, e.g. "Claim struck out"
  costOrderText?: string;
  noticeType?: string;
  noticeDays?: string;
}

/** What the form currently shows for one adjournment block (claim or an application). */
export interface AdjournmentDetails {
  generally: boolean;
  listDate?: string;            // "18 December 2026", read from Day/Month/Year
  timeEstimate?: TimeEstimate;
  hearingFormat?: string;       // "in person" (optional field)
}

/** What the form currently shows for a "Listed for a hearing" application block. */
export interface ListedForHearingDetails {
  option: string;               // which "When the hearing is" radio is checked
  withoutNotice: boolean;       // "Without notice to the other parties" checkbox
  listDate: string;             // "4 January 2027", read from Day/Month/Year of the checked row
  hearingTime?: string;         // "Time of hearing" – only on the "Specific date" row
  timeEstimate: TimeEstimate;
  hearingFormat?: string;       // "in person" (optional field)
}

export type ExpectedLine = {
  text: string;
  match?: 'exact' | 'startsWith'; // default 'exact'
  pattern?: RegExp;
};
