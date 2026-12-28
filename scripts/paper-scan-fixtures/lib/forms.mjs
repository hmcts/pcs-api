// Field catalogues for the official forms. Each question has the row number it has in the full-form inventory
// (rows 1-97, England), or a W-prefixed key where the Wales form asks something the England form doesn't.
//
// kinds:
//   text, multi     one text field (multi wraps over several lines)
//   comb            a combed field, one character per cell
//   date8           a combed DDMMYYYY field; the value is an ISO date
//   date3           three fields, day, month and year; the value is an ISO date
//   address         five fields: first line, second line, town, county, postcode
//   signature       a box that gets a drawn signature; the value is the signer's name, for reference only
//   one, many       tick boxes, options: { label: field | [field, onValue] }; value is a label or a list of labels
//   readonly        boxes the court fills in; always empty on a claimant's scan

const T = (n) => `Text Field ${n}`;
const C = (n) => `Check Box ${n}`;

const addr = (a, b, c, d, e) => [T(a), T(b), T(c), T(d), e];

const party = (row, page, label, first, last, address) => [
  { key: String(row), page, q: `${label}: first name(s), last name`, kind: 'name', fields: [T(first), T(last)] },
  { key: String(row + 1), page, q: `${label} address`, kind: 'address', fields: address },
];

const n5Common = (residentialCopy) => [
  // page 1
  { key: '1', page: 1, q: 'Name of court', kind: 'text', field: T(161) },
  { key: '2', page: 1, q: 'Claim number', kind: 'readonly', field: T(160) },
  { key: '3', page: 1, q: 'Issue date', kind: 'readonly', field: T(159) },
  { key: '4', page: 1, q: 'Seal', kind: 'readonly' },
  { key: '5', page: 1, q: "Defendant's name", kind: 'multi', field: T(154) },
  { key: '6', page: 1, q: "Defendant's address for service", kind: 'multi', field: T(153) },
  { key: '7', page: 1, q: 'The claimant is claiming possession of', kind: 'multi', field: T(155) },
  {
    key: '8', page: 1, q: residentialCopy, kind: 'one',
    options: { 'includes residential property': C(45), 'does not include residential property': C(46) },
  },
  { key: '9', page: 1, q: 'Full particulars of the claim are attached', kind: 'tick', field: C(47) },
  { key: '10', page: 1, q: 'The claimant is also making a claim for money', kind: 'tick', field: C(48) },
  { key: '11', page: 1, q: 'Hearing date', kind: 'readonly', field: T(149) },
  { key: '12', page: 1, q: 'Hearing time, am / pm', kind: 'readonly', field: T(163) },
  { key: '13', page: 1, q: 'Location where the claim will be heard', kind: 'readonly', field: T(164) },
  { key: '14', page: 1, q: 'Court fee', kind: 'text', field: T(158) },
  { key: '15', page: 1, q: "Legal representative's costs", kind: 'text', field: T(157) },
  { key: '16', page: 1, q: 'Total amount', kind: 'text', field: T(156) },
  // pages 2-4
  ...party(17, 2, '1. First claimant', 105, 104, addr(103, 102, 101, 100, 'Text1')),
  ...party(19, 2, 'Second claimant', 99, 98, addr(97, 96, 95, 94, 'Text2')),
  ...party(21, 3, 'Third claimant', 93, 92, addr(91, 90, 89, 88, 'Text3')),
  ...party(23, 3, '2. First defendant', 87, 86, addr(85, 84, 83, 82, 'Text4')),
  ...party(25, 4, 'Second defendant', 81, 80, addr(79, 78, 77, 76, 'Text5')),
  ...party(27, 4, 'Third defendant', 75, 74, addr(73, 72, 71, 70, 'Text6')),
];

// The Welsh N5 numbers its fee and statement-of-truth tick boxes differently, and has one combed date box.
const ENGLAND_FEE_TICKS = { notIncluded: 69, hwfOnline: 70, ex160: 71, other: 72, card: 73, phone: 74, email: 75, cheque: 76, inPerson: 77, pba: 78, iBelieve: 79, claimantBelieves: 80, claimant: 81, litigationFriend: 82, legalRep: 83 };
const WALES_FEE_TICKS = { notIncluded: 44, hwfOnline: 43, ex160: 42, other: 41, card: 40, phone: 39, email: 38, cheque: 36, inPerson: 35, pba: 34, iBelieve: 65, claimantBelieves: 66, claimant: 67, litigationFriend: 68, legalRep: 69 };

