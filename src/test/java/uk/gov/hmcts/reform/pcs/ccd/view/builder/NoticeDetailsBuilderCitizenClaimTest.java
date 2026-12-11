package uk.gov.hmcts.reform.pcs.ccd.view.builder;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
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
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.NoticeServiceMethodEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.ccd.view.NoticeOfPossessionView;
import uk.gov.hmcts.reform.pcs.ccd.view.UploadTimestampProvider;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.mockito.Mockito.mock;
import static uk.gov.hmcts.reform.pcs.ccd.view.CaseDetailsTabUtil.NO_ANSWER;

class NoticeDetailsBuilderCitizenClaimTest {

    private static final LocalDate FIRST_AUGUST = LocalDate.of(2026, 8, 1);
    private static final LocalDate THIRD_AUGUST = LocalDate.of(2026, 8, 3);

    private final NoticeDetailsBuilder underTest = new NoticeDetailsBuilder(mock(UploadTimestampProvider.class));
    private PcsCaseEntity pcsCaseEntity;
    private ClaimEntity claim;

    @BeforeEach
    void setUp() {
        pcsCaseEntity = new PcsCaseEntity();
        pcsCaseEntity.setParties(new HashSet<>());
        claim = ClaimEntity.builder().claimantType(ClaimantType.PRIVATE_LANDLORD).pcsCase(pcsCaseEntity).build();
        pcsCaseEntity.setClaims(new ArrayList<>(List.of(claim)));
        creator(true);
    }

    private void creator(boolean citizen) {
        pcsCaseEntity.getParties().clear();
        pcsCaseEntity.addParty(citizen
            ? PartyEntity.builder().idamId("citizen-idam-id").claimCreator(true).build()
            : PartyEntity.builder().organisationId("ORG1").claimCreator(true).build());
    }

    private static NoticeOfPossessionEntity served(NoticeServiceMethod method, LocalDate date, String details) {
        NoticeOfPossessionEntity notice = NoticeOfPossessionEntity.builder()
            .noticeServed(YesOrNo.YES)
            .servingMethod(method)
            .noticeDate(date)
            .noticeDetails(details)
            .isAbleToUploadDocument(YesOrNo.NO)
            .unableToUploadReason("Lost it")
            .build();
        return notice;
    }

    private static void addRow(NoticeOfPossessionEntity notice, NoticeServiceMethod method, LocalDate date,
                               String details, int order) {
        notice.addServiceMethod(NoticeServiceMethodEntity.builder()
                                    .method(method).servedDate(date).details(details).displayOrder(order).build());
    }

    private PCSCase loaded(LegislativeCountry country) {
        PCSCase pcsCase = PCSCase.builder().legislativeCountry(country).build();
        new NoticeOfPossessionView().setCaseFields(pcsCase, pcsCaseEntity);
        if (claim.isPrivateLandlordClaim()) {
            pcsCase.setClaimantTypePrivateLandlord(YesOrNo.YES);
        }
        return pcsCase;
    }

    /**
     * The date pcs-frontend resolves: the first populated of these fields, in this order.
     */
    private static LocalDate frontendDate(NoticeServedDetails details) {
        if (details.getPostedDate() != null) {
            return details.getPostedDate();
        }
        if (details.getDeliveredDate() != null) {
            return details.getDeliveredDate();
        }
        return java.util.stream.Stream.of(details.getHandedOverDateTime(), details.getEmailSentDateTime(),
                                          details.getOtherElectronicDateTime(), details.getOtherDateTime())
            .filter(java.util.Objects::nonNull)
            .map(java.time.LocalDateTime::toLocalDate)
            .findFirst().orElse(null);
    }

    private static Stream<Arguments> creatorsCountriesAndPrimaryMethods() {
        List<Arguments> arguments = new ArrayList<>();
        for (boolean citizen : new boolean[] {true, false}) {
            for (LegislativeCountry country : List.of(LegislativeCountry.ENGLAND, LegislativeCountry.WALES)) {
                for (NoticeServiceMethod primary : NoticeServiceMethod.values()) {
                    arguments.add(Arguments.of(citizen, country, primary));
                }
            }
        }
        return arguments.stream();
    }

