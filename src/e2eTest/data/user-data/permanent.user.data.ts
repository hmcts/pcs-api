export const user = {
  claimantSolicitor:  {
    email: 'pcs-solicitor-user01@test.com',
    password: process.env.IDAM_PCS_USER_PASSWORD,
    uid: process.env.PCS_SOLICITOR_AUTOMATION_UID
  },
  defendantSolicitor:  {
    email: 'pcs-org1-solicitor2@test.com',
    password: process.env.IDAM_PCS_USER_PASSWORD,
    orgName: `Possession Claim Service Org1`
  },
  caseworker:  {
    email: 'pcs-caseworker@test.com',
    password: process.env.IDAM_PCS_USER_PASSWORD
  },
  staffAdmin:  {
    email: 'pcs-ctsc-admin-01@justice.gov.uk',
    password: process.env.IDAM_PCS_USER_PASSWORD
  },
  hearingCenterAdmin:  {
    email: 'pcs-hearing-centre-administrator-01@justice.gov.uk',
    password: process.env.IDAM_PCS_USER_PASSWORD,
    userName: 'pcs hearing centre administrator first'
  },
  defendantSolicitor2:  {
    email: 'pcs-defendant-solicitor2@test.com',
    password: process.env.IDAM_PCS_USER_PASSWORD,
  },
  hearingCenterAdminWales:  {
    email: 'pcs-hearing-centre-wales1@hmcts.net',
    password: process.env.IDAM_PCS_USER_PASSWORD
  },
  claimantSolicitorForGATest:  {
    email: 'pcs.solicitor.orguser3@test.com',
    password: process.env.IDAM_PCS_USER_PASSWORD,
    uid: process.env.PCS_SOLICITOR_AUTOMATION_UID
  },

  claimantSolicitor1ForGATest:  {
    email: 'pcs.solicitor.orguser4@test.com',
    password: process.env.IDAM_PCS_USER_PASSWORD,
    uid: process.env.PCS_SOLICITOR_AUTOMATION_UID
  },
  claimantSolicitorOrg2ForGATest:  {
    email: 'pcs.solicitor.org2user3@test.com',
    password: process.env.IDAM_PCS_USER_PASSWORD,
    uid: process.env.PCS_SOLICITOR_AUTOMATION_UID
  },
  localAuthorityOrg1Usr1:  {
    email: 'pcs.local.auth1user1@test.com',
    password: process.env.IDAM_PCS_USER_PASSWORD
  },
  localAuthorityOrg1Usr2:  {
    email: 'pcs.local.auth2user2@test.com',
    password: process.env.IDAM_PCS_USER_PASSWORD
  },
  localAuthorityOrg2Usr1:  {
    email: 'pcs.local.authuser3@test.com',
    password: process.env.IDAM_PCS_USER_PASSWORD
  },
  otherRealEstateActivitiesOrg1Usr1: {
    email: 'pcs.other.re.orguser3@test.com',
    password: process.env.IDAM_PCS_USER_PASSWORD
  },
  otherRealEstateActivitiesOrg1Usr2: {
    email: 'pcs.other.re.orguser4@test.com',
    password: process.env.IDAM_PCS_USER_PASSWORD
  },
  otherRealEstateActivitiesOrg2Usr1: {
    email: 'pcs.other.re.org2user1@test.com',
    password: process.env.IDAM_PCS_USER_PASSWORD
  },
  otherPropertyAndConstructionOrg1Usr1: {
    email: 'pcs.other.prop.orguser3@test.com',
    password: process.env.IDAM_PCS_USER_PASSWORD
  },
  otherPropertyAndConstructionOrg1Usr2: {
    email: 'pcs.other.prop.orguser4@test.com',
    password: process.env.IDAM_PCS_USER_PASSWORD
  },
  otherNotForProfitOrg1Usr1: {
    email: 'pcs.other.notprofit.orguser3@test.com',
    password: process.env.IDAM_PCS_USER_PASSWORD
  },
  otherNotForProfitOrg1Usr2: {
    email: 'pcs.other.notprofit.orguser4@test.com',
    password: process.env.IDAM_PCS_USER_PASSWORD
  },
  otherCharityAndVoluntaryWorkOrg1Usr1: {
    email: 'pcs.other.charity.orguser3@test.com',
    password: process.env.IDAM_PCS_USER_PASSWORD
  },
  otherCharityAndVoluntaryWorkOrg1Usr2: {
    email: 'pcs.other.charity.orguser4@test.com',
    password: process.env.IDAM_PCS_USER_PASSWORD
  },
    judicialJudgeUser: {
    email: 'chieficcjudge.nichols@ejudiciary.net',
    password: process.env.IDAM_PCS_USER_PASSWORD,
    org:  'Chief Insolvency and Companies Court',
    name : 'Kenneth Nichols',
    court: 'Central London County Court',
    location: 'Central London'
  },
  bailiffAdmin: {
    email: 'pcs-bailif-admin-test@hmcts.net',
    password: process.env.IDAM_PCS_USER_PASSWORD
  },
};