const n5FeeTruthContact = (t, sotDate) => [
  // page 6
  { key: '36', page: 6, q: 'the court fee is £', kind: 'text', field: T(142) },
  {
    key: '37', page: 6, q: 'I have not included payment because', kind: 'one',
    parent: C(t.notIncluded),
    options: {
      'I have applied for Help with Fees online': C(t.hwfOnline),
      'I am applying for Help with Fees, see attached form EX160': C(t.ex160),
      'Other - please explain why': C(t.other),
    },
  },
  { key: '38', page: 6, q: 'Help with Fees reference number HWF______', kind: 'comb', field: 'Text7', prefix: 'HWF' },
  { key: '40', page: 6, q: 'Other - please explain why (text)', kind: 'multi', field: T(141) },
  {
    key: '41', page: 6, q: 'A debit or credit card payment', kind: 'one',
    parent: C(t.card),
    options: {
      'I will pay over the phone': C(t.phone),
      'please email me details on how to pay': C(t.email),
    },
  },
  { key: '42', page: 6, q: 'I will pay over the phone, please call me on this number', kind: 'text', field: T(140) },
  { key: '43', page: 6, q: 'please email me details on how to pay, my email address is', kind: 'text', field: T(139) },
  { key: '44', page: 6, q: 'I attached a cheque or postal order', kind: 'tick', field: C(t.cheque) },
  { key: '45', page: 6, q: 'In person at the court/office counter', kind: 'tick', field: C(t.inPerson) },
  { key: '46', page: 6, q: 'Fee account details (PBA)', kind: 'tick', field: C(t.pba) },
  { key: '46-number', page: 6, q: 'Your account number PBA_______', kind: 'comb', field: 'Text8', prefix: 'PBA' },
  { key: '47', page: 6, q: 'Your reference (if applicable)', kind: 'text', field: 'Text9' },
  // page 7
  {
    key: '48', page: 7, q: 'Statement of truth', kind: 'one',
    options: { 'I believe': C(t.iBelieve), 'The claimant(s) believe(s)': C(t.claimantBelieves) },
  },
  { key: '49', page: 7, q: 'Signature', kind: 'signature', field: T(166) },
  {
    key: '50', page: 7, q: 'Signed as', kind: 'one',
    options: { Claimant: C(t.claimant), 'Litigation friend': C(t.litigationFriend), "Claimant's legal representative": C(t.legalRep) },
  },
  sotDate,
  { key: '52', page: 7, q: 'Full name', kind: 'text', field: T(167) },
  { key: '53', page: 7, q: "Name of claimant's legal representative's firm", kind: 'text', field: T(168) },
  { key: '54', page: 7, q: 'If signing on behalf of firm or company, position or office held', kind: 'text', field: T(169) },
  // page 8
  {
    key: '55', page: 8, q: "Claimant's or legal representative's address for documents, if different",
    kind: 'address', fields: addr(114, 113, 112, 111, 'Text13'),
  },
  { key: '56', page: 8, q: 'Reference number', kind: 'text', field: T(170) },
  { key: '57', page: 8, q: 'DX number', kind: 'text', field: T(171) },
  { key: '58', page: 8, q: 'Email', kind: 'text', field: T(172) },
  { key: '59', page: 8, q: 'Phone number', kind: 'text', field: T(110) },
];

