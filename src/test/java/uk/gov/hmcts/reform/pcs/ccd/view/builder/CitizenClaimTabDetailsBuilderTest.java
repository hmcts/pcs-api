package uk.gov.hmcts.reform.pcs.ccd.view.builder;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.CitizenClaimRentProofType;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.LanguageUsed;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServiceMethod;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.details.CaseDetailsTab;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.details.ClaimTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.details.ClaimantContactTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.details.StatementOfTruthTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.shared.ClaimantInformationTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.details.NoticeServiceMethodTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.details.NoticeTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.shared.RentArrearsTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.summary.SummaryTab;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.NoticeOfPossessionEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.NoticeServiceMethodEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.RentArrearsEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.StatementOfTruthEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.ContactPreferencesEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyRole;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.lenient;
import static uk.gov.hmcts.reform.pcs.ccd.view.CaseDetailsTabUtil.NO_ANSWER;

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

    private NoticeOfPossessionEntity servedByPostAndEmail() {
        NoticeOfPossessionEntity notice = NoticeOfPossessionEntity.builder()
            .noticeServed(YesOrNo.YES)
            .noticeType("Notice seeking possession")
            .servingMethod(NoticeServiceMethod.FIRST_CLASS_POST)
            .noticeDate(LocalDate.of(2026, 8, 1))
            .build();
        notice.addServiceMethod(NoticeServiceMethodEntity.builder()
                                    .method(NoticeServiceMethod.FIRST_CLASS_POST)
                                    .servedDate(LocalDate.of(2026, 8, 1)).displayOrder(1).build());
        notice.addServiceMethod(NoticeServiceMethodEntity.builder()
                                    .method(NoticeServiceMethod.EMAIL).servedDate(LocalDate.of(2026, 8, 3))
                                    .details("tom@example.com").displayOrder(2).build());
        claim.setNoticeOfPossession(notice);
        return notice;
    }

    @Test
    void shouldListEveryNoticeMethodAndTheEnglandNoticeType() {
        flag(true);
        servedByPostAndEmail();
        NoticeTabDetails tab = NoticeTabDetails.builder().noticeServed("Yes").noticeDate("1 August 2026").build();

        underTest.addNoticeDetails(tab, pcsCaseEntity);

        assertThat(tab.getTypeOfNoticeServed()).isEqualTo("Notice seeking possession");
        assertThat(tab.getNoticeServiceMethods())
            .extracting(ListValue::getValue)
            .extracting(NoticeServiceMethodTabDetails::getMethod, NoticeServiceMethodTabDetails::getDateServed,
                        NoticeServiceMethodTabDetails::getDetails)
            .containsExactly(
                tuple(NoticeServiceMethod.FIRST_CLASS_POST.getLabel(), "1 August 2026", null),
                tuple(NoticeServiceMethod.EMAIL.getLabel(), "3 August 2026", "tom@example.com"));
    }

    @Test
    void shouldShowTheNoticeDateOfAMethodExUiRecordsATimeFor() {
        flag(true);
        claim.setNoticeOfPossession(NoticeOfPossessionEntity.builder()
                                        .noticeServed(YesOrNo.YES)
                                        .servingMethod(NoticeServiceMethod.EMAIL)
                                        .noticeDate(LocalDate.of(2026, 8, 3))
                                        .noticeDetails("tom@example.com")
                                        .build());
        NoticeTabDetails tab = NoticeTabDetails.builder()
            .noticeServed("Yes").noticeMethod(NoticeServiceMethod.EMAIL.getLabel()).noticeDate(NO_ANSWER).build();

        underTest.addNoticeDetails(tab, pcsCaseEntity);

        assertThat(tab.getNoticeDate()).isEqualTo("3 August 2026");
    }

    @Test
    void shouldKeepTheDateAndTimeExUiRecorded() {
        flag(true);
        claim.setNoticeOfPossession(NoticeOfPossessionEntity.builder()
                                        .noticeServed(YesOrNo.YES)
                                        .servingMethod(NoticeServiceMethod.EMAIL)
                                        .noticeDateTime(LocalDateTime.of(2026, 8, 3, 10, 30))
                                        .build());
        NoticeTabDetails tab = NoticeTabDetails.builder().noticeServed("Yes").noticeDate("3 August 2026, 10:30:00AM")
            .build();

        underTest.addNoticeDetails(tab, pcsCaseEntity);

        assertThat(tab.getNoticeDate()).isEqualTo("3 August 2026, 10:30:00AM");
        assertThat(tab.getNoticeServiceMethods()).isNull();
        assertThat(tab.getTypeOfNoticeServed()).isNull();
    }

    @Test
    void shouldShowWhyNoticeWasNotServed() {
        flag(true);
        claim.setNoticeOfPossession(NoticeOfPossessionEntity.builder()
                                        .noticeServed(YesOrNo.NO).noticeStatement("No notice is needed").build());
        NoticeTabDetails tab = NoticeTabDetails.builder().noticeServed("No").build();

        underTest.addNoticeDetails(tab, pcsCaseEntity);

        assertThat(tab.getStatement()).isEqualTo("No notice is needed");
    }

    @Test
    void shouldAddTheRentAnswers() {
        flag(true);
        servedByPostAndEmail();
        claim.setRentArrears(RentArrearsEntity.builder()
                                 .totalRentArrears(new BigDecimal("5000.00"))
                                 .totalRentArrearsDate(LocalDate.of(2026, 11, 1))
                                 .arrearsAtNoticeDate(new BigDecimal("3750.50"))
                                 .proofType(CitizenClaimRentProofType.TABLE)
                                 .build());
        RentArrearsTabDetails tab = RentArrearsTabDetails.builder().arrearsTotal("£5000").build();

        underTest.addRentArrearsDetails(tab, pcsCaseEntity);

        assertThat(tab.getArrearsAtNoticeDate()).isEqualTo("£3750.50");
        assertThat(tab.getArrearsAtNoticeServedDate()).isEqualTo("1 August 2026");
        assertThat(tab.getArrearsTotalDate()).isEqualTo("1 November 2026");
        assertThat(tab.getProofType()).isEqualTo(CitizenClaimRentProofType.TABLE.getLabel());
    }

    @Test
    void shouldAddTheNoticeMethodsAndArrearsToTheSummary() {
        flag(true);
        servedByPostAndEmail();
        claim.setRentArrears(RentArrearsEntity.builder()
                                 .totalRentArrears(new BigDecimal("5000"))
                                 .totalRentArrearsDate(LocalDate.of(2026, 11, 1))
                                 .arrearsAtNoticeDate(new BigDecimal("3750"))
                                 .build());
        SummaryTab summary = SummaryTab.builder()
            .rentArrearsDetails(RentArrearsTabDetails.builder().arrearsTotal("£5000").build())
            .noticeDetails(uk.gov.hmcts.reform.pcs.ccd.domain.tabs.summary.NoticeTabDetails.builder()
                               .noticeServedDate("01/08/2026").build())
            .build();

        underTest.addSummaryDetails(summary, pcsCaseEntity);

        assertThat(summary.getNoticeDetails().getNoticeMethod()).isEqualTo(
            NoticeServiceMethod.FIRST_CLASS_POST.getLabel() + ", " + NoticeServiceMethod.EMAIL.getLabel());
        assertThat(summary.getNoticeDetails().getNoticeServedDate()).isEqualTo("01/08/2026");
        assertThat(summary.getRentArrearsDetails().getArrearsAtNoticeDate()).isEqualTo("£3750");
        assertThat(summary.getRentArrearsDetails().getArrearsAtNoticeServedDate()).isEqualTo("01/08/2026");
        assertThat(summary.getRentArrearsDetails().getArrearsTotalDate()).isEqualTo("01/11/2026");
        assertThat(summary.getRentArrearsDetails().getProofType()).isNull();
    }

    @Test
    void shouldGiveTheSummaryTheNoticeDateWhenItHasNone() {
        flag(true);
        claim.setNoticeOfPossession(NoticeOfPossessionEntity.builder()
                                        .noticeServed(YesOrNo.YES)
                                        .servingMethod(NoticeServiceMethod.OTHER)
                                        .noticeDate(LocalDate.of(2026, 8, 4))
                                        .build());
        SummaryTab summary = SummaryTab.builder().build();

        underTest.addSummaryDetails(summary, pcsCaseEntity);

        assertThat(summary.getNoticeDetails().getNoticeServedDate()).isEqualTo("04/08/2026");
        assertThat(summary.getNoticeDetails().getNoticeMethod()).isNull();
    }

    @Test
    void shouldChangeNothingWithTheFlagOff() {
        flag(false);
        servedByPostAndEmail();
        claim.setRentArrears(RentArrearsEntity.builder().arrearsAtNoticeDate(new BigDecimal("3750")).build());
        NoticeTabDetails notice = NoticeTabDetails.builder().noticeServed("Yes").noticeDate(NO_ANSWER).build();
        RentArrearsTabDetails rent = RentArrearsTabDetails.builder().arrearsTotal("£5000").build();
        SummaryTab summary = SummaryTab.builder().rentArrearsDetails(RentArrearsTabDetails.builder().build()).build();

        underTest.addNoticeDetails(notice, pcsCaseEntity);
        underTest.addRentArrearsDetails(rent, pcsCaseEntity);
        underTest.addSummaryDetails(summary, pcsCaseEntity);

        assertThat(notice).isEqualTo(NoticeTabDetails.builder().noticeServed("Yes").noticeDate(NO_ANSWER).build());
        assertThat(rent).isEqualTo(RentArrearsTabDetails.builder().arrearsTotal("£5000").build());
        assertThat(summary).isEqualTo(SummaryTab.builder()
                                          .rentArrearsDetails(RentArrearsTabDetails.builder().build()).build());
    }

    @Test
    void shouldChangeNothingForAWalesCaseNotMadeByACitizen() {
        flag(true);
        pcsCaseEntity.setLegislativeCountry(LegislativeCountry.WALES);
        claim.setClaimantType(ClaimantType.COMMUNITY_LANDLORD);
        claimCreator(null, "ORG1");
        servedByPostAndEmail();
        NoticeTabDetails notice = NoticeTabDetails.builder().noticeServed("Yes").build();
        SummaryTab summary = SummaryTab.builder().build();

        underTest.addNoticeDetails(notice, pcsCaseEntity);
        underTest.addSummaryDetails(summary, pcsCaseEntity);

        assertThat(notice).isEqualTo(NoticeTabDetails.builder().noticeServed("Yes").build());
        assertThat(summary).isEqualTo(SummaryTab.builder().build());
    }

    @Test
    void shouldAddTheCitizenAnswersToAWalesCaseMadeByACitizen() {
        flag(true);
        pcsCaseEntity.setLegislativeCountry(LegislativeCountry.WALES);
        servedByPostAndEmail();
        SummaryTab summary = SummaryTab.builder().build();

        underTest.addSummaryDetails(summary, pcsCaseEntity);

        assertThat(summary.getNoticeDetails().getNoticeMethod())
            .isEqualTo(NoticeServiceMethod.FIRST_CLASS_POST.getLabel() + ", " + NoticeServiceMethod.EMAIL.getLabel());
    }

    @Test
    void shouldCopeWithACaseWithoutAClaim() {
        flag(true);
        pcsCaseEntity.setClaims(new ArrayList<>());
        NoticeTabDetails notice = NoticeTabDetails.builder().noticeServed("Yes").build();
        RentArrearsTabDetails rent = RentArrearsTabDetails.builder().build();
        SummaryTab summary = SummaryTab.builder().build();

        underTest.addNoticeDetails(notice, pcsCaseEntity);
        underTest.addRentArrearsDetails(rent, pcsCaseEntity);
        underTest.addSummaryDetails(summary, pcsCaseEntity);

        assertThat(notice).isEqualTo(NoticeTabDetails.builder().noticeServed("Yes").build());
        assertThat(rent).isEqualTo(RentArrearsTabDetails.builder().build());
        assertThat(summary).isEqualTo(SummaryTab.builder().build());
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

        underTest.addSummaryDetails(summary, pcsCaseEntity);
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
        underTest.addSummaryDetails(summary, pcsCaseEntity);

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
    void shouldChangeNothingForAWalesLegalRepresentativePrivateLandlordClaim() {
        flag(true);
        pcsCaseEntity.setLegislativeCountry(LegislativeCountry.WALES);
        claimCreator(null, "ORG1");
        servedByPostAndEmail();
        NoticeTabDetails notice = NoticeTabDetails.builder().noticeServed("Yes").build();
        SummaryTab summary = SummaryTab.builder().build();

        underTest.addNoticeDetails(notice, pcsCaseEntity);
        underTest.addSummaryDetails(summary, pcsCaseEntity);

        assertThat(notice).isEqualTo(NoticeTabDetails.builder().noticeServed("Yes").build());
        assertThat(summary).isEqualTo(SummaryTab.builder().build());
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
}
