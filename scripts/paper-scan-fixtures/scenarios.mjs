// The claims the fixtures are built from. Every person, organisation, address, reference and number is made up.
// Phone numbers are from Ofcom's drama ranges; emails use example domains; the property postcodes are ones the
// local postcode_court_mapping test data knows.
import { rentAccount } from './lib/schedule.mjs';

const address = (line1, line2, town, county, postcode) => ({ line1, line2, town, county, postcode });
const oneLine = (a) => [a.line1, a.line2, a.town, a.postcode].filter(Boolean).join(', ');

// 1. Private landlords, rent arrears, Help with Fees ------------------------------------------------------------

const plProperty = address('Flat 2, 17 Fictional Road', 'Ardwick', 'Manchester', 'Greater Manchester', 'M13 9PL');
const plSecondDefendant = address('9 Sample Close', 'Heaton Moor', 'Stockport', 'Greater Manchester', 'SK4 4AB');
const plClaimantsHome = address('41 Placeholder Gardens', 'Didsbury', 'Manchester', 'Greater Manchester', 'M20 2RN');

const monthly = (amount, payments) => {
  const entries = [];
  payments.forEach(([month, paidOn, paid]) => {
    entries.push([`2026-${month}-01`, 'Rent due', amount, 0]);
    if (paid) entries.push([`2026-${month}-${paidOn}`, 'Payment received', 0, paid]);
  });
  return entries;
};

const plRows = rentAccount(0, monthly(875, [
  ['01', '03', 875], ['02', '02', 875], ['03', '06', 600], ['04', '07', 600], ['05', '12', 400], ['06', null, 0],
  ['07', '15', 450], ['08', null, 0], ['09', null, 0], ['10', '21', 200], ['11', null, 0], ['12', null, 0],
]));

const privateLandlordN5 = {
  1: 'Manchester County Court',
  5: 'Jasper Mockridge and Lena Testbury',
  6: `Jasper Mockridge: ${oneLine(plProperty)}\nLena Testbury: ${oneLine(plSecondDefendant)}`,
  7: oneLine(plProperty),
  8: 'includes residential property',
  9: true,
  10: true,
  14: '404.00',
  15: '0.00',
  16: '404.00',
  17: { first: 'Harriet', last: 'Quillfeather' },
  18: plClaimantsHome,
  19: { first: 'Oswin', last: 'Quillfeather' },
  20: plClaimantsHome,
  23: { first: 'Jasper', last: 'Mockridge' },
  24: plProperty,
  25: { first: 'Lena', last: 'Testbury' },
  26: plSecondDefendant,
  29: ['rent arrears'],
  33: 'No',
  34: 'No',
  35: 'No',
  36: '404.00',
  37: 'I have applied for Help with Fees online',
  38: 'K7P4QX',
  48: 'I believe',
  49: 'Harriet Quillfeather',
  50: 'Claimant',
  51: '2026-12-14',
  52: 'Harriet Quillfeather',
  55: address('Suite 5, Notreal House', '200 Deansgate', 'Manchester', 'Greater Manchester', 'M3 4LZ'),
  56: 'QF/FICT/017',
  58: 'harriet.quillfeather@example.com',
  59: '0161 496 0734',
};

const privateLandlordN119 = {
  60: 'Manchester County Court',
  62: 'Harriet Quillfeather and Oswin Quillfeather',
  63: 'Jasper Mockridge and Lena Testbury',
  64: plProperty,
  65: 'Jasper Mockridge (tenant) and his son, Felix Mockridge, aged 14. Lena Testbury (joint tenant) moved out in May 2026 and now lives at 9 Sample Close, Stockport SK4 4AB.',
  66: 'Assured shorthold tenancy',
  67: '2022-04-01',
  68: '875.00',
  69: 'month',
  71: '28.77',
  72: [
    'The claimants rely on grounds 8, 10 and 11 of Schedule 2 to the Housing Act 1988.',
    '',
    'Ground 8: when the notice was served on 3 September 2026 the arrears were £4,075.00, more than two months of rent, and at the date of this claim they are £6,500.00. They will be more than two months of rent at the hearing.',
    '',
    'Ground 10: rent lawfully due from the defendants was unpaid when the notice was served and is unpaid now.',
    '',
    'Ground 11: the defendants have persistently delayed paying rent. Only two of the twelve payments this year were made in full and on time. The attached schedule of arrears shows every charge and payment since 1 January 2026.',
  ].join('\n'),
  73: 'Reminder letters were sent on 10 April, 12 May and 9 June 2026. The claimants phoned the first defendant on 20 June 2026 and agreed a plan of £875 a month plus £100 towards the arrears, starting 1 July 2026. One payment of £450 was made on 15 July 2026 and the plan was not kept. A final letter before action was sent on 1 August 2026, suggesting the defendants get advice from Citizens Advice.',
  74: 'notice seeking possession',
  76: '2026-09-03',
  77: 'The first defendant works part time in a warehouse and told the claimants in June 2026 that his hours had been cut. He lives at the property with his son, aged 14, who goes to a local school. The claimants believe he has applied for Universal Credit. The second defendant moved out in May 2026 and has not paid any rent since. The claimants know of no disability or vulnerability.',
  78: 'The claimants are private landlords who own this one rented property. It has a buy-to-let mortgage of £1,020 a month, which they have been paying from their savings since June 2026. Their lender has written to them about missed payments.',
  79: 'There is no underlessee or mortgagee',
  83: 'No',
  91: 'I believe',
  92: 'Harriet Quillfeather',
  93: 'Claimant',
  94: '2026-12-14',
  95: 'Harriet Quillfeather',
};

