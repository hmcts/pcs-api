package uk.gov.hmcts.reform.pcs.ccd.view.builder;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.LanguageUsed;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.details.CaseDetailsTab;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.details.ClaimTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.details.ClaimantContactTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.details.StatementOfTruthTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.shared.ClaimantInformationTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.summary.SummaryTab;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.StatementOfTruthEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ContactPreferencesEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;

@ExtendWith(MockitoExtension.class)
class CitizenClaimTabDetailsBuilderTest {

    @Mock
    private FeatureToggleService featureToggleService;

    private CitizenClaimTabDetailsBuilder underTest;
    private PcsCaseEntity pcsCaseEntity;
    private ClaimEntity claim;

    @BeforeEach
    void setUp() {
        underTest = new CitizenClaimTabDetailsBuilder(featureToggleService);
        pcsCaseEntity = new PcsCaseEntity();
        pcsCaseEntity.setLegislativeCountry(LegislativeCountry.ENGLAND);
        pcsCaseEntity.setParties(new HashSet<>());
        claimCreator("citizen-idam-id", null);
        claim = ClaimEntity.builder().claimantType(ClaimantType.PRIVATE_LANDLORD).pcsCase(pcsCaseEntity).build();
        pcsCaseEntity.setClaims(new ArrayList<>(List.of(claim)));
    }

    private void claimCreator(String idamId, String organisationId) {
        pcsCaseEntity.getParties().clear();
        pcsCaseEntity.addParty(PartyEntity.builder()
                                   .idamId(idamId)
                                   .organisationId(organisationId)
                                   .claimCreator(true)
                                   .build());
    }

    private void flag(boolean enabled) {
        lenient().when(featureToggleService.isEnabled(FeatureFlag.PRIVATE_LANDLORD_MAKE_A_CLAIM))
            .thenReturn(enabled);
    }

    private PartyEntity claimant(String name) {
        PartyEntity party = new PartyEntity();
        party.setOrgName(name);
        claim.addParty(party, PartyRole.CLAIMANT);
        return party;
    }

    @Test
    void shouldListEveryClaimantInTheSummaryAndDetailsTabs() {
        flag(true);
        claimant("Jane Landlord");
        claimant("Joe Landlord");
        claimant("Jill Landlord");
        SummaryTab summary = SummaryTab.builder()
            .claimantDetails(ClaimantInformationTabDetails.builder().claimantName("Jane Landlord").build())
            .build();
        CaseDetailsTab details = CaseDetailsTab.builder()
            .claimantInformation(ClaimantInformationTabDetails.builder().claimantName("Jane Landlord").build())
            .build();

        underTest.addSummaryOtherClaimantNames(summary, pcsCaseEntity);
        underTest.addCaseDetails(details, pcsCaseEntity);

        assertThat(summary.getClaimantDetails().getOtherClaimantNames()).isEqualTo("Joe Landlord, Jill Landlord");
        assertThat(details.getClaimantInformation().getOtherClaimantNames())
            .isEqualTo("Joe Landlord, Jill Landlord");
    }

    @Test
    void shouldShowTheFirstClaimantsContactPreferencesAndTextNumber() {
        flag(true);
        PartyEntity first = claimant("Jane Landlord");
        first.setTextMessageNumber("07700 900123");
        first.setContactPreferences(ContactPreferencesEntity.builder()
                                        .contactByEmail(VerticalYesNo.YES)
                                        .contactByPost(VerticalYesNo.YES)
                                        .contactByText(VerticalYesNo.YES)
                                        .build());
        CaseDetailsTab details = CaseDetailsTab.builder()
            .claimantContactDetails(ClaimantContactTabDetails.builder().emailAddress("jane@example.com").build())
            .build();

        underTest.addCaseDetails(details, pcsCaseEntity);

        ClaimantContactTabDetails contact = details.getClaimantContactDetails();
        assertThat(contact.getContactByEmail()).isEqualTo("Yes");
        assertThat(contact.getContactByPost()).isEqualTo("Yes");
        assertThat(contact.getContactByText()).isEqualTo("Yes");
        assertThat(contact.getTextMessageNumber()).isEqualTo("07700 900123");
    }

    @Test
    void shouldLeaveTheTextNumberOutWhenTheClaimantDoesNotWantTexts() {
        flag(true);
        PartyEntity first = claimant("Jane Landlord");
        first.setTextMessageNumber("07700 900123");
        first.setContactPreferences(ContactPreferencesEntity.builder()
                                        .contactByEmail(VerticalYesNo.YES)
                                        .contactByText(VerticalYesNo.NO)
                                        .build());
        CaseDetailsTab details = CaseDetailsTab.builder()
            .claimantContactDetails(ClaimantContactTabDetails.builder().build())
            .build();

        underTest.addCaseDetails(details, pcsCaseEntity);

        assertThat(details.getClaimantContactDetails().getContactByText()).isEqualTo("No");
        assertThat(details.getClaimantContactDetails().getTextMessageNumber()).isNull();
    }

    @Test
    void shouldShowTheStatementOfTruthAndLanguageUsed() {
        flag(true);
        claim.setLanguageUsed(LanguageUsed.ENGLISH_AND_WELSH);
        claim.setStatementOfTruth(StatementOfTruthEntity.builder()
                                      .fullName("Jane Landlord")
                                      .positionHeld("Owner")
                                      .completedDate(LocalDateTime.of(2026, 11, 6, 10, 0))
                                      .build());
        CaseDetailsTab details = CaseDetailsTab.builder()
            .claimDetails(ClaimTabDetails.builder().claimantType("Private landlord").build())
            .build();

        underTest.addCaseDetails(details, pcsCaseEntity);

        assertThat(details.getClaimDetails().getLanguageUsed()).isEqualTo(LanguageUsed.ENGLISH_AND_WELSH.getLabel());
        assertThat(details.getStatementOfTruthDetails()).isEqualTo(StatementOfTruthTabDetails.builder()
            .fullName("Jane Landlord").positionHeld("Owner").dateSigned("6 November 2026").build());
    }

