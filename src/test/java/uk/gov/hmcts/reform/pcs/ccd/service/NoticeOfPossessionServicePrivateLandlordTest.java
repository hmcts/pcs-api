package uk.gov.hmcts.reform.pcs.ccd.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServedDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServiceMethod;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeType;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.WalesNoticeDetails;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.NoticeOfPossessionEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.NoticeServiceMethodEntity;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.time.LocalDate;
import java.util.EnumSet;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

class NoticeOfPossessionServicePrivateLandlordTest {

    private static final LocalDate FIRST_MARCH = LocalDate.of(2026, 3, 1);
    private static final LocalDate THIRD_MARCH = LocalDate.of(2026, 3, 3);

    private final NoticeOfPossessionService underTest = new NoticeOfPossessionService();

    @Test
    void shouldStoreEveryMethodAndRecordTheEarliestAsTheDateOfService() {
        NoticeServedDetails details = NoticeServedDetails.builder()
            .serviceMethods(EnumSet.of(NoticeServiceMethod.EMAIL, NoticeServiceMethod.FIRST_CLASS_POST))
            .emailAddress("tenant@example.com")
            .emailSentDate(THIRD_MARCH)
            .postedDate(FIRST_MARCH)
            .privateLandlordAbleToUploadDocument(VerticalYesNo.YES)
            .build();

        NoticeOfPossessionEntity entity = underTest.createNoticeOfPossessionEntity(england(details));

        assertThat(entity.getNoticeServed()).isEqualTo(YesOrNo.YES);
        assertThat(entity.getServingMethod()).isEqualTo(NoticeServiceMethod.FIRST_CLASS_POST);
        assertThat(entity.getNoticeDate()).isEqualTo(FIRST_MARCH);
        assertThat(entity.getNoticeDateTime()).isNull();
        assertThat(entity.getNoticeDetails()).isNull();
        assertThat(entity.getIsAbleToUploadDocument()).isEqualTo(YesOrNo.YES);
        assertThat(entity.getUnableToUploadReason()).isNull();
        assertThat(entity.getServiceMethods())
            .extracting(NoticeServiceMethodEntity::getMethod, NoticeServiceMethodEntity::getServedDate,
                        NoticeServiceMethodEntity::getDetails, NoticeServiceMethodEntity::getDisplayOrder)
            .containsExactly(
                tuple(NoticeServiceMethod.FIRST_CLASS_POST, FIRST_MARCH, null, 1),
                tuple(NoticeServiceMethod.EMAIL, THIRD_MARCH, "tenant@example.com", 2));
        assertThat(entity.getServiceMethods())
            .allSatisfy(method -> assertThat(method.getNoticeOfPossession()).isSameAs(entity));
    }

    @Test
    void shouldWriteTheEarliestMethodsDetailsIntoTheNoticeColumns() {
        NoticeServedDetails details = NoticeServedDetails.builder()
            .serviceMethods(EnumSet.of(NoticeServiceMethod.PERSONALLY_HANDED, NoticeServiceMethod.OTHER))
            .personName("J Smith")
            .handedOverDate(THIRD_MARCH)
            .otherExplanation("Pinned to the door")
            .otherDate(FIRST_MARCH)
            .privateLandlordAbleToUploadDocument(VerticalYesNo.NO)
            .unableToUploadReason("Lost it")
            .build();

        NoticeOfPossessionEntity entity = underTest.createNoticeOfPossessionEntity(england(details));

        assertThat(entity.getServingMethod()).isEqualTo(NoticeServiceMethod.OTHER);
        assertThat(entity.getNoticeDate()).isEqualTo(FIRST_MARCH);
        assertThat(entity.getNoticeDetails()).isEqualTo("Pinned to the door");
        assertThat(entity.getIsAbleToUploadDocument()).isEqualTo(YesOrNo.NO);
        assertThat(entity.getUnableToUploadReason()).isEqualTo("Lost it");
    }

    @ParameterizedTest
    @CsvSource({"NOTICE_TO_QUIT, , Notice to quit", "OTHER, Section 8 notice (old form), Section 8 notice (old form)",
        "OTHER, , Other"})
    void shouldStoreTheTypeOfNoticeServedInEngland(NoticeType noticeType, String otherDetails, String expected) {
        NoticeServedDetails details = NoticeServedDetails.builder()
            .noticeType(noticeType)
            .otherNoticeTypeDetails(otherDetails)
            .serviceMethods(EnumSet.of(NoticeServiceMethod.FIRST_CLASS_POST))
            .postedDate(FIRST_MARCH)
            .build();

        NoticeOfPossessionEntity entity = underTest.createNoticeOfPossessionEntity(england(details));

        assertThat(entity.getNoticeType()).isEqualTo(expected);
    }