const plSchedule = {
  title: 'Schedule of rent arrears',
  header: [
    ['Claimants', 'Harriet Quillfeather and Oswin Quillfeather'],
    ['Defendants', 'Jasper Mockridge and Lena Testbury'],
    ['Property', oneLine(plProperty)],
    ['Rent', '£875.00 a month, due on the 1st'],
  ],
  rows: plRows,
  totalLabel: 'Total arrears at 14 December 2026:',
  signedBy: 'Harriet Quillfeather',
  signedOn: '2026-12-14',
};

// 2. Housing association with a legal representative, anti-social behaviour, demotion ----------------------------

const haProperty = address('Flat 12, Testing Court', '5 Hypothetical Road', 'London', 'Greater London', 'W3 6RS');
const haOffice = address('Brightwater House', '100 Nominal Street', 'London', 'Greater London', 'W5 2AB');
const firmAddress = address('7th Floor, Fiction House', '22 Example Street', 'London', 'Greater London', 'SE1 9GF');

const legalRepN5 = {
  1: 'Brentford County Court',
  5: 'Dorian Fakesmith',
  6: oneLine(haProperty),
  7: oneLine(haProperty),
  8: 'includes residential property',
  9: true,
  10: true,
  14: '404.00',
  15: '79.50',
  16: '483.50',
  17: { first: 'Brightwater Example Housing Association Limited', last: '' },
  18: haOffice,
  23: { first: 'Dorian', last: 'Fakesmith' },
  24: haProperty,
  29: ['rent arrears', 'other breach of tenancy'],
  32: ['actual or threatened anti-social behaviour'],
  33: 'Yes',
  34: 'No',
  35: 'No',
  36: '404.00',
  46: true,
  '46-number': '0072619',
  47: 'BW/ASB/2291',
  48: 'The claimant(s) believe(s)',
  49: 'Rowena Ledgerfield',
  50: "Claimant's legal representative",
  51: '2026-12-10',
  52: 'Rowena Ledgerfield',
  53: 'Sampleworth & Lyle Solicitors LLP',
  54: 'Partner',
  55: firmAddress,
  56: 'RL/BW/2291',
  57: 'DX 700999 Fictionford 3',
  58: 'rowena.ledgerfield@sampleworth-lyle.example.com',
  59: '020 7946 0381',
};

