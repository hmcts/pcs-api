package uk.gov.hmcts.reform.pcs.ccd.view.builder;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServedDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServiceMethod;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.WalesNoticeDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.details.NoticeServiceMethodTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.details.NoticeTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.NoticeOfPossessionEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.NoticeServiceMethodEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringList;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;
import uk.gov.hmcts.reform.pcs.ccd.view.UploadTimestampProvider;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static uk.gov.hmcts.reform.pcs.ccd.view.CaseDetailsTabUtil.NO_ANSWER;

@ExtendWith(MockitoExtension.class)
class NoticeDetailsBuilderRecordedNoticeTest {

    @Mock
    private FeatureToggleService featureToggleService;

    private NoticeDetailsBuilder underTest;
    private PcsCaseEntity pcsCaseEntity;
    private ClaimEntity claim;

    @BeforeEach
    void setUp() {
        underTest = new NoticeDetailsBuilder(mock(UploadTimestampProvider.class), featureToggleService);
        pcsCaseEntity = new PcsCaseEntity();
        pcsCaseEntity.setParties(new HashSet<>());
        pcsCaseEntity.addParty(PartyEntity.builder().idamId("citizen").claimCreator(true).build());
        claim = ClaimEntity.builder().claimantType(ClaimantType.PRIVATE_LANDLORD).pcsCase(pcsCaseEntity).build();
        pcsCaseEntity.setClaims(new ArrayList<>(List.of(claim)));
        flag(true);
    }

    private void flag(boolean enabled) {
        lenient().when(featureToggleService.isEnabled(FeatureFlag.PRIVATE_LANDLORD_MAKE_A_CLAIM))
            .thenReturn(enabled);
    }