    @ParameterizedTest
    @MethodSource("creatorsCountriesAndPrimaryMethods")
    void shouldGiveTheDefendantPagesAndTheTabsThePrimaryMethodWhenSeveralWereUsed(
        boolean citizen, LegislativeCountry country, NoticeServiceMethod primary) {
        creator(citizen);
        NoticeServiceMethod other = primary == NoticeServiceMethod.FIRST_CLASS_POST
            ? NoticeServiceMethod.EMAIL : NoticeServiceMethod.FIRST_CLASS_POST;
        NoticeOfPossessionEntity notice = served(primary, FIRST_AUGUST, detailsOf(primary));
        addRow(notice, primary.ordinal() < other.ordinal() ? primary : other,
               primary.ordinal() < other.ordinal() ? FIRST_AUGUST : THIRD_AUGUST,
               primary.ordinal() < other.ordinal() ? detailsOf(primary) : detailsOf(other), 1);
        addRow(notice, primary.ordinal() < other.ordinal() ? other : primary,
               primary.ordinal() < other.ordinal() ? THIRD_AUGUST : FIRST_AUGUST,
               primary.ordinal() < other.ordinal() ? detailsOf(other) : detailsOf(primary), 2);
        claim.setNoticeOfPossession(notice);

        PCSCase pcsCase = loaded(country);
        NoticeServedDetails details = pcsCase.getNoticeServedDetails();

        assertThat(details.getServiceMethod()).isEqualTo(primary);
        assertThat(frontendDate(details)).isEqualTo(FIRST_AUGUST);
        assertThat(details.getServiceMethods()).containsExactlyInAnyOrder(primary, other);
        assertThat(detailFor(details, primary)).isEqualTo(detailsOf(primary));
        assertThat(detailFor(details, other)).isNull();

        NoticeTabDetails tab = underTest.buildNoticeTabDetails(pcsCase, pcsCaseEntity);

        assertThat(tab.getNoticeMethod()).isNull();
        assertThat(tab.getNoticeDate()).isEqualTo("1 August 2026");
        assertThat(tab.getNoticeServiceMethods()).hasSize(2)
            .extracting(ListValue::getValue)
            .extracting(NoticeServiceMethodTabDetails::getMethod)
            .containsExactlyInAnyOrder(primary.getLabel(), other.getLabel());
        assertThat(tab.getNoticePersonName()).isNull();
        assertThat(tab.getNoticeEmailAddress()).isNull();
        assertThat(tab.getNoticeOtherElectronicDetails()).isNull();
        assertThat(tab.getNoticeOtherExplanation()).isNull();
    }

    @ParameterizedTest
    @MethodSource("creatorsCountriesAndPrimaryMethods")
    void shouldGiveTheDefendantPagesAndTheTabsTheOnlyMethod(
        boolean citizen, LegislativeCountry country, NoticeServiceMethod method) {
        creator(citizen);
        NoticeOfPossessionEntity notice = served(method, THIRD_AUGUST, detailsOf(method));
        addRow(notice, method, THIRD_AUGUST, detailsOf(method), 1);
        claim.setNoticeOfPossession(notice);

        PCSCase pcsCase = loaded(country);
        NoticeTabDetails tab = underTest.buildNoticeTabDetails(pcsCase, pcsCaseEntity);

        assertThat(pcsCase.getNoticeServedDetails().getServiceMethod()).isEqualTo(method);
        assertThat(frontendDate(pcsCase.getNoticeServedDetails())).isEqualTo(THIRD_AUGUST);
        assertThat(tab.getNoticeMethod()).isNull();
        assertThat(tab.getNoticeDate()).isEqualTo("3 August 2026");
        assertThat(tab.getNoticeServiceMethods()).singleElement()
            .extracting(ListValue::getValue)
            .extracting(NoticeServiceMethodTabDetails::getMethod, NoticeServiceMethodTabDetails::getDateServed)
            .containsExactly(method.getLabel(), "3 August 2026");
        assertThat(tab.getNoticeUploaded()).isEqualTo("No");
    }

    @Test
    void shouldShowTheNoticeTypeInEnglandAndWalesForACitizenClaim() {
        NoticeOfPossessionEntity notice = served(NoticeServiceMethod.FIRST_CLASS_POST, FIRST_AUGUST, null);
        notice.setNoticeType("Notice seeking possession");
        claim.setNoticeOfPossession(notice);

        NoticeTabDetails england = underTest.buildNoticeTabDetails(loaded(LegislativeCountry.ENGLAND), pcsCaseEntity);
        NoticeTabDetails wales = underTest.buildNoticeTabDetails(loaded(LegislativeCountry.WALES), pcsCaseEntity);

        assertThat(england.getTypeOfNoticeServed()).isEqualTo("Notice seeking possession");
        assertThat(wales.getTypeOfNoticeServed()).isEqualTo("Notice seeking possession");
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
        assertThat(england.getNoticeMethod()).isNull();
    }

