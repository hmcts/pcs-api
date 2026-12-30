import { LD_FLAGS, whenLdFlag } from '@utils/actions/custom-actions/launchDarkly.action';

export const home =
  {
    title: 'Create a case - HM Courts & Tribunals Service - GOV.UK',
    mainHeader: 'Case list',
    caseListTab: 'Case list',
    createCaseTab: 'Create case',
    noticeOfChangeTab: 'Notice of change',
    findCaseTab: 'Find case',
    findButton: 'Find',
    caseReferenceSearchLabel: '16-digit case reference:',
    caseParties: 'Case Parties',
    globalSearchTab: 'Search',
    caseNotes: 'Notes',
    caseSummary: 'Summary',
    caseDetails: 'Case Details',
    caseFileView: 'Case File View',
    judicialNotes: 'Judicial Notes',
    messagesTab: 'Messages',
    caseFileFolders: ['Appeals','Applications','Orders and Notice of Hearings','Hearing documents','Property documents','Evidence','Statements of case','Correspondence','Uncategorised documents',
      whenLdFlag(LD_FLAGS.BAILIFF_MANAGEMENT, { on: ['Enforcement'], off: [] })],
    caseListTableHeader: ['Case number','Date issued','Claimant names','Defendant names','Postcode','State'],
    tasks: 'Tasks',
    signOutButton: 'Sign out',
    saveForLater: 'Save For Later',
    claimDetailsText: 'Claim details',
    addNewButton: 'Add new',
  };