export const N5_ENGLAND = {
  id: 'N5_ENGLAND', pages: 8,
  questions: [
    ...n5Common('which includes / does not include residential property'),
    {
      key: '29', page: 5, q: '3.1 The claim for possession is made on the following ground(s)', kind: 'many',
      options: {
        'rent arrears': C(51),
        'other breach of tenancy': C(52),
        'the landlord or one of their family members want to move in': C(57),
        'the landlord wants to sell the property': C(58),
        'the former tenant died and the tenancy was passed on through will or intestacy': C(59),
        'other (please specify)': C(60),
      },
    },
    {
      key: '30', page: 5, q: '3.1 mortgage arrears, other breach of the mortgage, trespass, forfeiture of the lease', kind: 'many',
      options: {
        'forfeiture of the lease': C(53),
        'mortgage arrears': C(54),
        'other breach of the mortgage': C(55),
        trespass: C(56),
      },
    },
    { key: '31', page: 5, q: '3.1 other (please specify): the text', kind: 'multi', field: T(165) },
    {
      key: '32', page: 5, q: '3.2 Is the claimant alleging', kind: 'many',
      options: {
        'actual or threatened anti-social behaviour': C(61),
        'actual or threatened use of the property for unlawful purposes': C(62),
      },
    },
    { key: '33', page: 5, q: '3.3 Is the claimant claiming demotion of tenancy?', kind: 'one', options: { Yes: C(63), No: C(64) } },
    { key: '34', page: 5, q: '3.4 Is the claimant claiming an order suspending the right to buy?', kind: 'one', options: { Yes: C(65), No: C(66) } },
    { key: '35', page: 5, q: '3.5 Does the claim include issues under the Human Rights Act 1998?', kind: 'one', options: { Yes: C(67), No: C(68) } },
    ...n5FeeTruthContact(ENGLAND_FEE_TICKS, { key: '51', page: 7, q: 'Date', kind: 'date3', fields: ['Text10', 'Text11', 'Text12'] }),
  ],
};

export const N5_WALES = {
  id: 'N5_WALES', pages: 8,
  questions: [
    ...n5Common('which includes / does not include residential property'),
    {
      key: 'W29', page: 5, q: '3.1 The claim for possession is made on the following ground(s) (Wales)', kind: 'many',
      options: {
        'rent arrears': C(51),
        'other breach of occupation contract or tenancy': C(52),
        'other (please specify)': C(57),
      },
    },
    {
      key: 'W30', page: 5, q: '3.1 mortgage arrears, other breach of the mortgage, trespass, forfeiture (Wales)', kind: 'many',
      options: { 'mortgage arrears': C(53), 'other breach of the mortgage': C(54), trespass: C(55), forfeiture: C(56) },
    },
    { key: '31', page: 5, q: '3.1 other (please specify): the text', kind: 'multi', field: T(165) },
    {
      key: 'W32', page: 5, q: '3.2 The claimant is alleging (anti-social behaviour and other prohibited conduct)', kind: 'many',
      options: {
        'actual or threatened anti-social behaviour': C(58),
        'actual or threatened use of the property for unlawful purposes': C(59),
        'other prohibited conduct': C(60),
      },
    },
    {
      key: 'W33', page: 5, q: '3.3 Is the claimant making a claim for an order imposing a Prohibited Conduct Standard Contract Order?',
      kind: 'one', options: { Yes: C(61), No: C(62) },
    },
    { key: '35', page: 5, q: '3.4 Does the claim include issues under the Human Rights Act 1998?', kind: 'one', options: { Yes: C(63), No: C(64) } },
    ...n5FeeTruthContact(WALES_FEE_TICKS, { key: '51', page: 7, q: 'Date', kind: 'date8', field: T(175) }),
  ],
};

