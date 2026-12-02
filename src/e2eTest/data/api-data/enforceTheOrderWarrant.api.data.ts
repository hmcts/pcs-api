import { generateRandomFirstAndLastNames } from "@utils/common/userData.utils";

const names = generateRandomFirstAndLastNames({
countOfFirstNamesToGenerate: 3,
countOfLastNamesToGenerate: 3,
});
console.log(`${names.firstNames[0]} ${names.lastNames[0]}<br>\n${names.firstNames[1]} ${names.lastNames[1]}<br>\n${names.firstNames[2]} ${names.lastNames[2]}<br>`)

export const enforceWarrantApiData = {
  enforceCaseEventName: 'enforceTheOrder',
  enforceCasePayloadYesJourney: {
    chooseEnforcementType: {
      value: {
        code: "WARRANT",
        label: "Warrant of possession"
      },
      valueCode: "WARRANT"
    },
    formattedDefendantNames: `${names.firstNames[0]} ${names.lastNames[0]}<br>\n${names.firstNames[1]} ${names.lastNames[1]}<br>\n${names.firstNames[2]} ${names.lastNames[2]}<br>`,
    formattedPropertyAddress: "2 Second Avenue<br>Oxford Street<br>London<br>W3 7RX",
    hasUnsubmittedEnforcementData: "Yes",
    warrantFeeAmount: "£152",
    writFeeAmount: "£82",
    warrantCorrectNameAndAddress: "YES",
    warrantDefendantInBreathingSpace: "NO",
    warrantDefendantMissedPayments: "YES",
    warrantDefendantsDOBKnown: "YES",
    warrantDefendantsDOBDetails: "test input",
    warrantShowPeopleWhoWillBeEvictedPage: "Yes",
    warrantEvictEveryone: "YES",
    warrantAnyRiskToBailiff: "YES",
    warrantEnforcementRiskCategories: [
      "VIOLENT_OR_AGGRESSIVE",
      "FIREARMS_POSSESSION",
      "CRIMINAL_OR_ANTISOCIAL",
      "VERBAL_OR_WRITTEN_THREATS",
      "PROTEST_GROUP_MEMBER",
      "AGENCY_VISITS",
      "AGGRESSIVE_ANIMALS"
    ],
    warrantEnforcementCriminalDetails : "Criminal details",
    warrantEnforcementDogsOrOtherAnimalsDetails : "Violent animals",
    warrantEnforcementFirearmsDetails: "Fire arms",
    warrantEnforcementPoliceOrSocialServicesDetails:"Police visit",
    warrantEnforcementVerbalOrWrittenThreatsDetails: "Verbal threats",
    warrantEnforcementViolentDetails: "test",
    warrantEnforcementProtestGroupMemberDetails: "group",
    vulnerablePeoplePresent: "YES",
    vulnerableAdultsChildren: {
      vulnerableCategory: "VULNERABLE_ADULTS",
      vulnerableReasonText: "User input on vulnerable adults"
    },
    warrantIsDifficultToAccessProperty: "YES",
    warrantClarificationOnAccessDifficultyText: "User input informing the difficulties accessing the property",
    warrantAdditionalInformationSelect: "YES",
    warrantAdditionalInformationDetails: "Tell us anything else that could help with the eviction",
    warrantAmountOwed: "1200",
    warrantAreLegalCostsToBeClaimed: "YES",
    warrantAmountOfLegalCosts: "1300",
    warrantHaveLandRegistryFeesBeenPaid: "YES",
    warrantAmountOfLandRegistryFees: "1400",
    warrantRepaymentChoice: "ALL",
    warrantEnforcementLanguageUsed: "ENGLISH",
    warrantIsSuspendedOrder: "YES",
    warrantOfRestitutionInfoText: "",
    warrantCertification: [
      "CERTIFY"
    ],
    warrantCompletedBy: "CLAIMANT",
    warrantAgreementClaimant: [
      "BELIEVE_TRUE"
    ],
    warrantFullNameParty: "Full name",
    warrantPositionParty: "Position or office held"

  },
  enforceCasePayloadNoJourney: {
    chooseEnforcementType: {
      value: {
        code: "WARRANT",
        label: "Warrant of possession"
      },
      list_items: [
        {
          code: "WARRANT",
          label: "Warrant of possession"
        },
        {
          code: "WRIT",
          label: "Writ of possession"
        },
        {
          code: "WARRANT_OF_RESTITUTION",
          label: "Warrant of restitution"
        }
      ],
      valueCode: "WARRANT"
    },
    warrantFeeAmount: "£148",
    writFeeAmount: "£80",
    warrantCorrectNameAndAddress: "YES",
    warrantDefendantsDOBKnown: "NO",
    warrantDefendantsDOBDetails: "tewt",
    warrantShowPeopleWhoWillBeEvictedPage: "NO",
    warrantEvictEveryone: "NO",
    warrantAnyRiskToBailiff: "NO",
    warrantEnforcementRiskCategories: [
      "PROTEST_GROUP_MEMBER"
    ],
    warrantEnforcementProtestGroupMemberDetails: "group",
    vulnerablePeoplePresent: "NO",
    warrantIsDifficultToAccessProperty: "NO",
    warrantClarificationOnAccessDifficultyText: "Explain why it’s difficult to access the property",
    warrantAdditionalInformationSelect: "NO",
    warrantAdditionalInformationDetails: "Tell us anything else that could help with the eviction",
    warrantAmountOwed: "1200",
    warrantAreLegalCostsToBeClaimed: "YES",
    warrantAmountOfLegalCosts: "1300",
    warrantHaveLandRegistryFeesBeenPaid: "YES",
    warrantAmountOfLandRegistryFees: "1400",
    warrantRepaymentChoice: "ALL",
    warrantEnforcementLanguageUsed: "ENGLISH",
    warrantIsSuspendedOrder: "YES",
    warrantCertification: [
      "CERTIFY"
    ],
    warrantCompletedBy: "CLAIMANT",
    warrantAgreementClaimant: [
      "BELIEVE_TRUE"
    ],
    warrantFullNameParty: "Full name",
    warrantPositionParty: "Position or office held"

  },
  enforceCaseApiEndPoint: () =>
    `/cases/${process.env.CASE_NUMBER}/events`,
}