const legalRepN119 = {
  60: 'Brentford County Court',
  62: 'Brightwater Example Housing Association Limited (ref BW/ASB/2291)',
  63: 'Dorian Fakesmith',
  64: haProperty,
  65: 'Dorian Fakesmith (the tenant). The claimant believes his partner, Kira Notreal, has lived at the property since about March 2026.',
  66: 'Assured tenancy (not shorthold) under the Housing Act 1988',
  67: '2019-06-17',
  68: '152.40',
  69: 'week',
  71: '21.77',
  72: [
    'The claimant relies on grounds 12, 14 and 10 of Schedule 2 to the Housing Act 1988.',
    '',
    'Ground 14: the defendant, and visitors to the property, have caused nuisance and annoyance to neighbours. Since January 2026 the claimant has logged 23 reports of loud music after midnight, shouting in the communal stairwell and visitors buzzing other flats at night. On 2 May 2026 the defendant threatened the neighbour at Flat 11 when she complained.',
    '',
    'Ground 12: these acts breach clauses 4.2 (not to cause a nuisance) and 4.5 (to control visitors) of the tenancy agreement.',
    '',
    'Ground 10: rent of £412.60 was unpaid when the notice was served and is still unpaid.',
  ].join('\n'),
  73: 'Arrears letters were sent on 6 July and 3 August 2026. The defendant was referred to the claimant\'s money advice team on 10 August 2026 but did not attend the two appointments offered. No payment arrangement has been made.',
  74: 'notice seeking possession',
  76: '2026-08-20',
  77: 'The defendant is 34 and works shifts as a delivery driver. He lives with his partner. The claimant\'s tenancy sustainment officer offered support in March and May 2026; he declined. The claimant has no information that he has a disability, but has made a referral to the local adult social care team as a precaution.',
  78: 'The claimant is a registered provider of social housing with 4,200 homes in west London. Fourteen households in the block have reported the behaviour, and two have asked to move. The claimant asks the court to take into account the effect on those neighbours.',
  79: 'There is no underlessee or mortgagee',
  83: 'Yes',
  84: ['demotion claim'],
  85: ['section 6A(2) of the Housing Act 1988'],
  86: 'registered social landlord or a private registered provider of social housing',
  87: 'Yes',
  88: 'A statement of the express terms of the demoted tenancy was handed to the defendant at the property on 20 August 2026, with the notice. The terms are the claimant\'s standard demoted tenancy terms (version 3, 2025). They include the same rent and the same clauses about nuisance and visitors as the current tenancy.',
  89: ['demotion of tenancy'],
  90: 'The conduct is set out in section 4.1. In short: repeated loud music between midnight and 4am on at least 15 nights since January 2026; shouting and fighting in the communal stairwell on 14 February and 2 May 2026; threats to the neighbour at Flat 11 on 2 May 2026; and visitors letting themselves into the block at night. A warning letter was sent on 18 March 2026 and an acceptable behaviour contract was offered on 9 April 2026, which the defendant refused to sign.',
  91: 'The claimant believes',
  92: 'Rowena Ledgerfield',
  93: "Claimant's legal representative",
  94: '2026-12-10',
  95: 'Rowena Ledgerfield',
  96: 'Sampleworth & Lyle Solicitors LLP',
  97: 'Partner',
};

// 4. A property in Wales ----------------------------------------------------------------------------------------

const walesProperty = address('Flat 1, 40 Heol Dychmygol', 'Grangetown', 'Cardiff', '', 'CF11 6QX');
const walesLandlord = address('8 Ffordd Ffug', 'Pontcanna', 'Cardiff', '', 'CF11 9LJ');
const walesAgent = address('Unit 2, 14 Stryd Ffantasi', '', 'Cardiff', '', 'CF10 3NB');

const walesRows = rentAccount(0, monthly(725, [
  ['04', '02', 725], ['05', '06', 725], ['06', '10', 300], ['07', null, 0], ['08', '18', 250], ['09', null, 0],
  ['10', null, 0], ['11', '04', 100], ['12', null, 0],
]));

const walesN5 = {
  1: 'Cardiff Civil and Family Justice Centre',
  5: 'Rhodri Esiampl',
  6: oneLine(walesProperty),
  7: oneLine(walesProperty),
  8: 'includes residential property',
  9: true,
  10: true,
  14: '404.00',
  15: '0.00',
  16: '404.00',
  17: { first: 'Gwenllian', last: 'Prawf' },
  18: walesLandlord,
  23: { first: 'Rhodri', last: 'Esiampl' },
  24: walesProperty,
  W29: ['rent arrears'],
  W33: 'No',
  35: 'No',
  36: '404.00',
  41: 'I will pay over the phone',
  42: '029 2018 0457',
  48: 'I believe',
  49: 'Gwenllian Prawf',
  50: 'Claimant',
  51: '2026-12-16',
  52: 'Gwenllian Prawf',
  55: walesAgent,
  56: 'DLE/PRAWF/40',
  58: 'gwenllian.prawf@example.org',
  59: '029 2018 0457',
};

