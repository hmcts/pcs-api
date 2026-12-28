package uk.gov.hmcts.reform.pcs.paperscan.review;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.reform.pcs.config.JacksonConfiguration;
import uk.gov.hmcts.reform.pcs.ccd.util.MoneyFormatter;
import uk.gov.hmcts.reform.pcs.paperscan.PaperScanFixtures;
import uk.gov.hmcts.reform.pcs.paperscan.client.model.AnalyzeOperation.AnalyzeResult;
import uk.gov.hmcts.reform.pcs.paperscan.entity.PaperScanStatus;
import uk.gov.hmcts.reform.pcs.paperscan.mapping.ScanFieldMapper;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.GroundReason;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Information;
import uk.gov.hmcts.reform.pcs.paperscan.review.PaperClaimReviewRequest.Particulars;
import uk.gov.hmcts.reform.pcs.paperscan.service.PaperScanService;
import uk.gov.hmcts.reform.pcs.paperscan.service.PaperScanSnapshot;
import uk.gov.hmcts.reform.pcs.paperscan.service.ScanDocumentAccess;
import uk.gov.hmcts.reform.pcs.paperscan.service.ScanPrefillService;
import uk.gov.hmcts.reform.pcs.paperscan.service.ScanReviewService;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.EligibilityResult;
import uk.gov.hmcts.reform.pcs.postcodecourt.model.LegislativeCountry;
import uk.gov.hmcts.reform.pcs.postcodecourt.service.EligibilityService;

import java.io.File;
import java.io.IOException;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;

/**
 * What the review pre-fills from the particulars of claim of the real scans, and how it fills the particulars that
 * answers saved before they were read lack.
 */
@ExtendWith(MockitoExtension.class)
class PaperClaimReviewServiceParticularsTest {

    private final ObjectMapper objectMapper = new JacksonConfiguration().getMapper();

    @Mock
    private PaperScanService paperScanService;
    @Mock
    private EligibilityService eligibilityService;
    @Mock
    private PaperClaimReviewValidator validator;
    @Mock
    private ScanReviewService scanReviewService;
    @Mock
    private ScanDocumentAccess documentAccess;

    private PaperClaimReviewService underTest;

    @BeforeEach
    void setUp() {
        underTest = new PaperClaimReviewService(paperScanService,
                                                new ScanPrefillService(eligibilityService, new MoneyFormatter()),
                                                new PaperClaimAnswersMapper(), validator, scanReviewService,
                                                documentAccess);
        lenient().when(eligibilityService.checkEligibility(any(), any())).thenReturn(
            EligibilityResult.builder().legislativeCountry(LegislativeCountry.ENGLAND).build());
    }

    @Test
    void shouldPreFillTheParticularsOfTheClaimThatTheScanHolds() throws IOException {
        // When
        PaperClaimReviewStart start = underTest.review(extracted("legal-rep-org-claimant", null));

        // Then
        Particulars particulars = start.answers().particulars();
        assertThat(particulars.groundReasons()).extracting(GroundReason::ground).containsExactlyInAnyOrder(
            "BREACH_TENANCY_GROUND12", "NUISANCE_ANNOYANCE_GROUND14", "RENT_ARREARS_GROUND10");
        assertThat(particulars.unassignedReasons()).containsExactly(
            "The claimant relies on grounds 12, 14 and 10 of Schedule 2 to the Housing Act 1988.");
        assertThat(particulars.namedGrounds()).containsExactly("14", "12", "10");
        assertThat(particulars.arrearsRecovery()).returns(true, Information::provided)
            .satisfies(recovery -> assertThat(recovery.details()).startsWith("Arrears letters were sent"));
        assertThat(particulars.notice()).returns(true, PaperClaimReviewRequest.Notice::served)
            .returns("NOTICE_SEEKING_POSSESSION", PaperClaimReviewRequest.Notice::type)
            .returns("2026-08-20", PaperClaimReviewRequest.Notice::dateServed);
        assertThat(particulars.underlesseeOrMortgagee()).returns(false, PaperClaimReviewRequest.Underlessee::present);
        assertThat(particulars.alternatives()).returns(true, PaperClaimReviewRequest.Alternatives::demotion)
            .returns(false, PaperClaimReviewRequest.Alternatives::suspension)
            .returns("SECTION_6A_2", PaperClaimReviewRequest.Alternatives::demotionHousingAct)
            .returns(true, PaperClaimReviewRequest.Alternatives::expressTermsServed)
            .returns(null, PaperClaimReviewRequest.Alternatives::suspensionReason);
        assertThat(particulars.alternatives().demotionReason()).startsWith("The conduct is set out in section 4.1");
        assertThat(start.answers().claimantType()).isEqualTo("PROVIDER_OF_SOCIAL_HOUSING");
        assertThat(start.fields()).filteredOn(field -> field.key().equals("ALTERNATIVES_TO_POSSESSION"))
            .singleElement().satisfies(field -> assertThat(field.answers()).contains("claimantType"));
    }

