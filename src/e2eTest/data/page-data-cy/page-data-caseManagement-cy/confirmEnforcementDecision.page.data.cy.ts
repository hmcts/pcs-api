export const confirmEnforcementDecision = (testTitle: string) => ({
  mainHeader: ``,
  decisionHiddenText: testTitle.toLowerCase().includes('reject') ? `` : ``,
  whatHappensNextHeader: ``,
  noticeParagraph: testTitle.toLowerCase().includes('reject') ? `` : ``,
  writOrWarrantParagraph: testTitle.toLowerCase().includes('accept') ? `` : ``,
  closeAndReturnToCaseDetailsButton: ``,
});