const walesN119 = {
  'N119W-court': 'Cardiff Civil and Family Justice Centre',
  'N119W-claimants': 'Gwenllian Prawf',
  'N119W-defendants': 'Rhodri Esiampl',
  'N119W-1': `${walesProperty.line1}\n${walesProperty.line2}\n${walesProperty.town} ${walesProperty.postcode}`,
  'N119W-2': 'Rhodri Esiampl (the contract-holder) lives there alone.',
  'N119W-3a': '1 September 2023 (periodic standard occupation contract)',
  'N119W-3b': '725.00',
  'N119W-3b-period': 'month',
  'N119W-3c': '23.84',
  'N119W-4c': 'details are shown on the attached rent statement',
  'N119W-4e': 'Serious rent arrears under section 181 of the Renting Homes (Wales) Act 2016: at least two months of rent was unpaid when the notice was served and is still unpaid. Also breach of contract (failure to pay rent) under section 157.',
  'N119W-5': 'Letters on 1 July, 1 August and 2 September 2026. Phone call on 12 August 2026, when a plan of £50 a week towards the arrears was agreed; one payment of £250 was made and the plan was not kept.',
  'N119W-6': 'notice seeking possession',
  'N119W-6-date': '2026-09-15',
  'N119W-6-copy': true,
  'N119W-8': 'The defendant is in his twenties and works in hospitality. He told the agent in July 2026 that he had lost shifts over the summer. He lives alone. The claimant knows of no disability or other vulnerability.',
  'N119W-9a': 'The claimant owns this one property and relies on the rent to pay its mortgage of £640 a month.',
  'N119W-9b': 'Yes',
  'N119W-9b-number': 'RSW-REG-0000-4471',
  'N119W-9c': 'No',
  'N119W-9d': 'Yes',
  'N119W-9d-name': 'Dragon Lettings Example Ltd',
  'N119W-9d-licence': 'RSW-LIC-0000-0912',
  'N119W-9d-date': '01/08/2023',
  'N119W-12': 'No',
  'N119W-sot': 'I believe',
  'N119W-signature': 'Gwenllian Prawf',
  'N119W-signed-as': 'Claimant',
  'N119W-date': '2026-12-16',
  'N119W-full-name': 'Gwenllian Prawf',
};

const walesSchedule = {
  title: 'Rent statement',
  header: [
    ['Landlord', 'Gwenllian Prawf'],
    ['Contract-holder', 'Rhodri Esiampl'],
    ['Property', oneLine(walesProperty)],
    ['Rent', '£725.00 a month, due on the 1st'],
  ],
  rows: walesRows,
  totalLabel: 'Arrears at 16 December 2026:',
  signedBy: 'Gwenllian Prawf',
  signedOn: '2026-12-16',
};

// 5. Mortgage arrears: the service must refuse it ---------------------------------------------------------------

const mortgageProperty = address('27 Example Crescent', 'Yiewsley', 'West Drayton', 'Greater London', 'UB7 0DG');
const lenderOffice = address('Imaginary House', '1 Pretend Plaza', 'Leeds', 'West Yorkshire', 'LS1 4AP');
const lenderFirm = address('Caldwell Placeholder LLP', '3 Simulation Row', 'Birmingham', 'West Midlands', 'B3 2NS');

const mortgageN5 = {
  1: 'Brentford County Court',
  5: 'Simon Notaperson and Aisha Notaperson',
  6: oneLine(mortgageProperty),
  7: oneLine(mortgageProperty),
  8: 'includes residential property',
  9: true,
  10: true,
  14: '404.00',
  15: '79.50',
  16: '483.50',
  17: { first: 'Northgate Imaginary Building Society', last: '' },
  18: lenderOffice,
  23: { first: 'Simon', last: 'Notaperson' },
  24: mortgageProperty,
  25: { first: 'Aisha', last: 'Notaperson' },
  26: mortgageProperty,
  30: ['mortgage arrears'],
  33: 'No',
  34: 'No',
  35: 'No',
  36: '404.00',
  41: 'please email me details on how to pay',
  43: 'litigation@caldwell-placeholder.example.com',
  48: 'The claimant(s) believe(s)',
  49: 'Imran Testwell',
  50: "Claimant's legal representative",
  51: '2026-12-08',
  52: 'Imran Testwell',
  53: 'Caldwell Placeholder LLP',
  54: 'Solicitor',
  55: lenderFirm,
  56: 'NIBS/MTG/88213',
  57: 'DX 700555 Fictionbury 2',
  58: 'litigation@caldwell-placeholder.example.com',
  59: '0121 496 0219',
};