    @Test
    void shouldPreFillTheArrearsFromTheScheduleAndTheDayTheNoticeWasServed() throws IOException {
        // When
        PaperClaimReviewStart start = underTest.review(extracted("private-landlord-arrears", null));

        // Then
        assertThat(start.answers().arrearsTotal()).isEqualTo("6500.00");
        PaperClaimReviewRequest.Arrears arrears = start.answers().particulars().arrears();
        assertThat(arrears.totalDate()).isEqualTo("2026-12-01");
        assertThat(arrears.atNotice()).isEqualTo("4075.00");
        assertThat(arrears.schedule()).returns(19, PaperClaimReviewRequest.ArrearsSchedule::entries)
            .returns("2026-01-01", PaperClaimReviewRequest.ArrearsSchedule::firstDate)
            .returns("6500.00", PaperClaimReviewRequest.ArrearsSchedule::closingBalance)
            .returns(18, PaperClaimReviewRequest.ArrearsSchedule::scanPage);
        assertThat(start.answers().particulars().alternatives()).isNull();
    }

    @Test
    void shouldFlagReasonsForPossessionThatAreNotSplitByGroundAndNotThoseThatAre() throws IOException {
        // When
        PaperClaimReviewStart split = underTest.review(extracted("private-landlord-arrears", null));
        PaperClaimReviewStart whole = underTest.review(extracted("mortgage-claim", null));

        // Then
        assertThat(split.fields()).filteredOn(field -> field.key().equals("GROUND_REASONS")).singleElement()
            .returns("EXTRACTED", PaperClaimReviewStart.Field::outcome);
        assertThat(whole.fields()).filteredOn(field -> field.key().equals("GROUND_REASONS")).singleElement()
            .returns("LOW_CONFIDENCE", PaperClaimReviewStart.Field::outcome);
        assertThat(whole.answers().particulars().groundReasons()).singleElement()
            .returns(null, GroundReason::ground);
    }

    @Test
    void shouldFillTheParticularsThatAnswersSavedBeforeTheyWereReadLack() throws IOException {
        // Given
        PaperClaimReviewRequest saved = PaperClaimReviewServiceTest.validRequest();

        // When
        PaperClaimReviewStart start = underTest.review(extracted("private-landlord-arrears", saved));

        // Then
        assertThat(start.answers()).usingRecursiveComparison().ignoringFields("particulars", "contact", "paperOnly")
            .isEqualTo(saved);
        assertThat(start.answers().particulars().notice().dateServed()).isEqualTo("2026-09-03");
        assertThat(start.answers().particulars().arrearsRecovery()).isNotNull();
    }

    @Test
    void shouldKeepTheParticularsThatWereSavedAndFillOnlyTheOthers() throws IOException {
        // Given
        Information emptied = new Information(false, null);
        PaperClaimReviewRequest saved = PaperClaimReviewServiceTest.validRequest().withParticulars(
            new Particulars(List.of(new GroundReason("8", "Edited by the caseworker.")), emptied, null, null, null,
                            null, null, null));

        // When
        PaperClaimReviewStart start = underTest.review(extracted("private-landlord-arrears", saved));

        // Then
        Particulars particulars = start.answers().particulars();
        assertThat(particulars.groundReasons()).containsExactly(
            new GroundReason("GROUND_8", "Edited by the caseworker."));
        assertThat(particulars.arrearsRecovery()).isSameAs(emptied);
        assertThat(particulars.notice()).isNotNull();
        assertThat(particulars.defendantCircumstances().details()).startsWith("The first defendant works");
    }

