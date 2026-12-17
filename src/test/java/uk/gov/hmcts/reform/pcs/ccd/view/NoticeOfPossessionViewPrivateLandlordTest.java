package uk.gov.hmcts.reform.pcs.ccd.view;

import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServedDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServiceMethod;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.NoticeOfPossessionEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.NoticeServiceMethodEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.party.PartyEntity;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class NoticeOfPossessionViewPrivateLandlordTest {

    private static final LocalDate FIRST_MARCH = LocalDate.of(2026, 3, 1);
    private static final LocalDate THIRD_MARCH = LocalDate.of(2026, 3, 3);

    private final NoticeOfPossessionView underTest = new NoticeOfPossessionView();

    @Test
    void shouldReadBackEveryMethodWithItsOwnDateAndDetails() {
        NoticeOfPossessionEntity notice = NoticeOfPossessionEntity.builder()
            .noticeServed(YesOrNo.YES)
            .servingMethod(NoticeServiceMethod.FIRST_CLASS_POST)
            .noticeDate(FIRST_MARCH)
            .isAbleToUploadDocument(YesOrNo.NO)
            .unableToUploadReason("Lost it")
            .build();
        notice.addServiceMethod(NoticeServiceMethodEntity.builder()
                                    .method(NoticeServiceMethod.FIRST_CLASS_POST).servedDate(FIRST_MARCH)
                                    .displayOrder(1).build());
        notice.addServiceMethod(NoticeServiceMethodEntity.builder()
                                    .method(NoticeServiceMethod.PERSONALLY_HANDED).servedDate(THIRD_MARCH)
                                    .details("J Smith").displayOrder(2).build());
        PCSCase pcsCase = PCSCase.builder().legislativeCountry(LegislativeCountry.ENGLAND).build();

        underTest.setCaseFields(pcsCase, caseWith(ClaimantType.PRIVATE_LANDLORD, notice));

        NoticeServedDetails details = pcsCase.getNoticeServedDetails();
        assertThat(pcsCase.getNoticeServed()).isEqualTo(YesOrNo.YES);
        assertThat(details.getServiceMethods())
            .containsExactlyInAnyOrder(NoticeServiceMethod.FIRST_CLASS_POST, NoticeServiceMethod.PERSONALLY_HANDED);
        assertThat(details.getServiceMethod()).isEqualTo(NoticeServiceMethod.FIRST_CLASS_POST);
        assertThat(details.getPostedDate()).isEqualTo(FIRST_MARCH);
        assertThat(details.getHandedOverDate()).isEqualTo(THIRD_MARCH);
        assertThat(details.getPersonName()).isEqualTo("J Smith");
        assertThat(details.getPrivateLandlordAbleToUploadDocument()).isEqualTo(VerticalYesNo.NO);
        assertThat(details.getUnableToUploadReason()).isEqualTo("Lost it");
        assertThat(details.getAbleToUploadDocument()).isNull();
        assertThat(details.getHandedOverDateTime()).isNull();
        assertThat(details.getEmailSentDateTime()).isNull();
        assertThat(details.getOtherElectronicDateTime()).isNull();
        assertThat(details.getOtherDateTime()).isNull();
    }

    @Test
    void shouldReadBackTheReasonForNotServingNotice() {
        NoticeOfPossessionEntity notice = NoticeOfPossessionEntity.builder()
            .noticeServed(YesOrNo.NO)
            .noticeStatement("The tenant left")
            .build();
        PCSCase pcsCase = PCSCase.builder().legislativeCountry(LegislativeCountry.ENGLAND).build();

        underTest.setCaseFields(pcsCase, caseWith(ClaimantType.PRIVATE_LANDLORD, notice));

        assertThat(pcsCase.privateLandlordClaim().getNoticeNotServedReason()).isEqualTo("The tenant left");
    }

    @Test
    void shouldReadBackTheWalesStatementForNotServingNotice() {
        NoticeOfPossessionEntity notice = NoticeOfPossessionEntity.builder()
            .noticeServed(YesOrNo.NO)
            .noticeStatement("I am a landlord under a tenancy")
            .build();
        PCSCase pcsCase = PCSCase.builder().legislativeCountry(LegislativeCountry.WALES).build();

        underTest.setCaseFields(pcsCase, caseWith(ClaimantType.PRIVATE_LANDLORD, notice));

        assertThat(pcsCase.getWalesNoticeDetails().getNoticeStatement()).isEqualTo("I am a landlord under a tenancy");
        assertThat(pcsCase.privateLandlordClaim().getNoticeNotServedReason()).isNull();
        assertThat(pcsCase.getNoticeServedDetails().getServiceMethods()).isNull();
    }

    @Test
    void shouldReadBackACitizenPrivateLandlordClaimLikeALegalRepOne() {
        NoticeOfPossessionEntity notice = NoticeOfPossessionEntity.builder()
            .noticeServed(YesOrNo.YES)
            .servingMethod(NoticeServiceMethod.FIRST_CLASS_POST)
            .noticeDate(FIRST_MARCH)
            .isAbleToUploadDocument(YesOrNo.NO)
            .build();
        notice.addServiceMethod(NoticeServiceMethodEntity.builder()
                                    .method(NoticeServiceMethod.FIRST_CLASS_POST).servedDate(FIRST_MARCH)
                                    .displayOrder(1).build());
        PcsCaseEntity pcsCaseEntity = caseWith(ClaimantType.PRIVATE_LANDLORD, notice);
        pcsCaseEntity.addParty(PartyEntity.builder().idamId("citizen-idam-id").claimCreator(true).build());
        PCSCase pcsCase = PCSCase.builder().legislativeCountry(LegislativeCountry.ENGLAND).build();

        underTest.setCaseFields(pcsCase, pcsCaseEntity);

        NoticeServedDetails details = pcsCase.getNoticeServedDetails();
        assertThat(details.getServiceMethod()).isEqualTo(NoticeServiceMethod.FIRST_CLASS_POST);
        assertThat(details.getServiceMethods()).containsExactly(NoticeServiceMethod.FIRST_CLASS_POST);
        assertThat(details.getPostedDate()).isEqualTo(FIRST_MARCH);
        assertThat(details.getPrivateLandlordAbleToUploadDocument()).isEqualTo(VerticalYesNo.NO);
    }

    @Test
    void shouldReadBackTheReasonForNotServingNoticeForACitizenClaim() {
        NoticeOfPossessionEntity notice = NoticeOfPossessionEntity.builder()
            .noticeServed(YesOrNo.NO)
            .noticeStatement("The tenant left")
            .build();
        PcsCaseEntity pcsCaseEntity = caseWith(ClaimantType.PRIVATE_LANDLORD, notice);
        pcsCaseEntity.addParty(PartyEntity.builder().idamId("citizen-idam-id").claimCreator(true).build());
        PCSCase pcsCase = PCSCase.builder().legislativeCountry(LegislativeCountry.ENGLAND).build();

        underTest.setCaseFields(pcsCase, pcsCaseEntity);

        assertThat(pcsCase.privateLandlordClaim().getNoticeNotServedReason()).isEqualTo("The tenant left");
    }

    @Test
    void shouldKeepTheSingleMethodViewForASocialLandlordClaim() {
        NoticeOfPossessionEntity notice = NoticeOfPossessionEntity.builder()
            .noticeServed(YesOrNo.YES)
            .servingMethod(NoticeServiceMethod.FIRST_CLASS_POST)
            .noticeDate(FIRST_MARCH)
            .build();
        PCSCase pcsCase = PCSCase.builder().legislativeCountry(LegislativeCountry.ENGLAND).build();

        underTest.setCaseFields(pcsCase, caseWith(ClaimantType.PROVIDER_OF_SOCIAL_HOUSING, notice));

        NoticeServedDetails details = pcsCase.getNoticeServedDetails();
        assertThat(details.getServiceMethod()).isEqualTo(NoticeServiceMethod.FIRST_CLASS_POST);
        assertThat(details.getServiceMethods()).isNull();
    }

    private static PcsCaseEntity caseWith(ClaimantType claimantType, NoticeOfPossessionEntity notice) {
        PcsCaseEntity pcsCaseEntity = new PcsCaseEntity();
        pcsCaseEntity.setParties(new HashSet<>());
        ClaimEntity claim = ClaimEntity.builder().claimantType(claimantType).pcsCase(pcsCaseEntity).build();
        claim.setNoticeOfPossession(notice);
        pcsCaseEntity.setClaims(List.of(claim));
        return pcsCaseEntity;
    }
}