    @Test
    void shouldNotStoreTheDetailsOfUntickedMethods() {
        NoticeServedDetails details = NoticeServedDetails.builder()
            .serviceMethods(Set.of(NoticeServiceMethod.FIRST_CLASS_POST))
            .postedDate(THIRD_MARCH)
            .emailAddress("tenant@example.com")
            .emailSentDate(FIRST_MARCH)
            .build();

        NoticeOfPossessionEntity entity = underTest.createNoticeOfPossessionEntity(england(details));

        assertThat(entity.getServingMethod()).isEqualTo(NoticeServiceMethod.FIRST_CLASS_POST);
        assertThat(entity.getNoticeDate()).isEqualTo(THIRD_MARCH);
        assertThat(entity.getServiceMethods())
            .extracting(NoticeServiceMethodEntity::getMethod)
            .containsExactly(NoticeServiceMethod.FIRST_CLASS_POST);
    }

    @Test
    void shouldStoreTheReasonAndNoMethodsWhenNoticeWasNotServedInEngland() {
        PCSCase pcsCase = england(NoticeServedDetails.builder()
                                      .serviceMethods(Set.of(NoticeServiceMethod.FIRST_CLASS_POST))
                                      .postedDate(FIRST_MARCH)
                                      .build());
        pcsCase.setNoticeServed(YesOrNo.NO);
        pcsCase.privateLandlordClaim().setNoticeNotServedReason("The tenant left");

        NoticeOfPossessionEntity entity = underTest.createNoticeOfPossessionEntity(pcsCase);

        assertThat(entity.getNoticeServed()).isEqualTo(YesOrNo.NO);
        assertThat(entity.getNoticeStatement()).isEqualTo("The tenant left");
        assertThat(entity.getServingMethod()).isNull();
        assertThat(entity.getNoticeDate()).isNull();
        assertThat(entity.getServiceMethods()).isEmpty();
    }

    @Test
    void shouldStoreTheReasonWhenNoticeWasNotServedInWales() {
        PCSCase pcsCase = PCSCase.builder()
            .claimantTypePrivateLandlord(YesOrNo.YES)
            .legislativeCountry(LegislativeCountry.WALES)
            .walesNoticeDetails(WalesNoticeDetails.builder()
                                    .noticeServed(YesOrNo.NO)
                                    .noticeStatement("Not needed for this ground")
                                    .build())
            .build();

        NoticeOfPossessionEntity entity = underTest.createNoticeOfPossessionEntity(pcsCase);

        assertThat(entity.getNoticeServed()).isEqualTo(YesOrNo.NO);
        assertThat(entity.getNoticeStatement()).isEqualTo("Not needed for this ground");
        assertThat(entity.getNoticeType()).isNull();
    }

    @Test
    void shouldStoreTheNoticeTypeAndMethodsWhenNoticeWasServedInWales() {
        PCSCase pcsCase = PCSCase.builder()
            .claimantTypePrivateLandlord(YesOrNo.YES)
            .legislativeCountry(LegislativeCountry.WALES)
            .walesNoticeDetails(WalesNoticeDetails.builder()
                                    .noticeServed(YesOrNo.YES)
                                    .typeOfNoticeServed("RHW20")
                                    .build())
            .noticeServedDetails(NoticeServedDetails.builder()
                                     .serviceMethods(Set.of(NoticeServiceMethod.DELIVERED_PERMITTED_PLACE))
                                     .deliveredDate(FIRST_MARCH)
                                     .build())
            .build();

        NoticeOfPossessionEntity entity = underTest.createNoticeOfPossessionEntity(pcsCase);

        assertThat(entity.getNoticeType()).isEqualTo("RHW20");
        assertThat(entity.getNoticeStatement()).isNull();
        assertThat(entity.getServingMethod()).isEqualTo(NoticeServiceMethod.DELIVERED_PERMITTED_PLACE);
        assertThat(entity.getNoticeDate()).isEqualTo(FIRST_MARCH);
        assertThat(entity.getServiceMethods()).hasSize(1);
    }

    private static PCSCase england(NoticeServedDetails details) {
        return PCSCase.builder()
            .claimantTypePrivateLandlord(YesOrNo.YES)
            .legislativeCountry(LegislativeCountry.ENGLAND)
            .noticeServed(YesOrNo.YES)
            .noticeServedDetails(details)
            .build();
    }
}