    @Test
    void shouldLeaveTheDetailsAndSummaryTabsAloneForALegalRepresentativeClaim() {
        flag(true);
        claim.setClaimantType(ClaimantType.PROVIDER_OF_SOCIAL_HOUSING);
        claimCreator(null, "ORG1");
        claim.setLanguageUsed(LanguageUsed.ENGLISH);
        claim.setStatementOfTruth(StatementOfTruthEntity.builder().fullName("A Solicitor").build());
        claimant("Org one");
        claimant("Org two");
        CaseDetailsTab details = CaseDetailsTab.builder()
            .claimDetails(ClaimTabDetails.builder().build())
            .claimantInformation(ClaimantInformationTabDetails.builder().claimantName("Org one").build())
            .claimantContactDetails(ClaimantContactTabDetails.builder().build())
            .build();
        SummaryTab summary = SummaryTab.builder()
            .claimantDetails(ClaimantInformationTabDetails.builder().claimantName("Org one").build())
            .build();

        underTest.addCaseDetails(details, pcsCaseEntity);
        underTest.addSummaryOtherClaimantNames(summary, pcsCaseEntity);

        assertThat(details).isEqualTo(CaseDetailsTab.builder()
            .claimDetails(ClaimTabDetails.builder().build())
            .claimantInformation(ClaimantInformationTabDetails.builder().claimantName("Org one").build())
            .claimantContactDetails(ClaimantContactTabDetails.builder().build())
            .build());
        assertThat(summary.getClaimantDetails().getOtherClaimantNames()).isNull();
    }

    @Test
    void shouldLeaveTheDetailsTabAloneWithTheFlagOff() {
        flag(false);
        claimant("Jane Landlord");
        claimant("Joe Landlord");
        CaseDetailsTab details = CaseDetailsTab.builder()
            .claimantInformation(ClaimantInformationTabDetails.builder().claimantName("Jane Landlord").build())
            .build();

        underTest.addCaseDetails(details, pcsCaseEntity);

        assertThat(details.getClaimantInformation().getOtherClaimantNames()).isNull();
    }

    @Test
    void shouldLeaveTheDetailsTabAloneForALegalRepresentativePrivateLandlordClaim() {
        flag(true);
        claimCreator(null, "ORG1");
        claim.setLanguageUsed(LanguageUsed.ENGLISH);
        claim.setStatementOfTruth(StatementOfTruthEntity.builder().fullName("A Solicitor").build());
        claimant("Jane Landlord");
        claimant("Joe Landlord");
        CaseDetailsTab details = CaseDetailsTab.builder()
            .claimDetails(ClaimTabDetails.builder().build())
            .claimantInformation(ClaimantInformationTabDetails.builder().claimantName("Jane Landlord").build())
            .build();

        underTest.addCaseDetails(details, pcsCaseEntity);

        assertThat(details).isEqualTo(CaseDetailsTab.builder()
            .claimDetails(ClaimTabDetails.builder().build())
            .claimantInformation(ClaimantInformationTabDetails.builder().claimantName("Jane Landlord").build())
            .build());
    }

    @Test
    void shouldShowTheCitizenAnswersOfAWalesClaimMadeByACitizen() {
        flag(true);
        pcsCaseEntity.setLegislativeCountry(LegislativeCountry.WALES);
        claim.setLanguageUsed(LanguageUsed.ENGLISH);
        claimant("Jane Landlord");
        claimant("Joe Landlord");
        CaseDetailsTab details = CaseDetailsTab.builder()
            .claimDetails(ClaimTabDetails.builder().build())
            .claimantInformation(ClaimantInformationTabDetails.builder().claimantName("Jane Landlord").build())
            .build();

        underTest.addCaseDetails(details, pcsCaseEntity);

        assertThat(details.getClaimDetails().getLanguageUsed()).isEqualTo(LanguageUsed.ENGLISH.getLabel());
        assertThat(details.getClaimantInformation().getOtherClaimantNames()).isEqualTo("Joe Landlord");
    }

    @Test
    void shouldLeaveTheDetailsTabAloneForAWalesLegalRepresentativeClaim() {
        flag(true);
        pcsCaseEntity.setLegislativeCountry(LegislativeCountry.WALES);
        claim.setClaimantType(ClaimantType.COMMUNITY_LANDLORD);
        claimCreator(null, "ORG1");
        claim.setLanguageUsed(LanguageUsed.ENGLISH);
        claimant("Jane Landlord");
        claimant("Joe Landlord");
        CaseDetailsTab details = CaseDetailsTab.builder()
            .claimDetails(ClaimTabDetails.builder().build())
            .claimantInformation(ClaimantInformationTabDetails.builder().claimantName("Jane Landlord").build())
            .build();
        SummaryTab summary = SummaryTab.builder()
            .claimantDetails(ClaimantInformationTabDetails.builder().claimantName("Jane Landlord").build())
            .build();

        underTest.addCaseDetails(details, pcsCaseEntity);
        underTest.addSummaryOtherClaimantNames(summary, pcsCaseEntity);

        assertThat(details.getClaimDetails().getLanguageUsed()).isNull();
        assertThat(details.getClaimantInformation().getOtherClaimantNames()).isNull();
        assertThat(summary.getClaimantDetails().getOtherClaimantNames()).isNull();
    }
}