    private void legalRep() {
        pcsCaseEntity.getParties().clear();
        pcsCaseEntity.addParty(PartyEntity.builder().organisationId("ORG1").claimCreator(true).build());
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

    private static PCSCase claimServedBy(NoticeServiceMethod method, LocalDate postedDate) {
        return PCSCase.builder()
            .legislativeCountry(LegislativeCountry.ENGLAND)
            .noticeServed(YesOrNo.YES)
            .noticeServedDetails(NoticeServedDetails.builder().serviceMethod(method).postedDate(postedDate).build())
            .build();
    }

    private static PCSCase privateLandlordCase(LegislativeCountry country) {
        return PCSCase.builder()
            .legislativeCountry(country)
            .claimantType(DynamicStringList.builder()
                              .value(DynamicStringListElement.builder()
                                         .code(ClaimantType.PRIVATE_LANDLORD.name())
                                         .label(ClaimantType.PRIVATE_LANDLORD.getLabel()).build())
                              .build())
            .claimantTypePrivateLandlord(YesOrNo.YES)
            .build();
    }

    @Test
    void shouldListEveryNoticeMethodAndTheEnglandNoticeTypeForACitizenClaim() {
        servedByPostAndEmail();
        PCSCase pcsCase = claimServedBy(NoticeServiceMethod.FIRST_CLASS_POST, LocalDate.of(2026, 8, 1));

        NoticeTabDetails tab = underTest.buildNoticeTabDetails(pcsCase, pcsCaseEntity);

        assertThat(tab.getTypeOfNoticeServed()).isEqualTo("Notice seeking possession");
        assertThat(tab.getNoticeDate()).isEqualTo("1 August 2026");
        assertThat(tab.getNoticeServiceMethods())
            .extracting(ListValue::getValue)
            .extracting(NoticeServiceMethodTabDetails::getMethod, NoticeServiceMethodTabDetails::getDateServed,
                        NoticeServiceMethodTabDetails::getDetails)
            .containsExactly(
                tuple(NoticeServiceMethod.FIRST_CLASS_POST.getLabel(), "1 August 2026", null),
                tuple(NoticeServiceMethod.EMAIL.getLabel(), "3 August 2026", "tom@example.com"));
    }

    @Test
    void shouldListEveryNoticeMethodWhenNoMethodIsRecordedByExUi() {
        legalRep();
        claim.setClaimantType(ClaimantType.PROVIDER_OF_SOCIAL_HOUSING);
        servedByPostAndEmail();
        PCSCase pcsCase = PCSCase.builder().legislativeCountry(LegislativeCountry.ENGLAND)
            .noticeServed(YesOrNo.YES).build();

        NoticeTabDetails tab = underTest.buildNoticeTabDetails(pcsCase, pcsCaseEntity);

        assertThat(tab.getNoticeServiceMethods()).hasSize(2);
        assertThat(tab.getTypeOfNoticeServed()).isEqualTo("Notice seeking possession");
    }

    @Test
    void shouldShowTheNoticeDateOfAMethodExUiRecordsATimeFor() {
        claim.setNoticeOfPossession(NoticeOfPossessionEntity.builder()
                                        .noticeServed(YesOrNo.YES)
                                        .servingMethod(NoticeServiceMethod.EMAIL)
                                        .noticeDate(LocalDate.of(2026, 8, 3))
                                        .noticeDetails("tom@example.com")
                                        .build());
        PCSCase pcsCase = PCSCase.builder()
            .legislativeCountry(LegislativeCountry.ENGLAND)
            .noticeServed(YesOrNo.YES)
            .noticeServedDetails(NoticeServedDetails.builder().serviceMethod(NoticeServiceMethod.EMAIL).build())
            .build();

        NoticeTabDetails tab = underTest.buildNoticeTabDetails(pcsCase, pcsCaseEntity);

        assertThat(tab.getNoticeDate()).isEqualTo("3 August 2026");
    }

    @Test
    void shouldKeepTheDateAndTimeExUiRecorded() {
        claim.setNoticeOfPossession(NoticeOfPossessionEntity.builder()
                                        .noticeServed(YesOrNo.YES)
                                        .servingMethod(NoticeServiceMethod.EMAIL)
                                        .noticeDateTime(LocalDateTime.of(2026, 8, 3, 10, 30))
                                        .noticeDate(LocalDate.of(2026, 8, 3))
                                        .build());
        PCSCase pcsCase = PCSCase.builder()
            .legislativeCountry(LegislativeCountry.ENGLAND)
            .noticeServed(YesOrNo.YES)
            .noticeServedDetails(NoticeServedDetails.builder()
                                     .serviceMethod(NoticeServiceMethod.EMAIL)
                                     .emailSentDateTime(LocalDateTime.of(2026, 8, 3, 10, 30))
                                     .build())
            .build();

        NoticeTabDetails tab = underTest.buildNoticeTabDetails(pcsCase, pcsCaseEntity);

        assertThat(tab.getNoticeDate()).isEqualTo("3 August 2026, 10:30:00AM");
        assertThat(tab.getNoticeServiceMethods()).isNull();
        assertThat(tab.getTypeOfNoticeServed()).isNull();
    }

    @Test
    void shouldShowWhyNoticeWasNotServed() {
        claim.setNoticeOfPossession(NoticeOfPossessionEntity.builder()
                                        .noticeServed(YesOrNo.NO).noticeStatement("No notice is needed").build());
        PCSCase pcsCase = PCSCase.builder().legislativeCountry(LegislativeCountry.ENGLAND)
            .noticeServed(YesOrNo.NO).build();

        NoticeTabDetails tab = underTest.buildNoticeTabDetails(pcsCase, pcsCaseEntity);

        assertThat(tab.getStatement()).isEqualTo("No notice is needed");
    }

    @Test
    void shouldAddTheRecordedNoticeToAWalesClaimMadeByALegalRep() {
        legalRep();
        claim.setClaimantType(ClaimantType.COMMUNITY_LANDLORD);
        pcsCaseEntity.setLegislativeCountry(LegislativeCountry.WALES);
        NoticeOfPossessionEntity notice = servedByPostAndEmail();
        notice.setNoticeType("RHW20");
        PCSCase pcsCase = PCSCase.builder()
            .legislativeCountry(LegislativeCountry.WALES)
            .walesNoticeDetails(WalesNoticeDetails.builder()
                                    .noticeServed(YesOrNo.YES).typeOfNoticeServed("RHW20").build())
            .noticeServedDetails(NoticeServedDetails.builder()
                                     .serviceMethod(NoticeServiceMethod.FIRST_CLASS_POST)
                                     .postedDate(LocalDate.of(2026, 8, 1)).build())
            .build();

        NoticeTabDetails tab = underTest.buildNoticeTabDetails(pcsCase, pcsCaseEntity);

        assertThat(tab.getTypeOfNoticeServed()).isEqualTo("RHW20");
        assertThat(tab.getNoticeServiceMethods()).hasSize(2);
    }

    @Test
    void shouldAddNothingWhenTheClaimHasNoNoticeRows() {
        legalRep();
        claim.setNoticeOfPossession(NoticeOfPossessionEntity.builder().noticeServed(YesOrNo.YES).build());
        PCSCase pcsCase = claimServedBy(NoticeServiceMethod.FIRST_CLASS_POST, LocalDate.of(2026, 8, 1));

        NoticeTabDetails tab = underTest.buildNoticeTabDetails(pcsCase, pcsCaseEntity);

        assertThat(tab.getNoticeServiceMethods()).isNull();
        assertThat(tab.getTypeOfNoticeServed()).isNull();
        assertThat(tab.getNoticeDate()).isEqualTo("1 August 2026");
    }

    @Test
    void shouldNotShowTheMethodsTwiceForALegalRepPrivateLandlordClaim() {
        legalRep();
        pcsCaseEntity.setLegislativeCountry(LegislativeCountry.ENGLAND);
        servedByPostAndEmail().setNoticeType(null);
        PCSCase pcsCase = privateLandlordCase(LegislativeCountry.ENGLAND);
        pcsCase.setNoticeServed(YesOrNo.YES);
        pcsCase.setNoticeServedDetails(NoticeServedDetails.builder()
            .serviceMethods(EnumSet.of(NoticeServiceMethod.EMAIL, NoticeServiceMethod.FIRST_CLASS_POST))
            .emailAddress("tom@example.com")
            .emailSentDate(LocalDate.of(2026, 8, 3))
            .postedDate(LocalDate.of(2026, 8, 1))
            .build());

        NoticeTabDetails tab = underTest.buildNoticeTabDetails(pcsCase, pcsCaseEntity);

        assertThat(tab.getNoticeServiceMethods()).hasSize(2);
        assertThat(tab.getNoticeServiceMethods().get(0).getId()).isEqualTo(NoticeServiceMethod.FIRST_CLASS_POST.name());
        assertThat(tab.getNoticeDate()).isEqualTo("1 August 2026");
    }

    @Test
    void shouldChangeNothingWithTheFlagOff() {
        flag(false);
        servedByPostAndEmail();
        PCSCase pcsCase = PCSCase.builder().legislativeCountry(LegislativeCountry.ENGLAND)
            .noticeServed(YesOrNo.YES).build();

        NoticeTabDetails tab = underTest.buildNoticeTabDetails(pcsCase, pcsCaseEntity);

        assertThat(tab.getNoticeServiceMethods()).isNull();
        assertThat(tab.getTypeOfNoticeServed()).isNull();
        assertThat(tab.getNoticeDate()).isEqualTo(NO_ANSWER);
    }

    @Test
    void shouldCopeWithACaseWithoutAClaim() {
        pcsCaseEntity.setClaims(new ArrayList<>());
        PCSCase pcsCase = PCSCase.builder().legislativeCountry(LegislativeCountry.ENGLAND)
            .noticeServed(YesOrNo.YES).build();

        NoticeTabDetails tab = underTest.buildNoticeTabDetails(pcsCase, pcsCaseEntity);

        assertThat(tab.getNoticeServiceMethods()).isNull();
    }
}
