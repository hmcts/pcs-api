package uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServedDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.NoticeServiceMethod;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentPaymentFrequency;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimGroundReason;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimNotice;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimNoticeMethod;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimRentIntervalUnit;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimRentPaymentPattern;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimTenancyType;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenPossessionClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenPossessionClaimFixtures;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredGroundReasonsFields;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedGround;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordRegulatedGroundReasonsFields;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.StatementOfTruthCompletedBy;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimGroundEntity;
import uk.gov.hmcts.reform.pcs.ccd.service.ground.PrivateLandlordClaimGroundService;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;

class CitizenClaimCaseMapperTest {

    private final CitizenClaimCaseMapper underTest = new CitizenClaimCaseMapper();
    private final PrivateLandlordClaimGroundService groundService = new PrivateLandlordClaimGroundService();

    @ParameterizedTest
    @EnumSource(PrivateLandlordAssuredGround.class)
    void shouldCarryTheReasonOfEveryAssuredGroundThatHasOneToTheLegalRepGroundService(
        PrivateLandlordAssuredGround ground) {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.setGrounds(CitizenClaimGrounds.builder()
            .hasRentArrearsGrounds(ground.isRentArrears() ? VerticalYesNo.YES : VerticalYesNo.NO)
            .rentArrearsGrounds(ground.isRentArrears() ? Set.of(ground) : null)
            .otherGrounds(ground.isRentArrears() ? null : Set.of(ground))
            .otherGroundsDetails("Other details")
            .groundReasons(List.of(ListValue.<CitizenClaimGroundReason>builder()
                .value(CitizenClaimGroundReason.builder().ground(ground).reason("Reason for " + ground).build())
                .build()))
            .build());

        List<ClaimGroundEntity> entities = groundService.assuredGrounds(underTest.toClaimCase(claim, false));

        assertThat(entities).singleElement().satisfies(entity -> {
            assertThat(entity.getCode()).isEqualTo(ground.name());
            assertThat(entity.getCategory()).isEqualTo(ground.getCategory());
            assertThat(entity.getIsRentArrears()).isEqualTo(ground.isRentArrears());
            boolean hasReasonField = PrivateLandlordAssuredGroundReasonsFields.REASON_FIELDS.containsKey(ground);
            assertThat(entity.getReason()).isEqualTo(hasReasonField && !ground.isRentArrears()
                                                         ? "Reason for " + ground : null);
            assertThat(entity.getDescription())
                .isEqualTo(ground == PrivateLandlordAssuredGround.OTHER ? "Other details" : null);
        });
    }

    @ParameterizedTest
    @EnumSource(PrivateLandlordRegulatedGround.class)
    void shouldCarryTheReasonOfEveryRegulatedGroundToTheLegalRepGroundService(PrivateLandlordRegulatedGround ground) {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getTenancy().setTenancyType(CitizenClaimTenancyType.REGULATED);
        claim.setGrounds(CitizenClaimGrounds.builder()
            .regulatedGrounds(Set.of(ground))
            .hasRentArrearsGrounds(VerticalYesNo.YES)
            .regulatedGroundReasons(List.of(CitizenPossessionClaimFixtures.regulatedReason(ground, "Why " + ground)))
            .build());

        List<ClaimGroundEntity> entities = groundService.regulatedGrounds(underTest.toClaimCase(claim, false));

        assertThat(PrivateLandlordRegulatedGroundReasonsFields.REASON_FIELDS).containsKey(ground);
        assertThat(entities).singleElement().satisfies(entity -> {
            assertThat(entity.getCode()).isEqualTo(ground.name());
            assertThat(entity.getCategory()).isEqualTo(ground.getCategory());
            assertThat(entity.getReason()).isEqualTo("Why " + ground);
            assertThat(entity.getIsRentArrears())
                .isEqualTo(ground == PrivateLandlordRegulatedGround.REGULATED_GROUND_1);
        });
    }

    @Test
    void shouldAskForRentArrearsGroundsOnlyWhenOneIsChosen() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.setGrounds(CitizenClaimGrounds.builder()
            .rentArrearsGrounds(Set.of(PrivateLandlordAssuredGround.GROUND_8))
            .otherGrounds(Set.of(PrivateLandlordAssuredGround.GROUND_1, PrivateLandlordAssuredGround.GROUND_14,
                                 PrivateLandlordAssuredGround.OTHER))
            .otherGroundsDetails("  ")
            .build());

        PCSCase claimCase = underTest.toClaimCase(claim, false);

