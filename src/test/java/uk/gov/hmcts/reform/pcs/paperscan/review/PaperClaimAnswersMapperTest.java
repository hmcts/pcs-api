package uk.gov.hmcts.reform.pcs.paperscan.review;

import org.junit.jupiter.api.Test;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentPaymentFrequency;
import uk.gov.hmcts.reform.pcs.ccd.domain.TenancyLicenceType;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.AgreementClaimantLegalRep;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.StatementOfTruthAgreementClaimant;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.StatementOfTruthCompletedBy;
import uk.gov.hmcts.reform.pcs.ccd.domain.statementoftruth.StatementOfTruthDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.wales.OccupationLicenceTypeWales;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Address;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.DailyRate;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Defendant;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Rent;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.StatementOfTruth;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Tenancy;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class PaperClaimAnswersMapperTest {

    private final PaperClaimAnswersMapper underTest = new PaperClaimAnswersMapper();

    @Test
    void shouldBuildTheCaseDataTheClaimIsSavedFromForAnEnglishProperty() {
        // When
        PCSCase caseData = underTest.caseData(PaperClaimReviewServiceTest.validRequest());

        // Then
        assertThat(caseData.getPropertyAddress().getPostCode()).isEqualTo("M21 9TB");
        assertThat(caseData.getLegislativeCountry()).isEqualTo(LegislativeCountry.ENGLAND);
        assertThat(ClaimantType.fromSelection(caseData.getClaimantType())).isEqualTo(ClaimantType.PRIVATE_LANDLORD);
        assertThat(caseData.getDefendant1().getFirstName()).isEqualTo("Tomasz");
        assertThat(caseData.getAddAnotherDefendant()).isEqualTo(VerticalYesNo.NO);
        assertThat(caseData.getTenancyLicenceDetails().getTypeOfTenancyLicence())
            .isEqualTo(TenancyLicenceType.ASSURED_TENANCY);
        assertThat(caseData.getTenancyLicenceDetails().getTenancyLicenceDate()).isEqualTo(LocalDate.of(2019, 3, 1));
        assertThat(caseData.getOccupationLicenceDetailsWales()).isNull();
        assertThat(caseData.getRentDetails().getCurrentRent()).isEqualByComparingTo("650.00");
        assertThat(caseData.getRentDetails().getFrequency()).isEqualTo(RentPaymentFrequency.MONTHLY);
        assertThat(caseData.getRentDetails().getPerDayCorrect()).isEqualTo(VerticalYesNo.YES);
        assertThat(caseData.getRentArrears().getTotal()).isEqualByComparingTo("1250.50");
    }

    @Test
    void shouldPutTheWelshTenancyOnTheOccupationContractForAPropertyInWales() {
        // Given
        PaperClaimReviewRequest request = new PaperClaimReviewRequest(
            new Address("1 High Street", "", "", "Cardiff", "", "CF10 1AA"), "WALES",
            new PaperClaimReviewRequest.Claimant("PERSON", "Priya", "Raman", null), null,
            "COMMUNITY_LANDLORD", List.of(new Defendant(true, "Tomasz", "Kowalski", true, true, null)),
            new Tenancy(null, null, "OTHER", "Licence in writing", "2019-03-01"),
            new Rent("650.00", "MONTHLY", null, null), new DailyRate("21.37", false, "20.00"), "",
            List.of("RENT_ARREARS_S157"), null);

        // When
        PCSCase caseData = underTest.caseData(request);

        // Then
        assertThat(caseData.getTenancyLicenceDetails()).isNull();
        assertThat(caseData.getOccupationLicenceDetailsWales().getOccupationLicenceTypeWales())
            .isEqualTo(OccupationLicenceTypeWales.OTHER);
        assertThat(caseData.getOccupationLicenceDetailsWales().getOtherLicenceTypeDetails())
            .isEqualTo("Licence in writing");
        assertThat(caseData.getRentDetails().getPerDayCorrect()).isEqualTo(VerticalYesNo.NO);
        assertThat(caseData.getRentDetails().getAmendedDailyCharge()).isEqualByComparingTo("20.00");
        assertThat(caseData.getRentArrears()).isNull();
    }

    @Test
    void shouldGiveTheFirstDefendantAndTheRestAsAdditionalDefendants() {
        // Given
        PaperClaimReviewRequest base = PaperClaimReviewServiceTest.validRequest();
        PaperClaimReviewRequest request = new PaperClaimReviewRequest(base.propertyAddress(),
            base.legislativeCountry(), base.claimant(), base.additionalClaimants(), base.claimantType(),
            List.of(new Defendant(true, "Tomasz", "Kowalski", true, true, null),
                    new Defendant(true, "Elena", "Kowalska", true, false, base.propertyAddress())),
            base.tenancy(), base.rent(), base.dailyRate(), base.arrearsTotal(),
            base.grounds(), base.otherGroundDescription(), base.fees(), base.statementOfTruth());

        // When
        PCSCase caseData = underTest.caseData(request);

        // Then
        assertThat(caseData.getAddAnotherDefendant()).isEqualTo(VerticalYesNo.YES);
        assertThat(caseData.getAdditionalDefendants()).singleElement()
            .satisfies(added -> assertThat(added.getValue().getCorrespondenceAddress().getPostCode())
                .isEqualTo("M21 9TB"));
    }

    @Test
    void shouldSaveAClaimantsStatementOfTruthWithTheStatementTheyTicked() {
        // When
        PCSCase caseData = underTest.caseData(PaperClaimReviewServiceTest.validRequest());

        // Then
        StatementOfTruthDetails statement = caseData.getStatementOfTruth();
        assertThat(statement.getCompletedBy()).isEqualTo(StatementOfTruthCompletedBy.CLAIMANT);
        assertThat(statement.getAgreementClaimant()).containsExactly(StatementOfTruthAgreementClaimant.BELIEVE_TRUE);
        assertThat(statement.getFullNameParty()).isEqualTo("Priya Raman");
        assertThat(statement.getPositionParty()).isEqualTo("Landlord");
        assertThat(statement.getAgreementClaimantLegalRep()).isNull();
        assertThat(statement.getFullNameLegalRep()).isNull();
    }

    @Test
    void shouldSaveALegalRepresentativesStatementOfTruthWithTheirFirm() {
        // Given
        PaperClaimReviewRequest base = PaperClaimReviewServiceTest.validRequest();
        PaperClaimReviewRequest request = base.withFeesAndStatementOfTruth(base.fees(),
            new StatementOfTruth("LEGAL_REPRESENTATIVE", "AGREED", "Sarah Okafor", "Partner", "Okafor & Co",
                                 "2026-03-01"));

        // When
        StatementOfTruthDetails statement = underTest.caseData(request).getStatementOfTruth();

        // Then
        assertThat(statement.getCompletedBy()).isEqualTo(StatementOfTruthCompletedBy.LEGAL_REPRESENTATIVE);
        assertThat(statement.getAgreementClaimantLegalRep()).containsExactly(AgreementClaimantLegalRep.AGREED);
        assertThat(statement.getFullNameLegalRep()).isEqualTo("Sarah Okafor");
        assertThat(statement.getFirmNameLegalRep()).isEqualTo("Okafor & Co");
        assertThat(statement.getPositionLegalRep()).isEqualTo("Partner");
        assertThat(statement.getAgreementClaimant()).isNull();
        assertThat(statement.getFullNameParty()).isNull();
    }

    @Test
    void shouldLeaveAClaimantsBlankPositionOutOfTheStatementOfTruth() {
        // Given
        PaperClaimReviewRequest base = PaperClaimReviewServiceTest.validRequest();
        PaperClaimReviewRequest request = base.withFeesAndStatementOfTruth(base.fees(),
            new StatementOfTruth("CLAIMANT", "BELIEVE_TRUE", "Priya Raman", "  ", null, null));

        // When
        StatementOfTruthDetails statement = underTest.caseData(request).getStatementOfTruth();

        // Then
        assertThat(statement.getPositionParty()).isNull();
    }

    @Test
    void shouldGiveNoFeesOrStatementOfTruthAnswerForACaseWithNothingPrefilled() {
        // When
        PaperClaimReviewRequest answers = underTest.answers(PCSCase.builder().build());

        // Then
        assertThat(answers.fees()).isNull();
        assertThat(answers.statementOfTruth()).isNull();
    }

    @Test
    void shouldGiveBlankAnswersForACaseWithNothingPrefilled() {
        // When
        PaperClaimReviewRequest answers = underTest.answers(PCSCase.builder().build());

        // Then
        assertThat(answers.propertyAddress().postCode()).isEmpty();
        assertThat(answers.legislativeCountry()).isNull();
        assertThat(answers.defendants()).isEmpty();
        assertThat(answers.rent().amount()).isNull();
    }

    @Test
    void shouldOfferOnlyEnglandAndWalesAsTheCountry() {
        // When
        PaperClaimReviewRequest answers = underTest.answers(
            PCSCase.builder().legislativeCountry(LegislativeCountry.SCOTLAND).build());

        // Then
        assertThat(answers.legislativeCountry()).isNull();
    }
}