    @Test
    void shouldShowTheStoredPrimaryWhenTheClaimHasNoMethodRows() {
        claim.setNoticeOfPossession(served(NoticeServiceMethod.EMAIL, THIRD_AUGUST, "tom@example.com"));

        PCSCase pcsCase = loaded(LegislativeCountry.ENGLAND);
        NoticeTabDetails tab = underTest.buildNoticeTabDetails(pcsCase, pcsCaseEntity);

        assertThat(pcsCase.getNoticeServedDetails().getServiceMethod()).isEqualTo(NoticeServiceMethod.EMAIL);
        assertThat(pcsCase.getNoticeServedDetails().getPostedDate()).isEqualTo(THIRD_AUGUST);
        assertThat(pcsCase.getNoticeServedDetails().getEmailAddress()).isEqualTo("tom@example.com");
        assertThat(tab.getNoticeMethod()).isNull();
        assertThat(tab.getNoticeDate()).isEqualTo("3 August 2026");
        assertThat(tab.getNoticeEmailAddress()).isNull();
        assertThat(tab.getNoticeServiceMethods()).singleElement()
            .extracting(ListValue::getValue)
            .extracting(NoticeServiceMethodTabDetails::getMethod, NoticeServiceMethodTabDetails::getDateServed,
                        NoticeServiceMethodTabDetails::getDetails)
            .containsExactly(NoticeServiceMethod.EMAIL.getLabel(), "3 August 2026", "tom@example.com");
    }

    @Test
    void shouldShowTheStoredPrimaryEvenWhenARowIsEarlier() {
        NoticeOfPossessionEntity notice = served(NoticeServiceMethod.EMAIL, THIRD_AUGUST, "tom@example.com");
        addRow(notice, NoticeServiceMethod.FIRST_CLASS_POST, FIRST_AUGUST, null, 1);
        addRow(notice, NoticeServiceMethod.EMAIL, THIRD_AUGUST, "tom@example.com", 2);
        claim.setNoticeOfPossession(notice);

        NoticeTabDetails tab = underTest.buildNoticeTabDetails(loaded(LegislativeCountry.ENGLAND), pcsCaseEntity);

        assertThat(tab.getNoticeMethod()).isNull();
        assertThat(tab.getNoticeDate()).isEqualTo("3 August 2026");
        assertThat(tab.getNoticeEmailAddress()).isNull();
        assertThat(tab.getNoticeServiceMethods()).hasSize(2);
    }

    @Test
    void shouldFollowTheCaseDataForADraftWithNoClaim() {
        pcsCaseEntity.setClaims(new ArrayList<>());
        PCSCase draft = PCSCase.builder()
            .legislativeCountry(LegislativeCountry.ENGLAND)
            .claimantTypePrivateLandlord(YesOrNo.YES)
            .noticeServed(YesOrNo.YES)
            .noticeServedDetails(NoticeServedDetails.builder()
                .serviceMethods(EnumSet.of(NoticeServiceMethod.EMAIL, NoticeServiceMethod.FIRST_CLASS_POST))
                .postedDate(FIRST_AUGUST).emailSentDate(THIRD_AUGUST).emailAddress("tom@example.com").build())
            .build();

        NoticeTabDetails tab = underTest.buildNoticeTabDetails(draft, pcsCaseEntity);

        assertThat(tab.getNoticeServiceMethods()).hasSize(2);
        assertThat(tab.getNoticeDate()).isEqualTo("1 August 2026");
    }

    @Test
    void shouldUseTheDateOfANoticeThatStoredOnlyADateAndTime() {
        NoticeOfPossessionEntity notice = NoticeOfPossessionEntity.builder()
            .noticeServed(YesOrNo.YES)
            .servingMethod(NoticeServiceMethod.EMAIL)
            .noticeDateTime(THIRD_AUGUST.atTime(10, 30))
            .noticeDetails("tom@example.com")
            .build();
        claim.setNoticeOfPossession(notice);

        PCSCase pcsCase = loaded(LegislativeCountry.ENGLAND);
        NoticeTabDetails tab = underTest.buildNoticeTabDetails(pcsCase, pcsCaseEntity);

        assertThat(frontendDate(pcsCase.getNoticeServedDetails())).isEqualTo(THIRD_AUGUST);
        assertThat(tab.getNoticeDate()).isEqualTo("3 August 2026");
        assertThat(tab.getNoticeServiceMethods()).singleElement()
            .extracting(ListValue::getValue)
            .extracting(NoticeServiceMethodTabDetails::getDateServed)
            .isEqualTo("3 August 2026");
    }

