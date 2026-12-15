package uk.gov.hmcts.reform.pcs.ccd.service.citizenclaim;

import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.reform.pcs.ccd.domain.CitizenClaimRentProofType;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentPaymentFrequency;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimClaimant;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimDefendant;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimGrounds;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimNotice;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimRentArrears;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimRentPaymentPattern;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimRentPeriodEntry;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimTenancy;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimTenancyType;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenClaimantKind;
import uk.gov.hmcts.reform.pcs.ccd.domain.citizenclaim.CitizenPossessionClaim;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.PrivateLandlordAssuredGround;
import uk.gov.hmcts.reform.pcs.config.JacksonConfiguration;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;

class CitizenPossessionClaimApplicableAnswersTest {

    private final CitizenPossessionClaimApplicableAnswers underTest =
        new CitizenPossessionClaimApplicableAnswers(new JacksonConfiguration().draftCaseDataObjectMapper());

    @Test
    void shouldReturnACopyAndLeaveTheOriginalUnchanged() {
        CitizenPossessionClaim claim = assuredClaimWithRentArrears(CitizenClaimRentProofType.UPLOAD_STATEMENT);
        claim.getRentArrears().setRentHistoryTable(table());

        CitizenPossessionClaim applicable = underTest.of(claim);

        assertThat(applicable).isNotSameAs(claim);
        assertThat(applicable.getRentArrears().getRentHistoryTable()).isNull();
        assertThat(claim.getRentArrears().getRentHistoryTable()).isNotNull();
    }

    @Test
    void shouldDropTheRentArrearsWhenNoRentArrearsGroundIsClaimed() {
        CitizenPossessionClaim claim = assuredClaimWithRentArrears(CitizenClaimRentProofType.TABLE);
        claim.getGrounds().setRentArrearsGrounds(null);
        claim.getGrounds().setHasRentArrearsGrounds(VerticalYesNo.NO);

        assertThat(underTest.of(claim).getRentArrears()).isNull();
    }

    @Test
    void shouldKeepTheRentArrearsWhenARentArrearsGroundIsClaimed() {
        CitizenPossessionClaim claim = assuredClaimWithRentArrears(CitizenClaimRentProofType.TABLE);
        claim.getRentArrears().setRentHistoryTable(table());

        CitizenClaimRentArrears rentArrears = underTest.of(claim).getRentArrears();

        assertThat(rentArrears.getProofType()).isEqualTo(CitizenClaimRentProofType.TABLE);
        assertThat(rentArrears.getRentHistoryTable()).hasSize(1);
    }

    @Test
    void shouldDropTheRentHistoryTableUnlessTheRentIsProvedByTable() {
        CitizenPossessionClaim claim = assuredClaimWithRentArrears(CitizenClaimRentProofType.UPLOAD_STATEMENT);
        claim.getRentArrears().setRentHistoryTable(table());

        assertThat(underTest.of(claim).getRentArrears().getRentHistoryTable()).isNull();
    }

    @Test
    void shouldKeepTheRentDueDayOnlyForMonthlyRentProvedByTable() {
        CitizenPossessionClaim claim = assuredClaimWithRentArrears(CitizenClaimRentProofType.TABLE);
        claim.getRentArrears().setRentFrequency(RentPaymentFrequency.MONTHLY);
        claim.getRentArrears().setRentDueDay(5);

        assertThat(underTest.of(claim).getRentArrears().getRentDueDay()).isEqualTo(5);

        claim.getRentArrears().setRentFrequency(RentPaymentFrequency.WEEKLY);

        assertThat(underTest.of(claim).getRentArrears().getRentDueDay()).isNull();
    }

