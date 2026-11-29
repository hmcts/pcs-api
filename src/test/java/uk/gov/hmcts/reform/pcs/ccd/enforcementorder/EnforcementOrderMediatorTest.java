package uk.gov.hmcts.reform.pcs.ccd.enforcementorder;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import uk.gov.hmcts.ccd.sdk.type.YesOrNo;
import uk.gov.hmcts.reform.pcs.ccd.domain.PCSCase;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementOrder;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.EnforcementState;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.SelectEnforcementType;
import uk.gov.hmcts.reform.pcs.ccd.domain.enforcetheorder.warrant.WarrantDetails;
import uk.gov.hmcts.reform.pcs.ccd.entity.ClaimEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.PcsCaseEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.claim.StatementOfTruthEntity;
import uk.gov.hmcts.reform.pcs.ccd.entity.enforcetheorder.EnforcementOrderEntity;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringList;
import uk.gov.hmcts.reform.pcs.ccd.type.DynamicStringListElement;
import uk.gov.hmcts.reform.pcs.service.FeatureFlag;
import uk.gov.hmcts.reform.pcs.service.FeatureToggleService;

import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class EnforcementOrderMediatorTest {

    @Mock
    private FeatureToggleService featureToggleService;

    @InjectMocks
    private EnforcementOrderMediator underTest;

    private PCSCase pcsCase;

    @BeforeEach
    void beforeEach() {
        lenient().when(featureToggleService.isEnabled(FeatureFlag.ENFORCEMENT)).thenReturn(true);
        pcsCase = PCSCase.builder()
            .enforcementOrder(EnforcementOrder.builder().build())
            .build();
    }

    @Test
    void shouldSetShowConfirmEvictionJourneyToYesWhenBailiffDateExists() {
        // Given
        LocalDateTime bailiffDate = LocalDateTime.parse("2026-04-15T10:00:00");

        PcsCaseEntity pcsCaseEntity = createPcsCaseEntity();
        EnforcementApplicationEntity enforcementOrderEntity = createEnforcementOrderEntity(bailiffDate);
        pcsCaseEntity.setEnforcementApplications(Set.of(enforcementOrderEntity));

        // When
        underTest.handleEnforcementRequirements(pcsCaseEntity, pcsCase);

        // Then
        assertEquals(YesOrNo.YES, pcsCase.getShowConfirmEvictionJourney());
        assertNotNull(pcsCase.getConfirmEvictionSummaryMarkup());
        assertTrue(pcsCase.getConfirmEvictionSummaryMarkup().contains("Confirm the eviction date"));
    }

    @Test
    void shouldSetShowConfirmEvictionJourneyToNoWhenBailiffDateIsNull() {
        // Given
        PcsCaseEntity pcsCaseEntity = createPcsCaseEntity();
        EnforcementApplicationEntity enforcementOrderEntity = createEnforcementOrderEntity(null);
        pcsCaseEntity.setEnforcementApplications(Set.of(enforcementOrderEntity));

        // When
        underTest.handleEnforcementRequirements(pcsCaseEntity, pcsCase);

        // Then
        assertEquals(YesOrNo.NO, pcsCase.getShowConfirmEvictionJourney());
        assertNotNull(pcsCase.getConfirmEvictionSummaryMarkup());
        assertTrue(pcsCase.getConfirmEvictionSummaryMarkup().contains("You cannot enforce the order at the moment"));
    }

    @Test
    void shouldFormatBailiffDateCorrectlyInMarkup() {
        // Given
        LocalDateTime bailiffDate = LocalDateTime.parse("2026-05-20T14:30:00");

        PcsCaseEntity pcsCaseEntity = createPcsCaseEntity();
        EnforcementApplicationEntity enforcementOrderEntity = createEnforcementOrderEntity(bailiffDate);
        pcsCaseEntity.setEnforcementApplications(Set.of(enforcementOrderEntity));

        // When
        underTest.handleEnforcementRequirements(pcsCaseEntity, pcsCase);

        // Then
        DateTimeFormatter outputFormatter = DateTimeFormatter.ofPattern("EEEE, d MMMM yyyy", Locale.UK);
        String expectedDate = bailiffDate.atZone(ZoneId.of("UTC")).format(outputFormatter);
        assertTrue(pcsCase.getConfirmEvictionSummaryMarkup().contains(expectedDate));
    }

    @Test
    void shouldCalculateDeadlineDateAsMinus72HoursFromBailiffDate() {
        // Given
        LocalDateTime bailiffDate = LocalDateTime.parse("2026-05-20T14:30:00");

        PcsCaseEntity pcsCaseEntity = createPcsCaseEntity();
        EnforcementApplicationEntity enforcementOrderEntity = createEnforcementOrderEntity(bailiffDate);
        pcsCaseEntity.setEnforcementApplications(Set.of(enforcementOrderEntity));

        // When
        underTest.handleEnforcementRequirements(pcsCaseEntity, pcsCase);

        // Then
        DateTimeFormatter outputFormatter = DateTimeFormatter.ofPattern("d MMMM yyyy", Locale.UK);
        String expectedDeadline = bailiffDate.atZone(ZoneId.of("UTC")).minusHours(72).format(outputFormatter);
        assertTrue(pcsCase.getConfirmEvictionSummaryMarkup().contains(expectedDeadline));
    }

    @Test
    void shouldNotProcessWhenCaseEntityIsNull() {
        // When
        underTest.handleEnforcementRequirements(null, pcsCase);

        // Then
        assertNull(pcsCase.getShowConfirmEvictionJourney());
        assertNull(pcsCase.getConfirmEvictionSummaryMarkup());
    }

    @Test
    void shouldNotLoadEnforcementDataWhenFeatureIsDisabled() {
        // Given
        PcsCaseEntity pcsCaseEntity = mock(PcsCaseEntity.class);
        when(featureToggleService.isEnabled(FeatureFlag.ENFORCEMENT)).thenReturn(false);

        // When
        underTest.handleEnforcementRequirements(pcsCaseEntity, pcsCase);

        // Then
        verify(pcsCaseEntity, never()).getClaims();
        verify(pcsCaseEntity, never()).getEnforcementApplications();
        assertNull(pcsCase.getShowConfirmEvictionJourney());
        assertNull(pcsCase.getConfirmEvictionSummaryMarkup());
    }

    @Test
    void shouldNotProcessWhenPcsCaseIsNull() {
        // Given
        PcsCaseEntity pcsCaseEntity = createPcsCaseEntity();

        // When
        underTest.handleEnforcementRequirements(pcsCaseEntity, null);

        // Then
        assertNull(pcsCase.getShowConfirmEvictionJourney());
        assertNull(pcsCase.getConfirmEvictionSummaryMarkup());
    }

    @Test
    void shouldReturnEmptyWhenClaimsListIsNull() {
        // Given
        PcsCaseEntity pcsCaseEntity = new PcsCaseEntity();
        pcsCaseEntity.setClaims(null);

        // When
        var result = underTest.getEnforcementOrder(pcsCaseEntity);

        // Then
        assertTrue(result.isEmpty());
    }

    @Test
    void shouldReturnEmptyWhenClaimsListIsEmpty() {
        // Given
        PcsCaseEntity pcsCaseEntity = new PcsCaseEntity();
        pcsCaseEntity.setClaims(new ArrayList<>());

        // When
        var result = underTest.getEnforcementOrder(pcsCaseEntity);

        // Then
        assertTrue(result.isEmpty());
    }

    @Test
    void shouldReturnEnforcementOrderWhenFound() {
        // Given
        PcsCaseEntity pcsCaseEntity = createPcsCaseEntity();
        EnforcementApplicationEntity enforcementOrderEntity = createEnforcementOrderEntity(LocalDateTime.now());
        pcsCaseEntity.setEnforcementApplications(Set.of(enforcementOrderEntity));

        // When
        var result = underTest.getEnforcementOrder(pcsCaseEntity);

        // Then
        assertTrue(result.isPresent());
        assertEquals(enforcementOrderEntity, result.get());
    }

    @Test
    void shouldReturnEmptyWhenEnforcementOrderNotFound() {
        // Given
        PcsCaseEntity pcsCaseEntity = createPcsCaseEntity();

        // When
        var result = underTest.getEnforcementOrder(pcsCaseEntity);

        // Then
        assertTrue(result.isEmpty());
    }

    @Test
    void shouldNotSetMarkupWhenEnforcementOrderNotPresent() {
        // Given
        PcsCaseEntity pcsCaseEntity = createPcsCaseEntity();

        // When
        underTest.handleEnforcementRequirements(pcsCaseEntity, pcsCase);

        // Then
        assertNull(pcsCase.getShowConfirmEvictionJourney());
        assertNull(pcsCase.getConfirmEvictionSummaryMarkup());
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("formatDateArguments")
    void formatDate(String testName, LocalDateTime input, String expected) {
        assertThat(underTest.formatDate(input)).isEqualTo(expected);
    }

    @ParameterizedTest
    @EnumSource(EnforcementState.class)
    void shouldSelectRiskAssessmentApplicationsOnlyInEligibleStates(EnforcementState state) {
        EnforcementOrderEntity application = submittedApplication(SelectEnforcementType.WARRANT);
        application.setState(state);
        PcsCaseEntity entity = createPcsCaseEntity();
        entity.setEnforcementOrders(Set.of(application));
        boolean eligible = switch (state) {
            case CASE_PROGRESSION, BREATHING_SPACE, AWAITING_ENFORCEMENT_OUTCOME,
                 AWAITING_PROPERTY_VISIT, AWAITING_SCHEDULING, AWAITING_BAILIFF_ALLOCATION,
                 JUDICIAL_REFERRAL, HEARING_READINESS, PREPARE_FOR_HEARING_CONDUCT_HEARING,
                 CLOSED, CASE_STAYED -> true;
            default -> false;
        };

        assertThat(underTest.getRiskAssessmentApplication(entity).isPresent()).isEqualTo(eligible);
    }

    @ParameterizedTest
    @EnumSource(SelectEnforcementType.class)
    void shouldOnlySelectSubmittedWarrantsForRiskAssessment(SelectEnforcementType type) {
        PcsCaseEntity entity = createPcsCaseEntity();
        entity.setEnforcementOrders(Set.of(submittedApplication(type)));

        assertThat(underTest.getRiskAssessmentApplication(entity).isPresent())
            .isEqualTo(type == SelectEnforcementType.WARRANT);
    }

    @ParameterizedTest
    @ValueSource(strings = {"missingStatement", "notAccepted", "missingDate"})
    void shouldRequireACompletedAndAcceptedStatementOfTruth(String scenario) {
        EnforcementOrderEntity application = submittedApplication(SelectEnforcementType.WARRANT);
        switch (scenario) {
            case "missingStatement" -> application.setStatementOfTruth(null);
            case "notAccepted" -> application.getStatementOfTruth().setAccepted(YesOrNo.NO);
            case "missingDate" -> application.getStatementOfTruth().setCompletedDate(null);
            default -> throw new IllegalArgumentException(scenario);
        }
        PcsCaseEntity entity = createPcsCaseEntity();
        entity.setEnforcementOrders(Set.of(application));

        assertThat(underTest.getRiskAssessmentApplication(entity)).isEmpty();
    }

    @Test
    void shouldNotSelectARiskAssessmentWithoutAnActiveEnforcementApplication() {
        assertThat(underTest.getRiskAssessmentApplication(createPcsCaseEntity())).isEmpty();
    }

    private EnforcementOrderEntity submittedApplication(SelectEnforcementType type) {
        return EnforcementOrderEntity.builder().state(EnforcementState.CASE_PROGRESSION)
            .statementOfTruth(StatementOfTruthEntity.builder().accepted(YesOrNo.YES)
                .completedDate(LocalDateTime.of(2026, 10, 10, 12, 0)).build())
            .enforcementOrder(EnforcementOrder.builder()
                .chooseEnforcementType(DynamicStringList.builder().value(DynamicStringListElement.builder()
                    .code(type.name()).label(type.getLabel()).build()).build())
                .warrantDetails(WarrantDetails.builder().build()).build()).build();
    }

    private static Stream<Arguments> formatDateArguments() {
        return Stream.of(
            Arguments.of("morning time",
                         LocalDateTime.of(2025, 6, 9,  9, 30),
                         "Monday, 9 June 2025 at 9:30am"),
            Arguments.of("afternoon time",
                         LocalDateTime.of(2025, 6, 9, 14,  0),
                         "Monday, 9 June 2025 at 2:00pm"),
            Arguments.of("midnight",
                         LocalDateTime.of(2025, 6, 9,  0,  0),
                         "Monday, 9 June 2025 at 12:00am"),
            Arguments.of("noon",
                         LocalDateTime.of(2025, 6, 9, 12,  0),
                         "Monday, 9 June 2025 at 12:00pm"),
            Arguments.of("single digit day",
                         LocalDateTime.of(2025, 1, 3,  8, 15),
                         "Friday, 3 January 2025 at 8:15am")
        );
    }

    private PcsCaseEntity createPcsCaseEntity() {
        PcsCaseEntity entity = new PcsCaseEntity();
        ClaimEntity claimEntity = new ClaimEntity();
        claimEntity.setId(UUID.randomUUID());
        entity.setClaims(List.of(claimEntity));
        return entity;
    }

    private EnforcementApplicationEntity createEnforcementOrderEntity(LocalDateTime bailiffDate) {
        EnforcementApplicationEntity entity = new EnforcementApplicationEntity();
        entity.setId(UUID.randomUUID());
        entity.setBailiffDate(bailiffDate);
        return entity;
    }

}