    @Test
    void shouldTakeThePrivateLandlordPathFromTheClaimWhenTheCaseDataDoesNotCarryTheFlag() {
        NoticeOfPossessionEntity notice = served(NoticeServiceMethod.FIRST_CLASS_POST, FIRST_AUGUST, null);
        addRow(notice, NoticeServiceMethod.FIRST_CLASS_POST, FIRST_AUGUST, null, 1);
        addRow(notice, NoticeServiceMethod.EMAIL, THIRD_AUGUST, "tom@example.com", 2);
        claim.setNoticeOfPossession(notice);
        PCSCase pcsCase = loaded(LegislativeCountry.ENGLAND);
        pcsCase.setClaimantTypePrivateLandlord(null);

        NoticeTabDetails tab = underTest.buildNoticeTabDetails(pcsCase, pcsCaseEntity);

        assertThat(tab.getNoticeServiceMethods()).hasSize(2);
        assertThat(tab.getNoticeMethod()).isNull();
        assertThat(tab.getNoticeDate()).isEqualTo("1 August 2026");
    }

    @Test
    void shouldShowTheNotServedStatementWhenTheCaseDataDoesNotCarryTheFlag() {
        claim.setNoticeOfPossession(NoticeOfPossessionEntity.builder()
                                        .noticeServed(YesOrNo.NO).noticeStatement("No notice is needed").build());
        PCSCase pcsCase = loaded(LegislativeCountry.ENGLAND);
        pcsCase.setClaimantTypePrivateLandlord(null);

        NoticeTabDetails tab = underTest.buildNoticeTabDetails(pcsCase, pcsCaseEntity);

        assertThat(tab.getStatement()).isEqualTo("No notice is needed");
    }

    @Test
    void shouldTakeTheSocialLandlordPathForASocialClaimWhateverTheCaseDataSays() {
        creator(false);
        claim.setClaimantType(ClaimantType.PROVIDER_OF_SOCIAL_HOUSING);
        claim.setNoticeOfPossession(served(NoticeServiceMethod.FIRST_CLASS_POST, FIRST_AUGUST, null));
        PCSCase pcsCase = loaded(LegislativeCountry.ENGLAND);
        pcsCase.setClaimantTypePrivateLandlord(YesOrNo.YES);

        NoticeTabDetails tab = underTest.buildNoticeTabDetails(pcsCase, pcsCaseEntity);

        assertThat(tab.getNoticeMethod()).isEqualTo(NoticeServiceMethod.FIRST_CLASS_POST.getLabel());
        assertThat(tab.getNoticeServiceMethods()).isNull();
    }

    @Test
    void shouldShowTheWalesNoticeTypeAndUploadAnswerFromTheClaimOnAFilteredPayload() {
        NoticeOfPossessionEntity notice = served(NoticeServiceMethod.FIRST_CLASS_POST, FIRST_AUGUST, null);
        notice.setNoticeType("RHW20");
        addRow(notice, NoticeServiceMethod.FIRST_CLASS_POST, FIRST_AUGUST, null, 1);
        claim.setNoticeOfPossession(notice);

        NoticeTabDetails tab = underTest.buildNoticeTabDetails(loaded(LegislativeCountry.WALES), pcsCaseEntity);

        assertThat(tab.getTypeOfNoticeServed()).isEqualTo("RHW20");
        assertThat(tab.getNoticeUploaded()).isEqualTo("No");
        assertThat(tab.getReasonsForNoNoticeDocument()).isEqualTo("Lost it");
    }

    @Test
    void shouldShowTheWalesNotServedStatementFromTheClaimOnAFilteredPayload() {
        claim.setNoticeOfPossession(NoticeOfPossessionEntity.builder()
                                        .noticeServed(YesOrNo.NO).noticeStatement("No notice is needed").build());

        NoticeTabDetails tab = underTest.buildNoticeTabDetails(loaded(LegislativeCountry.WALES), pcsCaseEntity);

        assertThat(tab.getNoticeServed()).isEqualTo("No");
        assertThat(tab.getStatement()).isEqualTo("No notice is needed");
    }

    @Test
    void shouldCopeWithNoNoticeAtAll() {
        assertThatCode(() -> {
            underTest.buildNoticeTabDetails(loaded(LegislativeCountry.ENGLAND), pcsCaseEntity);
            underTest.buildNoticeTabDetails(loaded(LegislativeCountry.WALES), pcsCaseEntity);
        }).doesNotThrowAnyException();
    }

