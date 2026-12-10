package uk.gov.hmcts.reform.pcs.ccd.view.builder;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import uk.gov.hmcts.ccd.sdk.type.Document;
import uk.gov.hmcts.ccd.sdk.type.ListValue;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.CitizenClaimRentProofType;
import uk.gov.hmcts.reform.pcs.ccd.domain.ClaimantType;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentArrearsSection;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentDetails;
import uk.gov.hmcts.reform.pcs.ccd.domain.RentPaymentFrequency;
import uk.gov.hmcts.reform.pcs.ccd.domain.VerticalYesNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.grounds.ClaimGroundSummary;
import uk.gov.hmcts.reform.pcs.ccd.domain.tabs.shared.RentArrearsTabDetails;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.NoticeOfPossessionEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.RentArrearsEntity;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class RentArrearsTabDetailsBuilderTest {

    private final FeatureToggleService featureToggleService = mock(FeatureToggleService.class);
    private RentArrearsTabDetailsBuilder rentArrearsTabDetailsBuilder;
    private PcsCaseEntity pcsCaseEntity;
    private ClaimEntity claim;

    @BeforeEach
    void setUp() {
        rentArrearsTabDetailsBuilder = new RentArrearsTabDetailsBuilder(featureToggleService);
        lenient().when(featureToggleService.isEnabled(FeatureFlag.PRIVATE_LANDLORD_MAKE_A_CLAIM))
            .thenReturn(true);
        pcsCaseEntity = new PcsCaseEntity();
        claim = ClaimEntity.builder().claimantType(ClaimantType.PRIVATE_LANDLORD).pcsCase(pcsCaseEntity).build();
        pcsCaseEntity.setClaims(new ArrayList<>(List.of(claim)));
    }

    @Test
    void shouldSetRentArrearsDetailsFromStandardFrequencyAndDailyCharge() {
        // Given
        PCSCase pcsCase = PCSCase.builder()
            .rentDetails(RentDetails.builder()
                             .frequency(RentPaymentFrequency.WEEKLY)
                             .dailyCharge(new BigDecimal("1.50"))
                             .build())
            .build();

        // When
        RentArrearsTabDetails rentArrearsDetails =
            rentArrearsTabDetailsBuilder.buildRentArrearsTabDetails(pcsCase, pcsCaseEntity);

        // Then
        assertThat(rentArrearsDetails.getCalculationFrequency()).isEqualTo("Weekly");
        assertThat(rentArrearsDetails.getRentFrequency()).isNull();
        assertThat(rentArrearsDetails.getDailyRate()).isEqualTo("£1.50");
    }

    @Test
    void shouldSetRentArrearsDetailsFromFormattedCalculatedDailyCharge() {
        // Given
        PCSCase pcsCase = PCSCase.builder()
            .rentDetails(RentDetails.builder()
                             .formattedCalculatedDailyCharge("£2.34")
                             .build())
            .build();

        // When
        RentArrearsTabDetails rentArrearsDetails =
            rentArrearsTabDetailsBuilder.buildRentArrearsTabDetails(pcsCase, pcsCaseEntity);

        // Then
        assertThat(rentArrearsDetails.getDailyRate()).isEqualTo("£2.34");
    }

    @Test
    void shouldSetRentArrearsDetailsFromCalculatedDailyCharge() {
        // Given
        PCSCase pcsCase = PCSCase.builder()
            .rentDetails(RentDetails.builder()
                             .calculatedDailyCharge(new BigDecimal("3.40"))
                             .build())
            .build();

        // When
        RentArrearsTabDetails rentArrearsDetails =
            rentArrearsTabDetailsBuilder.buildRentArrearsTabDetails(pcsCase, pcsCaseEntity);

        // Then
        assertThat(rentArrearsDetails.getDailyRate()).isEqualTo("£3.40");
    }

    @Test
    void shouldSetCalculationFrequencyInRentArrearsWhenFrequencyIsOther() {
        // Given
        PCSCase pcsCase = PCSCase.builder()
            .showRentSectionPage(YesOrNo.YES)
            .rentDetails(
                RentDetails.builder()
                    .currentRent(new BigDecimal("4.00"))
                    .frequency(RentPaymentFrequency.OTHER)
                    .otherFrequency("Other frequency")
                    .calculatedDailyCharge(new BigDecimal("3.40"))
                    .build())
            .arrearsJudgmentWanted(VerticalYesNo.YES)
            .rentArrears(
                RentArrearsSection.builder()
                    .recoveryAttempted(VerticalYesNo.YES)
                    .recoveryAttemptDetails("recovery details")
                    .total(new BigDecimal("100.00"))
                    .statementDocuments(
                        List.of(
                            ListValue.<Document>builder()
                                .value(Document.builder().build())
                                .build())
                    )
                    .build()
            )
            .build();

        // When
        RentArrearsTabDetails rentArrearsDetails = rentArrearsTabDetailsBuilder
            .buildRentArrearsTabDetails(pcsCase, pcsCaseEntity);

        // Then
        assertThat(rentArrearsDetails.getCalculationFrequency()).isEqualTo("Other frequency");
    }

    @Test
    void shouldNotBuildRentArrearsWithNoRentArrears() {
        // Given
        PCSCase pcsCase = PCSCase.builder().build();

        // When
        RentArrearsTabDetails rentArrearsDetails = rentArrearsTabDetailsBuilder
            .buildRentArrearsTabDetails(pcsCase, pcsCaseEntity);

        // Then
        assertThat(rentArrearsDetails).isNull();
    }

    @Test
    void shouldNotBuildRentArrearsWithRentArrearsDataNotSet() {
        // Given
        PCSCase pcsCase = PCSCase.builder()
            .rentDetails(RentDetails.builder().build())
            .rentArrears(RentArrearsSection.builder().build())
            .build();

        // When
        RentArrearsTabDetails rentArrearsDetails = rentArrearsTabDetailsBuilder
            .buildRentArrearsTabDetails(pcsCase, pcsCaseEntity);

        // Then
        assertThat(rentArrearsDetails).isNull();
    }

    @Test
    void shouldNotBuildSummaryRentArrearsWhenRentArrearsGroundIsNoLongerSelected() {
        // Given
        PCSCase pcsCase = PCSCase.builder()
            .claimGroundSummaries(List.of(listValue(ClaimGroundSummary.builder()
                                                    .label("Breach of tenancy conditions (ground 12)")
                                                    .isRentArrears(YesOrNo.NO)
                                                    .build())))
            .rentDetails(RentDetails.builder()
                             .currentRent(new BigDecimal("100.00"))
                             .frequency(RentPaymentFrequency.WEEKLY)
                             .dailyCharge(new BigDecimal("14.29"))
                             .build())
            .rentArrears(RentArrearsSection.builder()
                             .total(new BigDecimal("200.00"))
                             .build())
            .arrearsJudgmentWanted(VerticalYesNo.YES)
            .build();

        // When
        RentArrearsTabDetails rentArrearsDetails = rentArrearsTabDetailsBuilder
            .buildRentArrearsTabDetails(pcsCase, pcsCaseEntity);

        // Then
        assertThat(rentArrearsDetails).isNull();
    }

    @Test
    void shouldBuildSummaryRentArrearsWhenCurrentGroundSummariesIncludeRentArrears() {
        // Given
        PCSCase pcsCase = PCSCase.builder()
            .claimGroundSummaries(List.of(listValue(ClaimGroundSummary.builder()
                                                    .label("Rent arrears (ground 10)")
                                                    .isRentArrears(YesOrNo.YES)
                                                    .build())))
            .rentDetails(RentDetails.builder()
                             .currentRent(new BigDecimal("100.00"))
                             .frequency(RentPaymentFrequency.WEEKLY)
                             .build())
            .build();

        // When
        RentArrearsTabDetails rentArrearsDetails = rentArrearsTabDetailsBuilder
            .buildRentArrearsTabDetails(pcsCase, pcsCaseEntity);

        // Then
        assertThat(rentArrearsDetails.getRentAmount()).isEqualTo("£100");
    }

    @Test
    void shouldBuildDetailedRentArrearsForCaseDetailsTab() {
        // Given
        PCSCase pcsCase = PCSCase.builder()
            .showRentSectionPage(YesOrNo.YES)
            .rentDetails(
                RentDetails.builder()
                    .currentRent(new BigDecimal("4.00"))
                    .frequency(RentPaymentFrequency.WEEKLY)
                    .calculatedDailyCharge(new BigDecimal("3.40"))
                    .build())
            .arrearsJudgmentWanted(VerticalYesNo.YES)
            .rentArrears(
                RentArrearsSection.builder()
                    .recoveryAttempted(VerticalYesNo.YES)
                    .recoveryAttemptDetails("recovery details")
                    .total(new BigDecimal("100.00"))
                    .statementDocuments(
                        List.of(
                            ListValue.<Document>builder()
                                .value(Document.builder().build())
                                .build())
                    )
                    .build()
            )
            .build();

        // When
        RentArrearsTabDetails rentArrearsDetails = rentArrearsTabDetailsBuilder
            .buildDetailedRentArrearsTabDetails(pcsCase, pcsCaseEntity, false);

        // Then
        assertThat(rentArrearsDetails.getRentAmount()).isEqualTo("£4");
        assertThat(rentArrearsDetails.getCalculationFrequency()).isEqualTo("Weekly");
        assertThat(rentArrearsDetails.getRentFrequency()).isNull();
        assertThat(rentArrearsDetails.getFrequency()).isNull();
        assertThat(rentArrearsDetails.getDailyRate()).isEqualTo("£3.40");
        assertThat(rentArrearsDetails.getArrearsTotal()).isEqualTo("£100");
        assertThat(rentArrearsDetails.getStepsToRecoverArrears()).isEqualTo("Yes");
        assertThat(rentArrearsDetails.getStepsToRecoverArrearsDetails()).isEqualTo("recovery details");
        assertThat(rentArrearsDetails.getRentStatement()).hasSize(1);
        assertThat(rentArrearsDetails.getRentStatementPlaceholder()).isNull();
        assertThat(rentArrearsDetails.getJudgmentRequested()).isEqualTo("Yes");
    }

    @Test
    void shouldUsePlaceholderInDetailedRentArrearsWhenNoDocumentsUploaded() {
        // Given
        PCSCase pcsCase = PCSCase.builder()
            .showRentSectionPage(YesOrNo.YES)
            .rentDetails(
                RentDetails.builder()
                    .currentRent(new BigDecimal("4.00"))
                    .frequency(RentPaymentFrequency.WEEKLY)
                    .calculatedDailyCharge(new BigDecimal("3.40"))
                    .build())
            .arrearsJudgmentWanted(VerticalYesNo.YES)
            .rentArrears(
                RentArrearsSection.builder()
                    .recoveryAttempted(VerticalYesNo.YES)
                    .recoveryAttemptDetails("recovery details")
                    .total(new BigDecimal("100.00"))
                    .build()
            )
            .build();

        // When
        RentArrearsTabDetails rentArrearsDetails = rentArrearsTabDetailsBuilder
            .buildDetailedRentArrearsTabDetails(pcsCase, pcsCaseEntity, false);

        // Then
        assertThat(rentArrearsDetails.getRentStatement()).isNull();
        assertThat(rentArrearsDetails.getRentStatementPlaceholder()).isEqualTo(" ");
    }

    @Test
    void shouldSetFrequencyInDetailedRentArrearsWhenCalculationFrequencyIsOther() {
        // Given
        PCSCase pcsCase = PCSCase.builder()
            .showRentSectionPage(YesOrNo.YES)
            .rentDetails(
                RentDetails.builder()
                    .currentRent(new BigDecimal("4.00"))
                    .frequency(RentPaymentFrequency.OTHER)
                    .otherFrequency("Other frequency")
                    .calculatedDailyCharge(new BigDecimal("3.40"))
                    .build())
            .arrearsJudgmentWanted(VerticalYesNo.YES)
            .rentArrears(
                RentArrearsSection.builder()
                    .recoveryAttempted(VerticalYesNo.YES)
                    .recoveryAttemptDetails("recovery details")
                    .total(new BigDecimal("100.00"))
                    .statementDocuments(
                        List.of(
                            ListValue.<Document>builder()
                                .value(Document.builder().build())
                                .build())
                    )
                    .build()
            )
            .build();

        // When
        RentArrearsTabDetails rentArrearsDetails = rentArrearsTabDetailsBuilder
            .buildDetailedRentArrearsTabDetails(pcsCase, pcsCaseEntity, false);

        // Then
        assertThat(rentArrearsDetails.getCalculationFrequency()).isEqualTo("Other");
        assertThat(rentArrearsDetails.getFrequency()).isEqualTo("Other frequency");
    }

    @Test
    void shouldUsePlaceholderInDetailedRentArrearsWhenRentDetailsIsNull() {
        // Given
        PCSCase pcsCase = PCSCase.builder().showRentSectionPage(YesOrNo.YES).build();

        // When
        RentArrearsTabDetails rentArrearsDetails = rentArrearsTabDetailsBuilder
            .buildDetailedRentArrearsTabDetails(pcsCase, pcsCaseEntity, false);

        // Then
        assertThat(rentArrearsDetails.getRentAmount()).isEqualTo(" ");
        assertThat(rentArrearsDetails.getCalculationFrequency()).isEqualTo(" ");
        assertThat(rentArrearsDetails.getFrequency()).isNull();
        assertThat(rentArrearsDetails.getDailyRate()).isEqualTo(" ");
        assertThat(rentArrearsDetails.getArrearsTotal()).isEqualTo(" ");
        assertThat(rentArrearsDetails.getStepsToRecoverArrears()).isEqualTo(" ");
        assertThat(rentArrearsDetails.getStepsToRecoverArrearsDetails()).isNull();
        assertThat(rentArrearsDetails.getRentStatement()).isNull();
        assertThat(rentArrearsDetails.getRentStatementPlaceholder()).isEqualTo(" ");
        assertThat(rentArrearsDetails.getJudgmentRequested()).isEqualTo(" ");
    }

    @Test
    void shouldNotBuildDetailedRentArrearsWhenRentSectionPageIsNo() {
        // Given
        PCSCase pcsCase = PCSCase.builder()
            .showRentSectionPage(YesOrNo.NO)
            .rentDetails(
                RentDetails.builder()
                    .currentRent(new BigDecimal("4.00"))
                    .frequency(RentPaymentFrequency.WEEKLY)
                    .calculatedDailyCharge(new BigDecimal("3.40"))
                    .build())
            .arrearsJudgmentWanted(VerticalYesNo.YES)
            .rentArrears(
                RentArrearsSection.builder()
                    .recoveryAttempted(VerticalYesNo.YES)
                    .recoveryAttemptDetails("recovery details")
                    .total(new BigDecimal("100.00"))
                    .statementDocuments(
                        List.of(
                            ListValue.<Document>builder()
                                .value(Document.builder().build())
                                .build())
                    )
                    .build()
            )
            .build();

        // When
        RentArrearsTabDetails rentArrearsDetails = rentArrearsTabDetailsBuilder
            .buildDetailedRentArrearsTabDetails(pcsCase, pcsCaseEntity, false);

        // Then
        assertThat(rentArrearsDetails).isNull();
    }

    @Test
    void shouldBuildDetailedRentArrearsWithPlaceholdersWhenRentArrearsDataNotSet() {
        // Given
        PCSCase pcsCase = PCSCase.builder()
            .showRentSectionPage(YesOrNo.YES)
            .rentDetails(RentDetails.builder().build())
            .rentArrears(RentArrearsSection.builder().build())
            .build();

        // When
        RentArrearsTabDetails rentArrearsDetails = rentArrearsTabDetailsBuilder
            .buildDetailedRentArrearsTabDetails(pcsCase, pcsCaseEntity, false);

        // Then
        assertThat(rentArrearsDetails.getRentAmount()).isEqualTo(" ");
        assertThat(rentArrearsDetails.getCalculationFrequency()).isEqualTo(" ");
        assertThat(rentArrearsDetails.getFrequency()).isNull();
        assertThat(rentArrearsDetails.getDailyRate()).isEqualTo(" ");
        assertThat(rentArrearsDetails.getArrearsTotal()).isEqualTo(" ");
        assertThat(rentArrearsDetails.getStepsToRecoverArrears()).isEqualTo(" ");
        assertThat(rentArrearsDetails.getStepsToRecoverArrearsDetails()).isNull();
        assertThat(rentArrearsDetails.getRentStatement()).isNull();
        assertThat(rentArrearsDetails.getRentStatementPlaceholder()).isEqualTo(" ");
        assertThat(rentArrearsDetails.getJudgmentRequested()).isEqualTo(" ");
    }

    @Test
    void shouldSetRentFrequencyInDetailedRentArrearsWhenCountryIsWales() {
        // Given
        PCSCase pcsCase = PCSCase.builder()
            .legislativeCountry(LegislativeCountry.WALES)
            .showRentSectionPage(YesOrNo.YES)
            .rentDetails(
                RentDetails.builder()
                    .currentRent(new BigDecimal("4.00"))
                    .frequency(RentPaymentFrequency.WEEKLY)
                    .calculatedDailyCharge(new BigDecimal("3.40"))
                    .build())
            .arrearsJudgmentWanted(VerticalYesNo.YES)
            .rentArrears(
                RentArrearsSection.builder()
                    .recoveryAttempted(VerticalYesNo.YES)
                    .recoveryAttemptDetails("recovery details")
                    .total(new BigDecimal("100.00"))
                    .statementDocuments(
                        List.of(
                            ListValue.<Document>builder()
                                .value(Document.builder().build())
                                .build())
                    )
                    .build()
            )
            .build();

        // When
        RentArrearsTabDetails rentArrearsDetails = rentArrearsTabDetailsBuilder
            .buildDetailedRentArrearsTabDetails(pcsCase, pcsCaseEntity, false);

        // Then
        assertThat(rentArrearsDetails.getCalculationFrequency()).isNull();
        assertThat(rentArrearsDetails.getRentFrequency()).isEqualTo("Weekly");
    }

    @Test
    void shouldUnsetRentStatementIfCaseIsSubmitted() {
        // Given
        List<ListValue<Document>> documents = List.of(
            ListValue.<Document>builder()
                .value(Document.builder().build())
                .build()
        );

        RentArrearsSection rentArrearsSection = RentArrearsSection.builder()
            .recoveryAttempted(VerticalYesNo.YES)
            .recoveryAttemptDetails("recovery details")
            .total(new BigDecimal("100.00"))
            .statementDocuments(documents)
            .build();

        PCSCase pcsCase = PCSCase.builder()
            .showRentSectionPage(YesOrNo.YES)
            .rentDetails(
                RentDetails.builder()
                    .currentRent(new BigDecimal("4.00"))
                    .frequency(RentPaymentFrequency.OTHER)
                    .otherFrequency("Other frequency")
                    .calculatedDailyCharge(new BigDecimal("3.40"))
                    .build())
            .arrearsJudgmentWanted(VerticalYesNo.YES)
            .rentArrears(rentArrearsSection)
            .build();

        // When
        RentArrearsTabDetails rentArrearsDetails = rentArrearsTabDetailsBuilder
            .buildDetailedRentArrearsTabDetails(pcsCase, pcsCaseEntity, true);

        // Then
        assertThat(rentArrearsDetails.getRentStatement()).isEqualTo(documents);
        assertThat(rentArrearsSection.getStatementDocuments()).isNull();
    }

    @Test
    void shouldNotUnsetRentStatementIfCaseIsInDraft() {
        // Given
        List<ListValue<Document>> documents = List.of(
            ListValue.<Document>builder()
                .value(Document.builder().build())
                .build()
        );

        RentArrearsSection rentArrearsSection = RentArrearsSection.builder()
            .recoveryAttempted(VerticalYesNo.YES)
            .recoveryAttemptDetails("recovery details")
            .total(new BigDecimal("100.00"))
            .statementDocuments(documents)
            .build();

        PCSCase pcsCase = PCSCase.builder()
            .showRentSectionPage(YesOrNo.YES)
            .rentDetails(
                RentDetails.builder()
                    .currentRent(new BigDecimal("4.00"))
                    .frequency(RentPaymentFrequency.OTHER)
                    .otherFrequency("Other frequency")
                    .calculatedDailyCharge(new BigDecimal("3.40"))
                    .build())
            .arrearsJudgmentWanted(VerticalYesNo.YES)
            .rentArrears(rentArrearsSection)
            .build();

        // When
        RentArrearsTabDetails rentArrearsDetails = rentArrearsTabDetailsBuilder
            .buildDetailedRentArrearsTabDetails(pcsCase, pcsCaseEntity, false);

        // Then
        assertThat(rentArrearsDetails.getRentStatement()).isEqualTo(documents);
        assertThat(rentArrearsSection.getStatementDocuments()).isEqualTo(documents);
    }

    private static <T> ListValue<T> listValue(T value) {
        return ListValue.<T>builder()
            .value(value)
            .build();
    }

    private void recordArrears() {
        claim.setNoticeOfPossession(NoticeOfPossessionEntity.builder()
                                        .noticeServed(YesOrNo.YES)
                                        .noticeDate(LocalDate.of(2026, 8, 1))
                                        .build());
        claim.setRentArrears(RentArrearsEntity.builder()
                                 .totalRentArrears(new BigDecimal("5000.00"))
                                 .totalRentArrearsDate(LocalDate.of(2026, 11, 1))
                                 .arrearsAtNoticeDate(new BigDecimal("3750.50"))
                                 .proofType(CitizenClaimRentProofType.TABLE)
                                 .build());
    }

    private static PCSCase rentCase(LegislativeCountry country) {
        return PCSCase.builder()
            .legislativeCountry(country)
            .showRentSectionPage(YesOrNo.YES)
            .rentArrears(RentArrearsSection.builder().total(new BigDecimal("5000")).build())
            .build();
    }

    @Test
    void shouldAddTheRecordedArrearsToTheDetailsTabInEnglandAndWales() {
        recordArrears();

        for (LegislativeCountry country : List.of(LegislativeCountry.ENGLAND, LegislativeCountry.WALES)) {
            RentArrearsTabDetails tab = rentArrearsTabDetailsBuilder
                .buildDetailedRentArrearsTabDetails(rentCase(country), pcsCaseEntity, false);

            assertThat(tab.getArrearsAtNoticeDate()).isEqualTo("£3750.50");
            assertThat(tab.getArrearsAtNoticeServedDate()).isEqualTo("1 August 2026");
            assertThat(tab.getArrearsTotalDate()).isEqualTo("1 November 2026");
            assertThat(tab.getProofType()).isEqualTo(CitizenClaimRentProofType.TABLE.getLabel());
        }
    }

    @Test
    void shouldAddTheRecordedArrearsToTheSummaryInTheSummaryDateFormat() {
        recordArrears();
        PCSCase pcsCase = PCSCase.builder()
            .rentArrears(RentArrearsSection.builder().total(new BigDecimal("5000")).build())
            .build();

        RentArrearsTabDetails tab = rentArrearsTabDetailsBuilder.buildRentArrearsTabDetails(pcsCase, pcsCaseEntity);

        assertThat(tab.getArrearsAtNoticeDate()).isEqualTo("£3750.50");
        assertThat(tab.getArrearsAtNoticeServedDate()).isEqualTo("01/08/2026");
        assertThat(tab.getArrearsTotalDate()).isEqualTo("01/11/2026");
        assertThat(tab.getProofType()).isNull();
    }

    @Test
    void shouldAddNothingWhenTheClaimRecordsNoArrearsAnswers() {
        claim.setRentArrears(RentArrearsEntity.builder().totalRentArrears(new BigDecimal("5000")).build());

        RentArrearsTabDetails tab = rentArrearsTabDetailsBuilder
            .buildDetailedRentArrearsTabDetails(rentCase(LegislativeCountry.ENGLAND), pcsCaseEntity, false);

        assertThat(tab.getArrearsAtNoticeDate()).isNull();
        assertThat(tab.getArrearsAtNoticeServedDate()).isNull();
        assertThat(tab.getArrearsTotalDate()).isNull();
        assertThat(tab.getProofType()).isNull();
    }

    @Test
    void shouldAddNothingWithTheFlagOff() {
        when(featureToggleService.isEnabled(FeatureFlag.PRIVATE_LANDLORD_MAKE_A_CLAIM)).thenReturn(false);
        recordArrears();

        RentArrearsTabDetails tab = rentArrearsTabDetailsBuilder
            .buildDetailedRentArrearsTabDetails(rentCase(LegislativeCountry.ENGLAND), pcsCaseEntity, false);

        assertThat(tab.getArrearsAtNoticeDate()).isNull();
        assertThat(tab.getArrearsTotalDate()).isNull();
        assertThat(tab.getProofType()).isNull();
    }

    @Test
    void shouldCopeWithoutAClaim() {
        RentArrearsTabDetails tab = rentArrearsTabDetailsBuilder
            .buildDetailedRentArrearsTabDetails(rentCase(LegislativeCountry.ENGLAND), null, false);

        assertThat(tab.getArrearsTotalDate()).isNull();
    }
}