const mortgageN119 = {
  60: 'Brentford County Court',
  62: 'Northgate Imaginary Building Society (ref NIBS/MTG/88213)',
  63: 'Simon Notaperson and Aisha Notaperson',
  64: mortgageProperty,
  65: 'Simon Notaperson and Aisha Notaperson, the borrowers, and their two children.',
  66: 'None. The defendants are the borrowers under a legal charge dated 14 March 2019 (mortgage account 00-FICT-4471).',
  67: '2019-03-14',
  68: '1284.16',
  69: 'month',
  71: '42.22',
  72: 'The defendants have not paid the monthly instalments due under the legal charge. The arrears are £9,862.40, about seven and a half months of instalments, and the balance outstanding on the mortgage is £214,309.77. The claimant asks for possession so that it can sell the property.',
  73: 'Arrears letters were sent every month from April 2026. The claimant offered a payment arrangement on 19 June 2026 and a further one on 2 September 2026; neither was accepted. A letter under the pre-action protocol for possession claims based on mortgage arrears was sent on 1 October 2026.',
  74: 'other',
  75: 'Letter under the mortgage arrears pre-action protocol',
  76: '2026-10-01',
  77: 'The first defendant was made redundant in February 2026. The second defendant works part time. They have two children at primary school.',
  78: 'The claimant has offered two payment arrangements and has referred the defendants to free debt advice.',
  79: 'There is no underlessee or mortgagee',
  83: 'No',
  91: 'The claimant believes',
  92: 'Imran Testwell',
  93: "Claimant's legal representative",
  94: '2026-12-08',
  95: 'Imran Testwell',
  96: 'Caldwell Placeholder LLP',
  97: 'Solicitor',
};

// 3. The same claim as 1, handwritten --------------------------------------------------------------------------

const handN5 = {
  ...privateLandlordN5,
  26: { ...plSecondDefendant, town: { value: 'Stockport', outside: { dx: 178, dy: 3 } } },
};
const handN119 = {
  ...privateLandlordN119,
  68: { value: '875.00', struck: '857.00' },
};

const england = { n5: 'N5_ENGLAND', n119: 'N119_ENGLAND' };
const eligible = { eligible: true };

export const SCENARIOS = [
  {
    name: 'private-landlord-arrears', scannedOn: '2026-12-15',
    description: 'Two individual private landlords v two defendants at different addresses; assured shorthold tenancy, monthly rent, rent arrears grounds 8, 10 and 11, an attached arrears schedule, Help with Fees applied for online, statement of truth signed by the claimant.',
    forms: england, style: 'typed', n5: privateLandlordN5, n119: privateLandlordN119, schedule: plSchedule, outcome: eligible,
    notes: ['The forms have no tick boxes for ground numbers: the N5 ticks "rent arrears" and N119 4.1 names grounds 8, 10 and 11.'],
  },
  {
    name: 'legal-rep-org-claimant', scannedOn: '2026-12-11',
    description: 'A housing association represented by solicitors; assured tenancy, weekly rent, anti-social behaviour and breach grounds with demotion in the alternative, PBA payment, statement of truth signed by the legal representative.',
    forms: england, style: 'typed', n5: legalRepN5, n119: legalRepN119, outcome: eligible,
    notes: ['The N5 has no organisation box, so the organisation name is written in "First name(s)" and "Last name" is empty.'],
  },
  {
    name: 'handwritten', scannedOn: '2026-12-15',
    description: 'The private-landlord claim from private-landlord-arrears, handwritten: uneven baselines, hand-drawn ticks, the rent crossed out and rewritten, and the second defendant\'s town written outside its box.',
    forms: england, style: 'hand', n5: handN5, n119: handN119, schedule: plSchedule, outcome: eligible,
    notes: [
      'N119 3.2 (row 68): "857.00" is crossed out and "875.00" written after it.',
      'N5 row 26: the second defendant\'s town, "Stockport", is written to the right of and below its box.',
    ],
  },
  {
    name: 'wales-property', scannedOn: '2026-12-17',
    description: 'A private landlord in Wales on the N5 WALES and N119 WALES forms: a periodic standard occupation contract, serious rent arrears, Rent Smart Wales registration and a licensed agent, card payment by phone, and an attached rent statement.',
    forms: { n5: 'N5_WALES', n119: 'N119_WALES' }, style: 'typed', n5: walesN5, n119: walesN119, schedule: walesSchedule,
    outcome: { eligible: true, legislativeCountry: 'Wales' },
    notes: [
      'N119 WALES 3(b) has no tick boxes for the rent period; "month" is circled by hand.',
      'The postcode combs have seven cells, so the eight-character Cardiff postcodes are written without the space (CF116QX); expected values keep the space.',
    ],
  },
  {
    name: 'mortgage-claim', scannedOn: '2026-12-09',
    description: 'A building society claiming possession for mortgage arrears, represented by solicitors. The service must refuse it.',
    forms: england, style: 'typed', n5: mortgageN5, n119: mortgageN119,
    outcome: { eligible: false, reason: 'N5 3.1 "mortgage arrears" is ticked; mortgage possession claims are not in the service.' },
    notes: ['A real mortgage claim attaches N120, not N119; the N119 here is filled as a lender who used the wrong form would.'],
  },
];