    @Test
    void shouldCopeWithNoticeServedAndNoMethodRecorded() {
        claim.setNoticeOfPossession(NoticeOfPossessionEntity.builder().noticeServed(YesOrNo.YES).build());

        PCSCase england = loaded(LegislativeCountry.ENGLAND);
        NoticeTabDetails englandTab = underTest.buildNoticeTabDetails(england, pcsCaseEntity);
        NoticeTabDetails walesTab = underTest.buildNoticeTabDetails(loaded(LegislativeCountry.WALES), pcsCaseEntity);

        assertThat(england.getNoticeServedDetails().getServiceMethod()).isNull();
        assertThat(frontendDate(england.getNoticeServedDetails())).isNull();
        assertThat(englandTab.getNoticeServiceMethods()).isNull();
        assertThat(englandTab.getNoticeMethod()).isNull();
        assertThat(englandTab.getNoticeDate()).isEqualTo(NO_ANSWER);
        assertThat(walesTab.getNoticeServiceMethods()).isNull();
    }

    @Test
    void shouldCopeWithAMethodWithoutADate() {
        NoticeOfPossessionEntity notice = served(NoticeServiceMethod.OTHER, null, null);
        addRow(notice, NoticeServiceMethod.OTHER, null, null, 1);
        claim.setNoticeOfPossession(notice);

        PCSCase pcsCase = loaded(LegislativeCountry.ENGLAND);
        NoticeTabDetails tab = underTest.buildNoticeTabDetails(pcsCase, pcsCaseEntity);

        assertThat(frontendDate(pcsCase.getNoticeServedDetails())).isNull();
        assertThat(tab.getNoticeMethod()).isNull();
        assertThat(tab.getNoticeDate()).isEqualTo(NO_ANSWER);
    }

    @Test
    void shouldCopeWithAnUnansweredNoticeOnAPrivateLandlordCase() {
        PCSCase england = PCSCase.builder().legislativeCountry(LegislativeCountry.ENGLAND)
            .claimantTypePrivateLandlord(YesOrNo.YES).build();
        PCSCase wales = PCSCase.builder().legislativeCountry(LegislativeCountry.WALES)
            .claimantTypePrivateLandlord(YesOrNo.YES).walesNoticeDetails(WalesNoticeDetails.builder().build())
            .build();
        PCSCase served = PCSCase.builder().legislativeCountry(LegislativeCountry.ENGLAND)
            .claimantTypePrivateLandlord(YesOrNo.YES).noticeServed(YesOrNo.YES)
            .noticeServedDetails(NoticeServedDetails.builder()
                .serviceMethods(EnumSet.noneOf(NoticeServiceMethod.class))
                .privateLandlordAbleToUploadDocument(VerticalYesNo.YES).build())
            .build();

        assertThatCode(() -> {
            underTest.buildNoticeTabDetails(england, pcsCaseEntity);
            underTest.buildNoticeTabDetails(wales, pcsCaseEntity);
            underTest.buildNoticeTabDetails(served, pcsCaseEntity);
            underTest.buildNoticeTabDetails(served, null);
        }).doesNotThrowAnyException();
    }

    @Test
    void shouldLeaveASocialLandlordClaimOnTheSingleMethodTab() {
        creator(false);
        claim.setClaimantType(ClaimantType.PROVIDER_OF_SOCIAL_HOUSING);
        claim.setNoticeOfPossession(served(NoticeServiceMethod.FIRST_CLASS_POST, FIRST_AUGUST, null));

        NoticeTabDetails tab = underTest.buildNoticeTabDetails(loaded(LegislativeCountry.ENGLAND), pcsCaseEntity);

        assertThat(tab.getNoticeMethod()).isEqualTo(NoticeServiceMethod.FIRST_CLASS_POST.getLabel());
        assertThat(tab.getNoticeDate()).isEqualTo("1 August 2026");
        assertThat(tab.getNoticeServiceMethods()).isNull();
        assertThat(tab.getTypeOfNoticeServed()).isNull();
    }

    private static String detailsOf(NoticeServiceMethod method) {
        return switch (method) {
            case FIRST_CLASS_POST, DELIVERED_PERMITTED_PLACE -> null;
            case PERSONALLY_HANDED -> "J Smith";
            case EMAIL -> "tom@example.com";
            case OTHER_ELECTRONIC -> "Text message";
            case OTHER -> "Left with a neighbour";
        };
    }

    private static String detailFor(NoticeServedDetails details, NoticeServiceMethod method) {
        return switch (method) {
            case FIRST_CLASS_POST, DELIVERED_PERMITTED_PLACE -> null;
            case PERSONALLY_HANDED -> details.getPersonName();
            case EMAIL -> details.getEmailAddress();
            case OTHER_ELECTRONIC -> details.getOtherElectronicExplanation();
            case OTHER -> details.getOtherExplanation();
        };
    }
}