        assertThat(claimCase.getClaimDueToRentArrears()).isEqualTo(YesOrNo.YES);
        assertThat(claimCase.getHasOtherAdditionalGrounds()).isEqualTo(YesOrNo.YES);
        assertThat(groundService.assuredGrounds(claimCase))
            .extracting(ClaimGroundEntity::getCode, ClaimGroundEntity::getDescription)
            .containsExactlyInAnyOrder(
                tuple("GROUND_8", null),
                tuple("GROUND_1", null),
                tuple("GROUND_14", null),
                tuple("OTHER", null));
    }

    @Test
    void shouldMapEveryNoticeMethodWithItsOwnDateAndDetails() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.setNotice(CitizenClaimNotice.builder()
            .noticeServed(VerticalYesNo.YES)
            .noticeMethods(Set.of(CitizenClaimNoticeMethod.EMAIL, CitizenClaimNoticeMethod.PERMITTED_PLACE))
            .emailedTo("tenant@example.com")
            .emailedDate(LocalDate.of(2026, 3, 2))
            .deliveredDate(LocalDate.of(2026, 3, 1))
            .noticeAvailable(VerticalYesNo.NO)
            .noticeUnavailableReason("Lost")
            .build());

        PCSCase claimCase = underTest.toClaimCase(claim, false);

        assertThat(claimCase.getNoticeServed()).isEqualTo(YesOrNo.YES);
        NoticeServedDetails details = claimCase.getNoticeServedDetails();
        assertThat(details.getServiceMethods())
            .containsExactlyInAnyOrder(NoticeServiceMethod.EMAIL, NoticeServiceMethod.DELIVERED_PERMITTED_PLACE);
        assertThat(details.getEmailAddress()).isEqualTo("tenant@example.com");
        assertThat(details.getEmailSentDate()).isEqualTo(LocalDate.of(2026, 3, 2));
        assertThat(details.getDeliveredDate()).isEqualTo(LocalDate.of(2026, 3, 1));
        assertThat(details.getPrivateLandlordAbleToUploadDocument()).isEqualTo(VerticalYesNo.NO);
        assertThat(details.getUnableToUploadReason()).isEqualTo("Lost");
    }

    @Test
    void shouldMapAWalesNoticeThatWasNotServedToItsStatement() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.setNotice(CitizenClaimNotice.builder()
            .noticeServed(VerticalYesNo.NO)
            .noNoticeReason("Not required")
            .build());

        PCSCase claimCase = underTest.toClaimCase(claim, true);

        assertThat(claimCase.getWalesNoticeDetails().getNoticeServed()).isEqualTo(YesOrNo.NO);
        assertThat(claimCase.getWalesNoticeDetails().getNoticeStatement()).isEqualTo("Not required");
        assertThat(claimCase.getNoticeServedDetails()).isNull();
    }

    @Test
    void shouldCalculateTheDailyRentOfAFixedFrequencyAndOfAFixedInterval() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getRentArrears().setRentAmount(new BigDecimal("700.00"));
        claim.getRentArrears().setRentFrequency(RentPaymentFrequency.WEEKLY);

        assertThat(underTest.toClaimCase(claim, false).getRentDetails().getCalculatedDailyCharge())
            .isEqualByComparingTo("100.00");

        claim.getRentArrears().setRentFrequency(RentPaymentFrequency.OTHER);
        claim.getRentArrears().setRentPaymentPattern(CitizenClaimRentPaymentPattern.FIXED_INTERVALS);
        claim.getRentArrears().setRentIntervalCount(2);
        claim.getRentArrears().setRentIntervalUnit(CitizenClaimRentIntervalUnit.WEEKS);

        assertThat(underTest.toClaimCase(claim, false).getRentDetails())
            .satisfies(rent -> {
                assertThat(rent.getOtherFrequency()).isEqualTo("Every 2 weeks");
                assertThat(rent.getDailyCharge()).isEqualByComparingTo("50.00");
            });
    }

    @Test
    void shouldMapTheStatementOfTruthAsTheClaimantsAgreement() {
        CitizenPossessionClaim claim = CitizenPossessionClaimFixtures.completeClaim();
        claim.getSubmission().setStatementOfTruthPosition(" ");

        PCSCase claimCase = underTest.toClaimCase(claim, false);

        assertThat(claimCase.getStatementOfTruth().getCompletedBy()).isEqualTo(StatementOfTruthCompletedBy.CLAIMANT);
        assertThat(claimCase.getStatementOfTruth().getFullNameParty())
            .isEqualTo(claim.getSubmission().getStatementOfTruthFullName());
        assertThat(claimCase.getStatementOfTruth().getPositionParty()).isNull();
        assertThat(claimCase.getLegislativeCountry()).isEqualTo(LegislativeCountry.ENGLAND);
    }

}
