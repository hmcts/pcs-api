import { LD_FLAGS, whenLdFlag } from '@utils/actions/custom-actions/launchDarkly.action';

export const home =
  {
    title: '',
    mainHeader: 'Rhestr achosion',
    caseListTab: 'Rhestr achosion',
    createCaseTab: 'Creu achos',
    noticeOfChangeTab: 'Hysbysiad o newid',
    findCaseTab: 'Dod o hyd i achos',
    findButton: '',
    caseReferenceSearchLabel: '',
    caseParties: 'Partïon Achos',
    globalSearchTab: '',
    caseNotes: '',
    caseSummary: 'Crynodeb',
    caseDetails: 'Manylion yr Achos',
    caseFileView: 'Gweld Ffeil yr Achos',
    judicialNotes: '',
    messagesTab: '',
    caseFileFolders: ['Appeals','Applications','Orders and Notice of Hearings','Hearing documents','Property documents','Evidence','Statements of case','Correspondence','Uncategorised documents',
      whenLdFlag(LD_FLAGS.BAILIFF_MANAGEMENT, { on: ['Enforcement'], off: [] })],
    caseListTableHeader: ['Rhif yr achos','Dyddiad cyhoeddi',"Enwau'r hawlydd","Enwau'r diffynnydd",'Cod post','Cyflwr'],
    tasks: '',
    signOutButton: 'Allgofnodi',
    saveForLater: 'Cadw at hwyrach ymlaen',
    cymraegLink: 'Cymraeg',
    englishLink: 'English',
  };