    @Test
    void shouldOfferTheGroundsTheReasonsNameAndKeepTheReasonsAsWrittenUntilTheClaimantTypeIsKnown()
        throws IOException {
        // When
        PaperClaimReviewStart start = underTest.review(extracted("private-landlord-arrears", null));

        // Then
        Particulars particulars = start.answers().particulars();
        assertThat(start.answers().claimantType()).isNull();
        assertThat(particulars.namedGrounds()).containsExactly("8", "10", "11");
        assertThat(particulars.groundReasons()).extracting(GroundReason::ground).containsExactly(null, "8", "10", "11");
        String family = start.options().groundSetFor().get("ENGLAND.ASSURED_TENANCY.PRIVATE_LANDLORD");
        assertThat(family).isEqualTo("ASSURED_PRIVATE_LANDLORD");
        assertThat(start.options().groundSets().get(family))
            .filteredOn(PaperClaimReviewStart.GroundOption::preselected)
            .extracting(PaperClaimReviewStart.GroundOption::value)
            .containsExactlyInAnyOrder("GROUND_8", "GROUND_10", "GROUND_11");
        assertThat(start.fields()).filteredOn(field -> field.key().equals("POSSESSION_GROUNDS")).singleElement()
            .returns("LOW_CONFIDENCE", PaperClaimReviewStart.Field::outcome);
    }

    @Test
    void shouldChooseGrounds8And10And11ForAnAssuredTenancyWithAPrivateLandlord() throws IOException {
        // Given
        PaperClaimReviewRequest valid = PaperClaimReviewServiceTest.validRequest();
        PaperClaimReviewRequest saved = new PaperClaimReviewRequest(
            valid.propertyAddress(), valid.legislativeCountry(), valid.claimant(), null, "PRIVATE_LANDLORD",
            valid.defendants(), valid.tenancy(), valid.rent(), valid.dailyRate(), valid.arrearsTotal(), null, null,
            valid.fees(), valid.statementOfTruth(), null, null, null);

        // When
        PaperClaimReviewStart start = underTest.review(extracted("private-landlord-arrears", saved));

        // Then
        Particulars particulars = start.answers().particulars();
        assertThat(particulars.groundReasons()).extracting(GroundReason::ground)
            .containsExactlyInAnyOrder("GROUND_8", "GROUND_10", "GROUND_11");
        assertThat(particulars.groundReasons()).extracting(GroundReason::reason).noneMatch(String::isBlank);
        assertThat(particulars.unassignedReasons()).singleElement().asString()
            .contains("rely on grounds 8, 10 and 11");
        assertThat(start.fields()).filteredOn(field -> field.key().equals("POSSESSION_GROUNDS")).singleElement()
            .returns("LOW_CONFIDENCE", PaperClaimReviewStart.Field::outcome);
    }

    @Test
    void shouldNotChooseGroundsOrFlagThemWhenTheCaseworkerAlreadyChoseThem() throws IOException {
        // Given
        PaperClaimReviewRequest saved = PaperClaimReviewServiceTest.validRequest();

        // When
        PaperClaimReviewStart start = underTest.review(extracted("private-landlord-arrears", saved));

        // Then
        assertThat(start.answers().grounds()).containsExactly("GROUND_8");
        assertThat(start.fields()).filteredOn(field -> field.key().equals("POSSESSION_GROUNDS"))
            .extracting(PaperClaimReviewStart.Field::outcome).doesNotContain("LOW_CONFIDENCE");
    }

    private PaperScanSnapshot extracted(String scan, PaperClaimReviewRequest answers) throws IOException {
        AnalyzeResult result = objectMapper.treeToValue(objectMapper.readTree(
            new File("wiremock/__files/document-intelligence/" + scan + ".json")).path("analyzeResult"),
                                                         AnalyzeResult.class);
        return PaperScanFixtures.snapshot(answers == null ? PaperScanStatus.EXTRACTED : PaperScanStatus.ANSWERS_SAVED)
            .fields(new ScanFieldMapper().map(result)).answers(answers).build();
    }
}
