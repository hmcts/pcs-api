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
  decision: string;
  hearingDays?: number;
  timeEstimate?: TimeEstimate;
  listedForHearing?: string;    // which "When the hearing is" option was chosen
  hearingTime?: string;         // "Time of hearing" – only set for "Specific date"
  hearingFormat?: string;       // "Hearing format" label chosen – only set for an adjournment to a further hearing
}

/** A date field filled from a quick-date pill (14/28/42 days) or typed in. */
export type DateEntry = { pillDays: 14 | 28 | 42 } | { day: string; month: string; year: string };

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
}

export interface CommonOrderSelections {
  claimRecital?: string;
  claimDecision?: string;
  claimAdjournOption?: string;
  claimAdjournment?: ClaimAdjournmentSelection;
  costsDecision?: string;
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