    @Test
    void shouldKeepTheRentIntervalOnlyForFixedIntervalsOnOtherFrequencyRent() {
        CitizenPossessionClaim claim = assuredClaimWithRentArrears(CitizenClaimRentProofType.TABLE);
        claim.getRentArrears().setRentFrequency(RentPaymentFrequency.OTHER);
        claim.getRentArrears().setRentPaymentPattern(CitizenClaimRentPaymentPattern.INFORMAL);
        claim.getRentArrears().setRentIntervalCount(3);

        assertThat(underTest.of(claim).getRentArrears().getRentIntervalCount()).isNull();

        claim.getRentArrears().setRentPaymentPattern(CitizenClaimRentPaymentPattern.FIXED_INTERVALS);

        assertThat(underTest.of(claim).getRentArrears().getRentIntervalCount()).isEqualTo(3);
    }

    @Test
    void shouldDropTheNoticeAnswersWhenNoNoticeWasServed() {
        CitizenPossessionClaim claim = assuredClaimWithRentArrears(CitizenClaimRentProofType.TABLE);
        claim.setNotice(CitizenClaimNotice.builder()
                            .noticeServed(VerticalYesNo.NO)
                            .noNoticeReason("Not needed")
                            .emailedTo("tenant@example.com")
                            .build());

        CitizenClaimNotice notice = underTest.of(claim).getNotice();

        assertThat(notice.getNoNoticeReason()).isEqualTo("Not needed");
        assertThat(notice.getEmailedTo()).isNull();
    }

    @Test
    void shouldKeepOnlyTheNameThatMatchesTheClaimantKind() {
        CitizenPossessionClaim claim = assuredClaimWithRentArrears(CitizenClaimRentProofType.TABLE);
        claim.setClaimant(CitizenClaimClaimant.builder()
                              .individualOrOrganisation(CitizenClaimantKind.ORGANISATION)
                              .firstName("Stale")
                              .organisationName("Acme Lettings")
                              .contactByPhone(VerticalYesNo.NO)
                              .phoneNumber("0123")
                              .build());

        CitizenClaimClaimant claimant = underTest.of(claim).getClaimant();

        assertThat(claimant.getFirstName()).isNull();
        assertThat(claimant.getOrganisationName()).isEqualTo("Acme Lettings");
        assertThat(claimant.getPhoneNumber()).isNull();
    }

    @Test
    void shouldDropAdditionalDefendantsWhenTheClaimantSaidThereAreNone() {
        CitizenPossessionClaim claim = assuredClaimWithRentArrears(CitizenClaimRentProofType.TABLE);
        claim.setAdditionalDefendants(VerticalYesNo.NO);
        claim.setDefendants(List.of(
            ListValue.<CitizenClaimDefendant>builder().id("1").value(new CitizenClaimDefendant()).build(),
            ListValue.<CitizenClaimDefendant>builder().id("2").value(new CitizenClaimDefendant()).build()));

        assertThat(underTest.of(claim).getDefendants()).hasSize(1);
    }

    private static CitizenPossessionClaim assuredClaimWithRentArrears(CitizenClaimRentProofType proofType) {
        return CitizenPossessionClaim.builder()
            .tenancy(CitizenClaimTenancy.builder().tenancyType(CitizenClaimTenancyType.ASSURED).build())
            .grounds(CitizenClaimGrounds.builder()
                         .hasRentArrearsGrounds(VerticalYesNo.YES)
                         .rentArrearsGrounds(Set.of(PrivateLandlordAssuredGround.GROUND_8))
                         .build())
            .rentArrears(CitizenClaimRentArrears.builder()
                             .rentAmount(new BigDecimal("500"))
                             .rentFrequency(RentPaymentFrequency.MONTHLY)
                             .proofType(proofType)
                             .build())
            .build();
    }

    private static List<ListValue<CitizenClaimRentPeriodEntry>> table() {
        return List.of(ListValue.<CitizenClaimRentPeriodEntry>builder()
                           .id("1")
                           .value(CitizenClaimRentPeriodEntry.builder()
                                      .periodStart(LocalDate.of(2026, 1, 1))
                                      .dateDue(LocalDate.of(2026, 1, 1))
                                      .amountDue(new BigDecimal("500"))
                                      .build())
                           .build());
    }

}