export const N119_ENGLAND = {
  id: 'N119_ENGLAND', pages: 9,
  questions: [
    { key: '60', page: 1, q: 'Name of court', kind: 'text', field: T(1) },
    { key: '61', page: 1, q: 'Claim number', kind: 'readonly', field: T(2) },
    { key: '62', page: 1, q: 'Name of claimant (including any reference)', kind: 'multi', field: T(3) },
    { key: '63', page: 1, q: 'Name of defendant (including any reference)', kind: 'multi', field: T(4) },
    { key: '64', page: 1, q: '1. The claimant has a right to possession of', kind: 'address', fields: addr(100, 99, 98, 97, T(96)) },
    { key: '65', page: 1, q: '2. Persons in possession of the property', kind: 'multi', field: T(108) },
    { key: '66', page: 2, q: '3.1 Type of tenancy', kind: 'multi', field: T(109) },
    { key: '67', page: 2, q: '3.1 Date tenancy started', kind: 'date8', field: T(102) },
    { key: '68', page: 2, q: '3.2 The current rent is £', kind: 'text', field: T(110) },
    {
      key: '69', page: 2, q: '3.2 and is payable each', kind: 'one',
      options: { week: C(25), fortnight: C(26), month: C(27), other: C(28) },
    },
    { key: '70', page: 2, q: '3.2 other - please specify', kind: 'text', field: T(111) },
    { key: '71', page: 2, q: '3.3 Unpaid rent should be calculated at £ per day', kind: 'text', field: T(112) },
    { key: '72', page: 3, q: '4.1 Reason the claimant is seeking possession (details are set out below)', kind: 'multi', field: T(113) },
    { key: '73', page: 4, q: '5. Steps already taken to recover any arrears', kind: 'multi', field: T(114) },
    {
      key: '74', page: 4, q: '6. The appropriate notice', kind: 'one',
      options: {
        'notice to quit': C(49),
        'notice of breach of lease': C(50),
        'notice seeking possession': C(51),
        'notice seeking a demotion order': C(52),
        other: C(53),
      },
    },
    { key: '75', page: 4, q: '6. other - please specify', kind: 'text', field: T(115) },
    { key: '76', page: 4, q: '6. was served on the defendant on', kind: 'date8', field: 'Text Field 103a' },
    { key: '77', page: 4, q: "7.1 Information known about the defendant's circumstances", kind: 'multi', field: T(116) },
    { key: '78', page: 5, q: '8.1 Financial or other information about the claimant', kind: 'multi', field: T(117) },
    {
      key: '79', page: 5, q: '9.1 Underlessee or mortgagee', kind: 'one',
      options: { 'There is no underlessee or mortgagee': C(55), 'Give the name and address': C(56) },
    },
    { key: '80', page: 5, q: '9.1 Name', kind: 'text', field: T(118) },
    { key: '81', page: 5, q: '9.1 Address', kind: 'address', fields: addr(101, 107, 106, 105, T(104)) },
    { key: '82', page: 6, q: '10.1 Orders asked for', kind: 'readonly' },
    { key: '83', page: 6, q: '10.2 In the alternative, demotion or suspension of right to buy?', kind: 'one', options: { Yes: C(30), No: C(29) } },
    { key: '84', page: 6, q: '11. The demotion claim / suspension claim', kind: 'many', options: { 'demotion claim': C(35), 'suspension claim': C(36) } },
    {
      key: '85', page: 6, q: '11. is made under', kind: 'many',
      options: {
        'section 82A(2) of the Housing Act 1985': C(37),
        'section 6A(2) of the Housing Act 1988': C(38),
        'section 121A of the Housing Act 1985': C(39),
      },
    },
    {
      key: '86', page: 6, q: '12. The claimant is a', kind: 'one',
      options: {
        'local authority': C(40),
        'housing action trust': C(41),
        'registered social landlord or a private registered provider of social housing': C(43),
        'other - please specify (suspension claims only)': C(44),
      },
    },
    { key: '86-other', page: 6, q: '12. other - please specify (text)', kind: 'multi', field: T(119) },
    { key: '87', page: 7, q: '13. Statement of express terms served?', kind: 'one', options: { Yes: C(34), No: C(33) } },
    { key: '88', page: 7, q: '13. Details', kind: 'multi', field: T(120) },
    {
      key: '89', page: 8, q: '14. The claimant is claiming', kind: 'many',
      options: { 'demotion of tenancy': C(31), 'an order suspending the right to buy': C(32) },
    },
    { key: '90', page: 8, q: '14. Details of the conduct alleged and any other matters relied upon', kind: 'multi', field: T(121) },
    {
      key: '91', page: 9, q: 'Statement of truth', kind: 'one',
      options: { 'I believe': C(59), 'The claimant believes': C(60) },
    },
    { key: '92', page: 9, q: 'Signature', kind: 'signature', field: T(122) },
    {
      key: '93', page: 9, q: 'Signed as', kind: 'one',
      options: { Claimant: C(61), 'Litigation friend': C(62), "Claimant's legal representative": C(63) },
    },
    { key: '94', page: 9, q: 'Date', kind: 'date8', field: T(103) },
    { key: '95', page: 9, q: 'Full name', kind: 'text', field: T(123) },
    { key: '96', page: 9, q: "Name of claimant's legal representative's firm", kind: 'text', field: T(124) },
    { key: '97', page: 9, q: 'If signing on behalf of firm or company give position or office held', kind: 'text', field: T(125) },
  ],
};

