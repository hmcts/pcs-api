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
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.WalesNoticeDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.details.NoticeServiceMethodTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.details.NoticeTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.NoticeOfPossessionEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringList;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;
import uk.gov.hmcts.reform.pcs.ccd.view.NoticeOfPossessionView;
import uk.gov.hmcts.reform.pcs.ccd.view.UploadTimestampProvider;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static uk.gov.hmcts.reform.pcs.ccd.view.CaseDetailsTabUtil.NO_ANSWER;

@ExtendWith(MockitoExtension.class)
class NoticeDetailsBuilderCitizenClaimTest {

    private static final LocalDate FIRST_AUGUST = LocalDate.of(2026, 8, 1);
    private static final LocalDate THIRD_AUGUST = LocalDate.of(2026, 8, 3);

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
        pcsCaseEntity.addParty(PartyEntity.builder().idamId("citizen-idam-id").claimCreator(true).build());
        claim = ClaimEntity.builder().claimantType(ClaimantType.PRIVATE_LANDLORD).pcsCase(pcsCaseEntity).build();
        pcsCaseEntity.setClaims(new ArrayList<>(List.of(claim)));
        lenient().when(featureToggleService.isEnabled(FeatureFlag.PRIVATE_LANDLORD_MAKE_A_CLAIM)).thenReturn(true);
    }

    private PCSCase privateLandlordCase(LegislativeCountry country) {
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

    private NoticeOfPossessionEntity servedByPostAndEmail() {
        NoticeOfPossessionEntity notice = NoticeOfPossessionEntity.builder()
            .noticeServed(YesOrNo.YES)
            .servingMethod(NoticeServiceMethod.FIRST_CLASS_POST)
            .noticeDate(FIRST_AUGUST)
            .isAbleToUploadDocument(YesOrNo.NO)
            .unableToUploadReason("Lost it")
            .build();
        notice.addServiceMethod(uk.gov.hmcts.reform.pcs.ccd.entity.claim.NoticeServiceMethodEntity.builder()
            .method(NoticeServiceMethod.FIRST_CLASS_POST).servedDate(FIRST_AUGUST).displayOrder(1).build());
        notice.addServiceMethod(uk.gov.hmcts.reform.pcs.ccd.entity.claim.NoticeServiceMethodEntity.builder()
            .method(NoticeServiceMethod.EMAIL).servedDate(THIRD_AUGUST).details("tom@example.com")
            .displayOrder(2).build());
        claim.setNoticeOfPossession(notice);
        return notice;
    }

    private PCSCase loaded(LegislativeCountry country) {
        PCSCase pcsCase = PCSCase.builder().legislativeCountry(country).build();
        new NoticeOfPossessionView().setCaseFields(pcsCase, pcsCaseEntity);
        if (claim.isPrivateLandlordClaim()) {
            pcsCase.setClaimantTypePrivateLandlord(YesOrNo.YES);
        }
        return pcsCase;
    }

    @Test
    void shouldShowACitizenClaimsNoticeLikeALegalRepPrivateLandlordClaimInEngland() {
        NoticeOfPossessionEntity notice = servedByPostAndEmail();
        notice.setNoticeType("Notice seeking possession");

        NoticeTabDetails tab = underTest.buildNoticeTabDetails(loaded(LegislativeCountry.ENGLAND), pcsCaseEntity);

        assertThat(tab.getNoticeServed()).isEqualTo("Yes");
        assertThat(tab.getTypeOfNoticeServed()).isEqualTo("Notice seeking possession");
        assertThat(tab.getNoticeDate()).isEqualTo("1 August 2026");
        assertThat(tab.getNoticeMethod()).isNull();
        assertThat(tab.getNoticeServiceMethods())
            .extracting(ListValue::getValue)
            .extracting(NoticeServiceMethodTabDetails::getMethod, NoticeServiceMethodTabDetails::getDateServed,
                        NoticeServiceMethodTabDetails::getDetails)
            .containsExactly(
                tuple(NoticeServiceMethod.FIRST_CLASS_POST.getLabel(), "1 August 2026", null),
                tuple(NoticeServiceMethod.EMAIL.getLabel(), "3 August 2026", "tom@example.com"));
        assertThat(tab.getNoticeUploaded()).isEqualTo("No");
        assertThat(tab.getReasonsForNoNoticeDocument()).isEqualTo("Lost it");
    }

    @Test
    void shouldShowACitizenClaimsNoticeLikeALegalRepPrivateLandlordClaimInWales() {
        NoticeOfPossessionEntity notice = servedByPostAndEmail();
        notice.setNoticeType("RHW20");

        NoticeTabDetails tab = underTest.buildNoticeTabDetails(loaded(LegislativeCountry.WALES), pcsCaseEntity);

        assertThat(tab.getTypeOfNoticeServed()).isEqualTo("RHW20");
        assertThat(tab.getNoticeDate()).isEqualTo("1 August 2026");
        assertThat(tab.getNoticeServiceMethods()).hasSize(2);
    }

    @Test
    void shouldShowTheReasonNoticeWasNotServedInEnglandAndWales() {
        claim.setNoticeOfPossession(NoticeOfPossessionEntity.builder()
                                        .noticeServed(YesOrNo.NO).noticeStatement("No notice is needed").build());

        NoticeTabDetails england = underTest.buildNoticeTabDetails(loaded(LegislativeCountry.ENGLAND), pcsCaseEntity);
        NoticeTabDetails wales = underTest.buildNoticeTabDetails(loaded(LegislativeCountry.WALES), pcsCaseEntity);

        assertThat(england.getNoticeServed()).isEqualTo("No");
        assertThat(england.getStatement()).isEqualTo("No notice is needed");
        assertThat(wales.getStatement()).isEqualTo("No notice is needed");
        assertThat(england.getNoticeServiceMethods()).isNull();
    }

    @Test
    void shouldCopeWithNoNoticeAtAll() {
        assertThatCode(() -> {
            underTest.buildNoticeTabDetails(loaded(LegislativeCountry.ENGLAND), pcsCaseEntity);
            underTest.buildNoticeTabDetails(loaded(LegislativeCountry.WALES), pcsCaseEntity);
        }).doesNotThrowAnyException();
    }

    @Test
    void shouldCopeWithNoticeServedAndNothingElseRecorded() {
        claim.setNoticeOfPossession(NoticeOfPossessionEntity.builder().noticeServed(YesOrNo.YES).build());

        NoticeTabDetails england = underTest.buildNoticeTabDetails(loaded(LegislativeCountry.ENGLAND), pcsCaseEntity);
        NoticeTabDetails wales = underTest.buildNoticeTabDetails(loaded(LegislativeCountry.WALES), pcsCaseEntity);

        assertThat(england.getNoticeServiceMethods()).isNull();
        assertThat(england.getNoticeDate()).isEqualTo(NO_ANSWER);
        assertThat(wales.getNoticeServiceMethods()).isNull();
    }

    @Test
    void shouldCopeWithAnUnansweredNoticeOnAPrivateLandlordCase() {
        PCSCase england = privateLandlordCase(LegislativeCountry.ENGLAND);
        PCSCase wales = privateLandlordCase(LegislativeCountry.WALES);
        wales.setWalesNoticeDetails(WalesNoticeDetails.builder().build());
        england.setNoticeServed(YesOrNo.YES);
        england.setNoticeServedDetails(NoticeServedDetails.builder()
            .serviceMethods(EnumSet.noneOf(NoticeServiceMethod.class))
            .privateLandlordAbleToUploadDocument(VerticalYesNo.YES).build());

        assertThatCode(() -> {
            underTest.buildNoticeTabDetails(england, pcsCaseEntity);
            underTest.buildNoticeTabDetails(wales, pcsCaseEntity);
            underTest.buildNoticeTabDetails(england, null);
        }).doesNotThrowAnyException();
    }

    @Test
    void shouldNotAddTheNoticeTypeWithTheFlagOff() {
        lenient().when(featureToggleService.isEnabled(FeatureFlag.PRIVATE_LANDLORD_MAKE_A_CLAIM)).thenReturn(false);
        servedByPostAndEmail().setNoticeType("Notice seeking possession");

        NoticeTabDetails tab = underTest.buildNoticeTabDetails(loaded(LegislativeCountry.ENGLAND), pcsCaseEntity);

        assertThat(tab.getTypeOfNoticeServed()).isNull();
    }

    @Test
    void shouldLeaveALegalRepSocialLandlordClaimOnTheSingleMethodTab() {
        claim.setClaimantType(ClaimantType.PROVIDER_OF_SOCIAL_HOUSING);
        pcsCaseEntity.getParties().clear();
        pcsCaseEntity.addParty(PartyEntity.builder().organisationId("ORG1").claimCreator(true).build());
        claim.setNoticeOfPossession(NoticeOfPossessionEntity.builder()
                                        .noticeServed(YesOrNo.YES)
                                        .servingMethod(NoticeServiceMethod.FIRST_CLASS_POST)
                                        .noticeDate(FIRST_AUGUST).build());

        NoticeTabDetails tab = underTest.buildNoticeTabDetails(loaded(LegislativeCountry.ENGLAND), pcsCaseEntity);

        assertThat(tab.getNoticeMethod()).isEqualTo(NoticeServiceMethod.FIRST_CLASS_POST.getLabel());
        assertThat(tab.getNoticeDate()).isEqualTo("1 August 2026");
        assertThat(tab.getNoticeServiceMethods()).isNull();
        assertThat(tab.getTypeOfNoticeServed()).isNull();
    }
}