const W = 'N119W-';
const wq = (s) => `3(b) The current rent is payable each ${s}`;
export const N119_WALES = {
  id: 'N119_WALES', pages: 6,
  questions: [
    { key: `${W}court`, page: 1, q: 'Name of court', kind: 'text', field: 'name of court' },
    { key: `${W}claimNo`, page: 1, q: 'Claim No.', kind: 'readonly', field: 'claim no' },
    { key: `${W}claimants`, page: 1, q: 'Name of Claimant(s)', kind: 'multi', field: 'name of claimant' },
    { key: `${W}defendants`, page: 1, q: 'Name of Defendant(s)', kind: 'multi', field: 'name of defendant' },
    { key: `${W}1`, page: 1, q: '1. The claimant(s) has/have a right to possession of', kind: 'multi', field: 'The claimant has a right to possession of:' },
    {
      key: `${W}2`, page: 1, q: '2. Persons in possession of the property', kind: 'multi',
      field: 'To the best of the claimant’s knowledge the following persons are in possession of the property:',
    },
    { key: `${W}3a`, page: 1, q: '3(a) The premises are let under a(n) occupation contract/tenancy which began on', kind: 'text', field: '3(a) Date of tenancy' },
    { key: `${W}3b`, page: 1, q: '3(b) The current rent is £', kind: 'text', field: '3(b) The current rent is' },
    {
      key: `${W}3b-period`, page: 1, q: '3(b) and is payable each (week) (fortnight) (month) (other)', kind: 'mark',
      options: { week: wq('week'), fortnight: wq('fortnight'), month: wq('month') },
    },
    { key: `${W}3b-other`, page: 1, q: '3(b) (other ...)', kind: 'text', field: '3(b) The current rent is payable each - specify the period' },
    {
      key: `${W}3c`, page: 1, q: '3(c) Any unpaid rent should be calculated at £ per day', kind: 'text',
      field: '3(c) Any unpaid rent or charge for use and occupation should be calculated at £',
    },
    {
      key: `${W}4c`, page: 1, q: '4(c) details set out below / details are shown on the attached rent statement', kind: 'one',
      options: {
        'details set out below': ['Check Box15', 'Yes'],
        'details are shown on the attached rent statement': ['Check Box15', 'details are shown on the attached rent statement'],
      },
    },
    { key: `${W}4e`, page: 1, q: '4(e) because: (including any (other) statutory grounds)', kind: 'multi', field: '4. (c) The reason the claimant is asking for possession is:' },
    { key: `${W}5`, page: 2, q: '5. Steps already taken to recover any arrears', kind: 'multi', field: '5. The following steps have already been taken to recover any arrears:' },
    {
      key: `${W}6`, page: 2, q: '6. The appropriate notice', kind: 'one',
      options: {
        'notice seeking possession': 'Check Box16',
        'notice of breach of occupation contract/lease': 'Check Box17',
        'notice seeking a prohibited conduct standard contract order': 'Check Box18',
        other: 'Check Box19',
      },
    },
    { key: `${W}6-date`, page: 2, q: '6. was served on the defendant(s) on', kind: 'date3', fields: ['Text20', 'Text21', 'Text22'] },
    { key: `${W}6-copy`, page: 2, q: "6. a copy of the notice is attached, marked 'A'", kind: 'tick', field: 'Check Box23' },
    {
      key: `${W}8`, page: 2, q: "8. Information known about the defendant's circumstances", kind: 'multi',
      field: '8. The claimant is asking the court to take the following financial or other information into account when making its decision whether or not to grant an order for possession:',
    },
    { key: `${W}9a`, page: 3, q: '9a. Financial or other information about the claimant', kind: 'multi', field: 'Text24' },
    { key: `${W}9b`, page: 3, q: '9b. Was the landlord registered under Part 1 of the Housing (Wales) Act 2014?', kind: 'one', options: { Yes: ['Check Box25', 'Yes'], No: ['Check Box25', 'no'] } },
    { key: `${W}9b-number`, page: 3, q: '9b. If Yes, give the registration number', kind: 'text', field: 'Text26' },
    { key: `${W}9c`, page: 3, q: '9c. Was the landlord licenced under Part 1 of the 2014 Act?', kind: 'one', options: { Yes: ['Check Box27', 'Yes'], No: ['Check Box27', 'no'] } },
    { key: `${W}9c-number`, page: 3, q: '9c. If Yes, give licence number', kind: 'text', field: 'Text28' },
    { key: `${W}9d`, page: 3, q: '9d. Has the landlord appointed a licenced agent?', kind: 'one', options: { Yes: ['Check Box29', 'Yes'], No: ['Check Box29', 'no'] } },
    { key: `${W}9d-name`, page: 3, q: '9d. Licenced agent: Name', kind: 'text', field: 'Text30' },
    { key: `${W}9d-licence`, page: 3, q: '9d. Licenced agent: Licence number', kind: 'text', field: 'Text31' },
    { key: `${W}9d-date`, page: 3, q: '9d. Licenced agent: Date of appointment', kind: 'text', field: 'Text32' },
    { key: `${W}10b-name`, page: 3, q: '10(b) Person entitled to claim relief against forfeiture: name', kind: 'text', field: '9. (b) Entitled to relief against forfeiture - name' },
    { key: `${W}10b-address`, page: 3, q: '10(b) Person entitled to claim relief against forfeiture: address', kind: 'text', field: '9. (b) Entitled to relief against forfeiture - address' },
    {
      key: `${W}12`, page: 4, q: '12. Is the claimant asking for a prohibited conduct standard contract order?', kind: 'one',
      options: {
        Yes: '11. In the alternative to possession, is the claimant asking the court to make a demotion order or an order suspending the right to buy? Yes',
        No: '11. In the alternative to possession, is the claimant asking the court to make a demotion order or an order suspending the right to buy? No',
      },
    },
    {
      key: `${W}15`, page: 4, q: '15. Have the claimant and the contract holder agreed terms in addition to those incorporated by statute?', kind: 'one',
      options: {
        Yes: '14. Has the claimant served on the tenant a statement of express terms of the tenancy which are to apply to the demoted tenancy? Yes',
        No: '14. Has the claimant served on the tenant a statement of express terms of the tenancy which are to apply to the demoted tenancy? No',
      },
    },
    {
      key: `${W}15-details`, page: 4, q: '15. If Yes, please give details', kind: 'multi',
      field: 'if the claimant served on the tenant a statement of express terms of the tenancy which are to apply to the demoted tenancy, please give details',
    },
    { key: `${W}16`, page: 5, q: '16. Details of the conduct alleged (prohibited conduct standard contract order)', kind: 'multi', field: 'details of the conduct alleged and any other matters relied upon' },
    {
      key: `${W}sot`, page: 6, q: 'Statement of truth', kind: 'one',
      options: {
        'I believe': 'I believe that the facts stated in these particulars of claim are true',
        'The claimant(s) believes': 'The Claimant believes that the facts stated in these particulars of claim are true. I am authorised by the claimant to sign this statement',
      },
    },
    { key: `${W}signature`, page: 6, q: 'Signature', kind: 'signature', field: 'Statement of Truth signature box' },
    {
      key: `${W}signed-as`, page: 6, q: 'Signed as', kind: 'one',
      options: {
        Claimant: ['Statement of Truth signed by Claimant', 'Claimant'],
        'Litigation friend': ['Statement of Truth signed by Litigation friend (where claimant is a child or a patient)', 'Litigation friend'],
        "Claimant's legal representative": ['Statement of Truth signed by Claimant’s legal representative (as defined by CPR 2.3(1))', 'Claimants legal representative'],
      },
    },
    {
      key: `${W}date`, page: 6, q: 'Date', kind: 'date3',
      fields: ['Date Statement of Truth is signed - DD', 'Date Statement of Truth is signed - MM', 'Date Statement of Truth is signed - YYYY'],
    },
    { key: `${W}full-name`, page: 6, q: 'Full name', kind: 'text', field: 'Full name of person signing the Statement of Truth' },
    { key: `${W}firm`, page: 6, q: "Name of legal representative's firm", kind: 'text', field: 'Name of claimant’s legal representative’s firm' },
    { key: `${W}position`, page: 6, q: 'If signing on behalf of firm or company give position or office held', kind: 'text', field: 'If signing on behalf of firm or company give position or office held' },
  ],
};

export const FORMS = { N5_ENGLAND, N5_WALES, N119_ENGLAND, N119_WALES };
